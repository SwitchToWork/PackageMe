package com.packageme.installer;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Makes a second, installable copy of an APK under another package name — the "clone" feature.
 *
 * <p>Three things have to happen: the package name in the binary manifest and in resources.arsc is
 * rewritten in place (so the new name must be the same length as the old one), the archive is rebuilt,
 * and the result is signed again with the key this app carries for clones, because changing a byte of an
 * APK always invalidates its signature.
 *
 * <p>No Android classes here on purpose: the whole thing is plain Java and is tested on the desktop.
 */
public final class Clone {

    /** Signature algorithm id for RSASSA-PKCS1-v1_5 with SHA2-256, as APK Signature Scheme v2 names it. */
    private static final int SIG_RSA_PKCS1_SHA256 = 0x0103;
    private static final int V2_BLOCK_ID = 0x7109871a;

    /** Optional progress hook: the UI shows these as the clone is built. */
    public interface Steps {
        void step(String what);
    }

    public static final class Result {
        public boolean ok;
        public String message = "";
        public File file;
        public String newPackage = "";
    }

    private Clone() {
    }

    /** A clone name of the same length as {@code pkg}, so the manifest can be patched in place. */
    public static String cloneName(String pkg, int index) {
        if (pkg == null || pkg.length() < 4) return pkg;
        int tail = Math.min(3, pkg.length() - 2);
        String base = pkg.substring(0, pkg.length() - tail);
        // base-26, letters only, so the first character of the tail stays a letter
        StringBuilder sb = new StringBuilder();
        int n = index;
        for (int i = 0; i < tail; i++) {
            sb.insert(0, (char) ('a' + (n % 26)));
            n /= 26;
        }
        String name = base + sb;
        return name.equals(pkg) ? cloneName(pkg, index + 1) : name;
    }

    /** Reads the package name out of an APK's binary manifest. */
    public static String packageOf(File apk) throws IOException {
        try (ZipFile zf = new ZipFile(apk)) {
            ZipEntry e = zf.getEntry("AndroidManifest.xml");
            if (e == null) return null;
            byte[] xml = readAll(zf.getInputStream(e));
            return manifestPackage(xml);
        }
    }

    public static Result cloneApk(File in, File out, String newPackage, PrivateKey key, X509Certificate cert) {
        return cloneApk(in, out, newPackage, key, cert, null);
    }

    public static Result cloneApk(File in, File out, String newPackage, PrivateKey key, X509Certificate cert,
                                  Steps steps) {
        Result r = new Result();
        r.newPackage = newPackage;
        File tmp = new File(out.getParentFile(), out.getName() + ".tmp");
        try {
            String oldPackage;
            Map<String, byte[]> patched = new LinkedHashMap<>();
            try (ZipFile zf = new ZipFile(in)) {
                ZipEntry manifest = zf.getEntry("AndroidManifest.xml");
                if (manifest == null) {
                    r.message = "No AndroidManifest.xml";
                    return r;
                }
                byte[] xml = readAll(zf.getInputStream(manifest));
                oldPackage = manifestPackage(xml);
                if (oldPackage == null) {
                    r.message = "Cannot read the package name";
                    return r;
                }
                if (oldPackage.length() != newPackage.length()) {
                    r.message = "Clone name must be " + oldPackage.length() + " characters";
                    return r;
                }
                patched.put("AndroidManifest.xml", patchManifest(xml, oldPackage, newPackage));
                if (steps != null) steps.step("Changing the package name");
                ZipEntry arsc = zf.getEntry("resources.arsc");
                if (arsc != null) {
                    byte[] table = readAll(zf.getInputStream(arsc));
                    patched.put("resources.arsc", patchArsc(table, oldPackage, newPackage));
                }
                rewriteZip(zf, tmp, patched);
            }
            if (steps != null) steps.step("Rebuilding the APK");
            sign(tmp, out, key, cert);
            if (steps != null) steps.step("Signing the clone");
            tmp.delete();
            r.ok = true;
            r.file = out;
            r.message = "Cloned as " + newPackage;
            return r;
        } catch (Throwable t) {
            r.message = String.valueOf(t.getMessage());
            tmp.delete();
            return r;
        }
    }

    // ---- binary manifest -----------------------------------------------------------------------

    /** The {@code package} attribute value of the manifest element. */
    static String manifestPackage(byte[] xml) {
        try {
            ByteBuffer b = ByteBuffer.wrap(xml).order(ByteOrder.LITTLE_ENDIAN);
            if (b.getInt(0) != 0x00080003) return null;
            int pos = 8;
            List<String> pool = null;
            while (pos + 8 <= xml.length) {
                int type = b.getShort(pos) & 0xffff;
                int headerSize = b.getShort(pos + 2) & 0xffff;
                int size = b.getInt(pos + 4);
                if (size <= 0 || pos + size > xml.length) break;
                if (type == 0x0001) {
                    pool = readStringPool(b, pos);
                } else if (type == 0x0102 && pool != null) {
                    // START_ELEMENT: find the attribute whose name is "package"
                    int ext = pos + headerSize;
                    int attrStart = b.getShort(ext + 8) & 0xffff;
                    int attrSize = b.getShort(ext + 10) & 0xffff;
                    int attrCount = b.getShort(ext + 12) & 0xffff;
                    for (int i = 0; i < attrCount; i++) {
                        int a = ext + attrStart + (i * attrSize);
                        int nameIdx = b.getInt(a + 4);
                        int rawIdx = b.getInt(a + 8);
                        if (nameIdx >= 0 && nameIdx < pool.size() && "package".equals(pool.get(nameIdx))) {
                            if (rawIdx >= 0 && rawIdx < pool.size()) return pool.get(rawIdx);
                        }
                    }
                }
                pos += size;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static List<String> readStringPool(ByteBuffer b, int chunk) {
        int headerSize = b.getShort(chunk + 2) & 0xffff;
        int stringCount = b.getInt(chunk + 8);
        int flags = b.getInt(chunk + 16);
        int stringsStart = b.getInt(chunk + 20);
        boolean utf8 = (flags & 0x100) != 0;
        List<String> out = new ArrayList<>(stringCount);
        for (int i = 0; i < stringCount; i++) {
            int off = b.getInt(chunk + headerSize + (i * 4));
            int at = chunk + stringsStart + off;
            try {
                if (utf8) {
                    int len = b.get(at) & 0xff;
                    int p = at + 1;
                    if ((len & 0x80) != 0) {
                        len = ((len & 0x7f) << 8) | (b.get(p) & 0xff);
                        p++;
                    }
                    byte[] s = new byte[len];
                    for (int k = 0; k < len; k++) s[k] = b.get(p + k);
                    out.add(new String(s, "UTF-8"));
                } else {
                    int len = b.getShort(at) & 0xffff;
                    int p = at + 2;
                    if ((len & 0x8000) != 0) {
                        len = ((len & 0x7fff) << 16) | (b.getShort(p) & 0xffff);
                        p += 2;
                    }
                    char[] s = new char[len];
                    for (int k = 0; k < len; k++) s[k] = b.getChar(p + (k * 2));
                    out.add(new String(s));
                }
            } catch (Throwable t) {
                out.add("");
            }
        }
        return out;
    }

    /** Rewrites every pool entry that equals the old package name; the length never changes. */
    static byte[] patchManifest(byte[] xml, String oldPkg, String newPkg) {
        byte[] out = xml.clone();
        ByteBuffer b = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN);
        int pos = 8;
        List<String> pool = null;
        int poolPos = -1;
        while (pos + 8 <= out.length) {
            int type = b.getShort(pos) & 0xffff;
            int size = b.getInt(pos + 4);
            if (size <= 0 || pos + size > out.length) break;
            if (type == 0x0001) {
                int headerSize = b.getShort(pos + 2) & 0xffff;
                int stringCount = b.getInt(pos + 8);
                int flags = b.getInt(pos + 16);
                int stringsStart = b.getInt(pos + 20);
                boolean utf8 = (flags & 0x100) != 0;
                for (int i = 0; i < stringCount; i++) {
                    int off = b.getInt(pos + headerSize + (i * 4));
                    int at = pos + stringsStart + off;
                    if (utf8) {
                        int len = b.get(at) & 0xff;
                        int p = at + 1;
                        if ((len & 0x80) != 0) {
                            len = ((len & 0x7f) << 8) | (b.get(p) & 0xff);
                            p++;
                        }
                        if (len != newPkg.length()) continue;
                        String cur = new String(out, p, len, java.nio.charset.StandardCharsets.UTF_8);
                        if (cur.equals(oldPkg)) {
                            byte[] nb = newPkg.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                            System.arraycopy(nb, 0, out, p, nb.length);
                        }
                    } else {
                        int len = b.getShort(at) & 0xffff;
                        int p = at + 2;
                        if ((len & 0x8000) != 0) {
                            len = ((len & 0x7fff) << 16) | (b.getShort(p) & 0xffff);
                            p += 2;
                        }
                        if (len != newPkg.length()) continue;
                        StringBuilder cur = new StringBuilder();
                        for (int k = 0; k < len; k++) cur.append(b.getChar(p + (k * 2)));
                        if (cur.toString().equals(oldPkg)) {
                            for (int k = 0; k < len; k++) {
                                b.putChar(p + (k * 2), newPkg.charAt(k));
                            }
                        }
                    }
                }
                pool = readStringPool(b, pos);
                poolPos = pos;
            } else if (type == 0x0102 && pool != null) {
                raiseMinSdk(b, out, pos, pool);
                patchProviders(b, out, pos, pool, poolPos, oldPkg, newPkg);
            }
            pos += size;
        }
        return out;
    }

    /**
     * A provider's authority is a literal string that usually starts with the package name
     * ({@code com.foo.app.provider}). Two packages may not own one authority, so every provider's
     * authorities are rewritten to start with the clone's package name — this is what makes a clone
     * installable next to the original instead of failing with INSTALL_FAILED_CONFLICTING_PROVIDER.
     */
    private static void patchProviders(ByteBuffer b, byte[] out, int chunkPos, List<String> pool, int poolPos,
                                       String oldPkg, String newPkg) {
        if (poolPos < 0) return;
        try {
            int headerSize = b.getShort(chunkPos + 2) & 0xffff;
            int ext = chunkPos + headerSize;
            int nameIdx = b.getInt(ext + 4);
            if (nameIdx < 0 || nameIdx >= pool.size()) return;
            String element = pool.get(nameIdx);
            boolean provider = "provider".equals(element);
            int attrStart = b.getShort(ext + 8) & 0xffff;
            int attrSize = b.getShort(ext + 10) & 0xffff;
            int attrCount = b.getShort(ext + 12) & 0xffff;
            for (int i = 0; i < attrCount; i++) {
                int a = ext + attrStart + (i * attrSize);
                int attrName = b.getInt(a + 4);
                if (attrName < 0 || attrName >= pool.size()) continue;
                String name = pool.get(attrName);
                // a provider's authorities, and any component's process name, carry the package name
                boolean wanted = (provider && "authorities".equals(name)) || "process".equals(name);
                if (!wanted) continue;
                int raw = b.getInt(a + 8);
                if (raw >= 0 && raw < pool.size()) {
                    patchPoolAll(b, out, poolPos, raw, oldPkg, newPkg);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Replaces every {@code oldPkg} inside string pool entry {@code idx}. A provider may list several
     * authorities ("com.app.provider;com.app.files"), so every occurrence has to go, and the names are the
     * same length, which keeps the patch in place.
     */
    private static void patchPoolAll(ByteBuffer b, byte[] out, int poolPos, int idx,
                                     String oldPkg, String newPkg) {
        int headerSize = b.getShort(poolPos + 2) & 0xffff;
        int flags = b.getInt(poolPos + 16);
        int stringsStart = b.getInt(poolPos + 20);
        boolean utf8 = (flags & 0x100) != 0;
        int off = b.getInt(poolPos + headerSize + (idx * 4));
        int at = poolPos + stringsStart + off;
        if (utf8) {
            int len = b.get(at) & 0xff;
            int p = at + 1;
            if ((len & 0x80) != 0) {
                len = ((len & 0x7f) << 8) | (b.get(p) & 0xff);
                p++;
            }
            if (len < oldPkg.length()) return;
            String cur = new String(out, p, len, java.nio.charset.StandardCharsets.UTF_8);
            if (!cur.contains(oldPkg)) return;
            byte[] nb = newPkg.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            byte[] ob = oldPkg.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            String replaced = cur.replace(oldPkg, newPkg);
            System.arraycopy(replaced.getBytes(java.nio.charset.StandardCharsets.UTF_8), 0, out, p, nb.length == 0 ? 0 : replaced.length());
        } else {
            int len = b.getShort(at) & 0xffff;
            int p = at + 2;
            if ((len & 0x8000) != 0) {
                len = ((len & 0x7fff) << 16) | (b.getShort(p) & 0xffff);
                p += 2;
            }
            if (len < oldPkg.length()) return;
            StringBuilder cur = new StringBuilder();
            for (int k = 0; k < len; k++) cur.append(b.getChar(p + (k * 2)));
            if (cur.indexOf(oldPkg) < 0) return;
            String replaced = cur.toString().replace(oldPkg, newPkg);
            for (int k = 0; k < len && k < replaced.length(); k++) b.putChar(p + (k * 2), replaced.charAt(k));
        }
    }

    /**
     * The clone is signed with APK Signature Scheme v2 only, which Android honours from API 24 on, so the
     * manifest's minSdkVersion is raised to 26 (the version this app itself runs on). Without this a
     * package that claims minSdk 21 would be rejected as unsigned on older devices.
     */
    private static void raiseMinSdk(ByteBuffer b, byte[] out, int chunkPos, List<String> pool) {
        try {
            int headerSize = b.getShort(chunkPos + 2) & 0xffff;
            int ext = chunkPos + headerSize;
            int nameIdx = b.getInt(ext + 4);
            if (nameIdx < 0 || nameIdx >= pool.size() || !"uses-sdk".equals(pool.get(nameIdx))) return;
            int attrStart = b.getShort(ext + 8) & 0xffff;
            int attrSize = b.getShort(ext + 10) & 0xffff;
            int attrCount = b.getShort(ext + 12) & 0xffff;
            for (int i = 0; i < attrCount; i++) {
                int a = ext + attrStart + (i * attrSize);
                int attrName = b.getInt(a + 4);
                if (attrName >= 0 && attrName < pool.size() && "minSdkVersion".equals(pool.get(attrName))) {
                    // typed value: size(2) res0(1) dataType(1) data(4); 0x10 = TYPE_INT_DEC
                    out[a + 15] = 0x10;
                    b.putInt(a + 16, 26);
                    return;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** The resource table carries the package name in a fixed 128-character UTF-16 field. */
    static byte[] patchArsc(byte[] table, String oldPkg, String newPkg) {
        byte[] out = table.clone();
        ByteBuffer b = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN);
        if (out.length < 12 || b.getShort(0) != 0x0002) return out;
        int pos = b.getInt(2) == 0 ? 12 : b.getShort(2);
        while (pos + 8 <= out.length) {
            int type = b.getShort(pos) & 0xffff;
            int size = b.getInt(pos + 4);
            if (size <= 0 || pos + size > out.length) break;
            if (type == 0x0200) { // RES_TABLE_PACKAGE_TYPE
                int nameAt = pos + 12;
                StringBuilder cur = new StringBuilder();
                for (int k = 0; k < 128; k++) {
                    char c = b.getChar(nameAt + (k * 2));
                    if (c == 0) break;
                    cur.append(c);
                }
                if (cur.toString().equals(oldPkg)) {
                    for (int k = 0; k < 128; k++) b.putChar(nameAt + (k * 2), (char) 0);
                    for (int k = 0; k < newPkg.length(); k++) b.putChar(nameAt + (k * 2), newPkg.charAt(k));
                }
            }
            pos += size;
        }
        return out;
    }

    // ---- zip -----------------------------------------------------------------------------------

    private static void rewriteZip(ZipFile zf, File outFile, Map<String, byte[]> patched) throws IOException {
        try (RandomAccessFile out = new RandomAccessFile(outFile, "rw")) {
            out.setLength(0);
            List<Object[]> central = new ArrayList<>();
            java.util.Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                String name = e.getName();
                boolean isDir = e.isDirectory();
                // the old signature files would claim a scheme the new archive no longer has
                if (isSignatureFile(name)) continue;
                byte[] fixed = patched.get(name);
                boolean store = isDir || "resources.arsc".equals(name);
                long localOffset = out.getFilePointer();
                byte[] nameBytes = name.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                int method = store ? 0 : 8;
                long crc = 0;
                long csize = 0;
                long usize = 0;

                byte[] extra = null;
                if ("resources.arsc".equals(name)) {
                    // 4-byte alignment of the data, as Android 11+ wants for resources.arsc
                    int nameAndHeader = 30 + nameBytes.length;
                    int pad = (int) ((4 - ((localOffset + nameAndHeader + 4) % 4)) % 4);
                    extra = new byte[4 + pad];
                    extra[0] = (byte) 0x35;   // 0xd935, the id zipalign uses
                    extra[1] = (byte) 0xd9;
                    extra[2] = (byte) pad;
                    extra[3] = 0;
                }
                int extraLen = extra == null ? 0 : extra.length;
                writeLocalHeader(out, nameBytes, method, extra);
                long dataStart = out.getFilePointer();
                if (isDir) {
                    crc = 0;
                    csize = 0;
                    usize = 0;
                } else {
                    CRC32 crc32 = new CRC32();
                    if (store) {
                        byte[] data = fixed != null ? fixed : readAll(zf.getInputStream(e));
                        crc32.update(data);
                        out.write(data);
                        usize = data.length;
                        csize = data.length;
                        crc = crc32.getValue();
                    } else {
                        java.util.zip.Deflater def = new java.util.zip.Deflater(java.util.zip.Deflater.DEFAULT_COMPRESSION, true);
                        java.io.OutputStream rafOut = new java.io.OutputStream() {
                            @Override
                            public void write(int b) throws IOException {
                                out.write(b);
                            }

                            @Override
                            public void write(byte[] b, int off, int len) throws IOException {
                                out.write(b, off, len);
                            }
                        };
                        java.util.zip.DeflaterOutputStream dos = new java.util.zip.DeflaterOutputStream(
                                rafOut, def, 65536);
                        try (InputStream in = fixed != null
                                ? new java.io.ByteArrayInputStream(fixed) : zf.getInputStream(e)) {
                            byte[] buf = new byte[65536];
                            int r;
                            while ((r = in.read(buf)) > 0) {
                                dos.write(buf, 0, r);
                                crc32.update(buf, 0, r);
                                usize += r;
                            }
                        }
                        dos.finish();
                        def.end();
                        csize = out.getFilePointer() - dataStart;
                        crc = crc32.getValue();
                    }
                }
                long afterData = out.getFilePointer();
                // patch the local header with the real crc and sizes
                out.seek(localOffset + 14);
                writeIntLE(out, (int) crc);
                writeIntLE(out, (int) csize);
                writeIntLE(out, (int) usize);
                out.seek(afterData);
                central.add(new Object[]{nameBytes, method, crc, csize, usize, localOffset, extraLen});
            }

            long cdStart = out.getFilePointer();
            for (Object[] c : central) {
                byte[] nameBytes = (byte[]) c[0];
                int method = (Integer) c[1];
                long crc = (Long) c[2];
                long csize = (Long) c[3];
                long usize = (Long) c[4];
                long localOffset = (Long) c[5];
                writeIntLE(out, 0x02014b50);         // central directory header
                writeShortLE(out, 0x0201);           // version made by
                writeShortLE(out, 20);               // version needed
                writeShortLE(out, 0);                // flags
                writeShortLE(out, method);
                writeShortLE(out, 0);                // time
                writeShortLE(out, 0);                // date
                writeIntLE(out, (int) crc);
                writeIntLE(out, (int) csize);
                writeIntLE(out, (int) usize);
                writeShortLE(out, nameBytes.length);
                writeShortLE(out, 0);                // extra
                writeShortLE(out, 0);                // comment
                writeShortLE(out, 0);                // disk
                writeShortLE(out, 0);                // internal attrs
                writeIntLE(out, 0);                  // external attrs
                writeIntLE(out, (int) localOffset);
                out.write(nameBytes);
            }
            long cdSize = out.getFilePointer() - cdStart;
            writeIntLE(out, 0x06054b50);
            writeShortLE(out, 0);
            writeShortLE(out, 0);
            writeShortLE(out, central.size());
            writeShortLE(out, central.size());
            writeIntLE(out, (int) cdSize);
            writeIntLE(out, (int) cdStart);
            writeShortLE(out, 0);
        }
    }

    private static boolean isSignatureFile(String name) {
        String upper = name.toUpperCase(java.util.Locale.US);
        if (!upper.startsWith("META-INF/")) return false;
        return upper.endsWith(".SF") || upper.endsWith(".RSA") || upper.endsWith(".DSA")
                || upper.endsWith(".EC") || upper.equals("META-INF/MANIFEST.MF");
    }

    private static void writeLocalHeader(RandomAccessFile out, byte[] name, int method, byte[] extra)
            throws IOException {
        int extraLen = extra == null ? 0 : extra.length;
        writeIntLE(out, 0x04034b50);
        writeShortLE(out, 20);
        writeShortLE(out, 0);
        writeShortLE(out, method);
        writeShortLE(out, 0);
        writeShortLE(out, 0);
        writeIntLE(out, 0);
        writeIntLE(out, 0);
        writeIntLE(out, 0);
        writeShortLE(out, name.length);
        writeShortLE(out, extraLen);
        out.write(name);
        if (extraLen > 0) out.write(extra);
    }

    private static void writeIntLE(RandomAccessFile out, int v) throws IOException {
        out.write(v & 0xff);
        out.write((v >>> 8) & 0xff);
        out.write((v >>> 16) & 0xff);
        out.write((v >>> 24) & 0xff);
    }

    private static void writeShortLE(RandomAccessFile out, int v) throws IOException {
        out.write(v & 0xff);
        out.write((v >>> 8) & 0xff);
    }

    // ---- v2 signing ----------------------------------------------------------------------------

    /** Signs the archive with APK Signature Scheme v2, streaming so a big APK does not blow the heap. */
    static void sign(File unsigned, File signed, PrivateKey key, X509Certificate cert) throws Exception {
        try (RandomAccessFile in = new RandomAccessFile(unsigned, "r")) {
            long length = in.length();
            if (length < 22) throw new IOException("Not an APK");
            // find the end of central directory in the last 64 KB
            int tailLen = (int) Math.min(65558, length);
            byte[] tail = new byte[tailLen];
            in.seek(length - tailLen);
            in.readFully(tail);
            int eocdInTail = -1;
            for (int i = tailLen - 22; i >= 0; i--) {
                if (readInt(tail, i) == 0x06054b50) {
                    eocdInTail = i;
                    break;
                }
            }
            if (eocdInTail < 0) throw new IOException("No end of central directory");
            long eocdOffset = length - tailLen + eocdInTail;
            int cdSize = readInt(tail, eocdInTail + 12);
            int cdOffset = readInt(tail, eocdInTail + 16);
            int eocdLen = (int) (length - eocdOffset);
            byte[] eocdBytes = java.util.Arrays.copyOfRange(tail, eocdInTail, eocdInTail + eocdLen);
            byte[] eocdPatched = eocdBytes.clone();
            putInt(eocdPatched, 16, cdOffset); // where the signing block will start

            byte[] digest = streamingDigest(in, cdOffset, cdSize, eocdPatched);

            byte[] blockBytes = signingBlock(digest, key, cert);

            try (java.io.FileOutputStream out = new java.io.FileOutputStream(signed)) {
                copy(in, out, 0, cdOffset);
                out.write(blockBytes);
                copy(in, out, cdOffset, length);
                // rewrite the EOCD that the copy above already wrote, with the moved CD offset
                long eocdAt = cdOffset + blockBytes.length + (eocdOffset - cdOffset);
                byte[] finalEocd = eocdBytes.clone();
                putInt(finalEocd, 16, cdOffset + blockBytes.length);
                out.flush();
                try (RandomAccessFile fix = new RandomAccessFile(signed, "rw")) {
                    fix.seek(eocdAt);
                    fix.write(finalEocd);
                }
            }
        }
    }

    private static void copy(RandomAccessFile in, java.io.OutputStream out, long from, long to) throws IOException {
        in.seek(from);
        byte[] buf = new byte[1024 * 256];
        long left = to - from;
        while (left > 0) {
            int n = in.read(buf, 0, (int) Math.min(buf.length, left));
            if (n < 0) break;
            out.write(buf, 0, n);
            left -= n;
        }
    }

    /** The v2 digest, computed by reading the three sections in 1 MB chunks. */
    private static byte[] streamingDigest(RandomAccessFile in, long cdOffset, int cdSize, byte[] eocdPatched)
            throws Exception {
        java.util.List<byte[]> chunkDigests = new java.util.ArrayList<>();
        // 1. contents of the ZIP entries, 2. the central directory, 3. the EOCD
        digestRange(in, 0, cdOffset, chunkDigests);
        digestRange(in, cdOffset, cdOffset + cdSize, chunkDigests);
        int s3Len = eocdPatched.length;
        for (int off = 0; off < s3Len; off += 1024 * 1024) {
            int len = Math.min(1024 * 1024, s3Len - off);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update((byte) 0xa5);
            md.update(uint32(len));
            md.update(eocdPatched, off, len);
            chunkDigests.add(md.digest());
        }
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update((byte) 0x5a);
        md.update(uint32(chunkDigests.size()));
        for (byte[] d : chunkDigests) md.update(d);
        return md.digest();
    }

    private static void digestRange(RandomAccessFile in, long from, long to, java.util.List<byte[]> out)
            throws Exception {
        in.seek(from);
        byte[] buf = new byte[1024 * 1024];
        long left = to - from;
        while (left > 0) {
            int len = (int) Math.min(buf.length, left);
            in.readFully(buf, 0, len);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update((byte) 0xa5);
            md.update(uint32(len));
            md.update(buf, 0, len);
            out.add(md.digest());
            left -= len;
        }
    }

    /** The signed-data / signatures / public key structure wrapped in the APK Signing Block. */
    private static byte[] signingBlock(byte[] digest, PrivateKey key, X509Certificate cert) throws Exception {
        ByteArrayOutputStream signedData = new ByteArrayOutputStream();
        ByteArrayOutputStream digests = new ByteArrayOutputStream();
        ByteArrayOutputStream one = new ByteArrayOutputStream();
        writeIntLE(one, SIG_RSA_PKCS1_SHA256);
        writeLp(one, digest);
        writeLp(digests, one.toByteArray());
        writeLp(signedData, digests.toByteArray());

        ByteArrayOutputStream certs = new ByteArrayOutputStream();
        writeLp(certs, cert.getEncoded());
        writeLp(signedData, certs.toByteArray());
        writeLp(signedData, new byte[0]); // additional attributes

        byte[] signedDataBytes = signedData.toByteArray();
        Signature s = Signature.getInstance("SHA256withRSA");
        s.initSign(key);
        s.update(signedDataBytes);
        byte[] sig = s.sign();

        ByteArrayOutputStream signatures = new ByteArrayOutputStream();
        ByteArrayOutputStream sigOne = new ByteArrayOutputStream();
        writeIntLE(sigOne, SIG_RSA_PKCS1_SHA256);
        writeLp(sigOne, sig);
        writeLp(signatures, sigOne.toByteArray());

        ByteArrayOutputStream signer = new ByteArrayOutputStream();
        writeLp(signer, signedDataBytes);
        writeLp(signer, signatures.toByteArray());
        writeLp(signer, cert.getPublicKey().getEncoded());

        ByteArrayOutputStream signers = new ByteArrayOutputStream();
        writeLp(signers, signer.toByteArray());
        ByteArrayOutputStream v2 = new ByteArrayOutputStream();
        writeLp(v2, signers.toByteArray());

        byte[] v2Bytes = v2.toByteArray();
        int pairSize = 8 + 4 + v2Bytes.length;
        ByteArrayOutputStream block = new ByteArrayOutputStream();
        writeLongLE(block, pairSize + 8 + 16);
        writeLongLE(block, 4 + v2Bytes.length);
        writeIntLE(block, V2_BLOCK_ID);
        block.write(v2Bytes);
        writeLongLE(block, pairSize + 8 + 16);
        block.write("APK Sig Block 42".getBytes("UTF-8"));
        return block.toByteArray();
    }

    /**
     * The CHUNKED_SHA256 digest of APK Signature Scheme v2, exactly as apksig computes it:
     * every 1 MB chunk is hashed as 0xa5 + uint32 length + bytes, then the whole is hashed as
     * 0x5a + uint32 chunk count + the chunk digests.
     */
    private static byte[] contentDigest(byte[] beforeCd, byte[] cd, byte[] eocd) throws Exception {
        java.util.List<byte[]> chunkDigests = new java.util.ArrayList<>();
        byte[][] sections = {beforeCd, cd, eocd};
        for (byte[] section : sections) {
            int offset = 0;
            while (offset < section.length) {
                int len = Math.min(1024 * 1024, section.length - offset);
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                md.update((byte) 0xa5);
                md.update(uint32(len));
                md.update(section, offset, len);
                chunkDigests.add(md.digest());
                offset += len;
            }
        }
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update((byte) 0x5a);
        md.update(uint32(chunkDigests.size()));
        for (byte[] d : chunkDigests) md.update(d);
        return md.digest();
    }

    private static byte[] uint32(int v) {
        return new byte[]{(byte) v, (byte) (v >>> 8), (byte) (v >>> 16), (byte) (v >>> 24)};
    }

    private static int findEocd(byte[] apk) {
        for (int i = apk.length - 22; i >= 0 && i > apk.length - 65558; i--) {
            if (readInt(apk, i) == 0x06054b50) return i;
        }
        throw new IllegalStateException("No end of central directory");
    }

    private static int readInt(byte[] b, int at) {
        return (b[at] & 0xff) | ((b[at + 1] & 0xff) << 8) | ((b[at + 2] & 0xff) << 16) | ((b[at + 3] & 0xff) << 24);
    }

    private static void putInt(byte[] b, int at, int v) {
        b[at] = (byte) v;
        b[at + 1] = (byte) (v >>> 8);
        b[at + 2] = (byte) (v >>> 16);
        b[at + 3] = (byte) (v >>> 24);
    }

    private static void writeIntLE(ByteArrayOutputStream out, int v) {
        out.write(v & 0xff);
        out.write((v >>> 8) & 0xff);
        out.write((v >>> 16) & 0xff);
        out.write((v >>> 24) & 0xff);
    }

    private static void writeLongLE(ByteArrayOutputStream out, long v) {
        for (int i = 0; i < 8; i++) out.write((int) ((v >>> (8 * i)) & 0xff));
    }

    private static void writeLp(ByteArrayOutputStream out, byte[] data) {
        writeIntLE(out, data.length);
        out.write(data, 0, data.length);
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        int r;
        while ((r = in.read(buf)) > 0) bos.write(buf, 0, r);
        return bos.toByteArray();
    }
}
