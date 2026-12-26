package com.packageme.installer;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/** Plain-JVM test for ClamCvd + ApkScan. Run: see tests/run.sh. Exits non-zero on the first failure. */
public class ClamTest {
    static int checks = 0;
    static void ok(boolean c, String what) { checks++; if (!c) { System.out.println("FAIL: " + what); System.exit(1); } System.out.println("ok   " + what); }

    static String hex(byte[] d) { StringBuilder s = new StringBuilder(); for (byte b : d) s.append(String.format("%02x", b)); return s.toString(); }
    static byte[] dig(String alg, byte[] d) throws Exception { return MessageDigest.getInstance(alg).digest(d); }

    static byte[] tarEntry(String name, byte[] data) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] h = new byte[512];
        byte[] nb = name.getBytes(StandardCharsets.UTF_8);
        System.arraycopy(nb, 0, h, 0, nb.length);
        byte[] sz = String.format("%011o", data.length).getBytes(); System.arraycopy(sz, 0, h, 124, sz.length);
        h[156] = '0';
        o.write(h); o.write(data);
        int pad = (512 - data.length % 512) % 512; o.write(new byte[pad]);
        return o.toByteArray();
    }

    static byte[] cvd(Map<String, String> files, int version) throws Exception {
        ByteArrayOutputStream tar = new ByteArrayOutputStream();
        for (Map.Entry<String, String> e : files.entrySet()) tar.write(tarEntry(e.getKey(), e.getValue().getBytes(StandardCharsets.UTF_8)));
        tar.write(new byte[1024]);
        ByteArrayOutputStream gz = new ByteArrayOutputStream();
        GZIPOutputStream g = new GZIPOutputStream(gz); g.write(tar.toByteArray()); g.close();
        byte[] payload = gz.toByteArray();
        String head = "ClamAV-VDB:09 Nov 2026 09-24 -0500:" + version + ":42:90:" + hex(dig("MD5", payload)) + ":SIG:builder:1700000000";
        byte[] hd = new byte[512]; Arrays.fill(hd, (byte) ' ');
        System.arraycopy(head.getBytes(), 0, hd, 0, head.length());
        ByteArrayOutputStream o = new ByteArrayOutputStream(); o.write(hd); o.write(payload);
        return o.toByteArray();
    }

    static final class MapStore implements ApkScan.Store {
        final Map<String, String> sigs = new HashMap<String, String>();
        final Set<String> fp = new HashSet<String>();
        static String key(byte[] h, long sz) { return hex(h) + ":" + sz; }
        void put(char kind, byte[] h, long sz, String name) {
            if (kind == 'F') { fp.add(hex(h) + ":" + sz); fp.add(hex(h) + ":-1"); }
            else sigs.put(hex(h) + ":" + sz, name);
        }
        public String find(byte[] h, long sz) { String a = sigs.get(key(h, sz)); return a != null ? a : sigs.get(hex(h) + ":-1"); }
        public boolean whitelisted(byte[] h, long sz) { return fp.contains(key(h, sz)); }
    }

    public static void main(String[] a) throws Exception {
        // ---- build a fake APK containing a "malicious" classes.dex and a harmless one --------------------------------
        byte[] bad = "pretend this is a malicious dex payload".getBytes();
        byte[] fine = "perfectly normal resource".getBytes();
        byte[] fpd = "looks bad but is whitelisted".getBytes();
        byte[] wild = "wildcard size sample".getBytes();
        File apk = File.createTempFile("tst", ".apk");
        ZipOutputStream zo = new ZipOutputStream(new FileOutputStream(apk));
        for (Object[] e : new Object[][]{{"classes.dex", bad}, {"res/a.png", fine}, {"assets/fp.bin", fpd}, {"lib/w.so", wild}}) {
            zo.putNextEntry(new ZipEntry((String) e[0])); zo.write((byte[]) e[1]); zo.closeEntry();
        }
        zo.close();

        // ---- build a fake database ----------------------------------------------------------------------------------
        Map<String, String> files = new LinkedHashMap<String, String>();
        files.put("daily.hsb",
                hex(dig("SHA-256", bad)) + ":" + bad.length + ":Andr.Trojan.Test-1:73\n" +
                hex(dig("SHA-1", fpd)) + ":" + fpd.length + ":Andr.Trojan.FalseAlarm-2\n" +
                "deadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeefdeadbeef:10:Win.Trojan.Other-3\n" +
                "notahex:1:broken\n# comment line that is long enough to pass the length check at all\n");
        files.put("daily.hdb", hex(dig("MD5", wild)) + ":*:Unix.Trojan.Wildcard-4\n");
        files.put("daily.fp", hex(dig("MD5", fpd)) + ":" + fpd.length + ":FP\n");
        files.put("daily.sfp", hex(dig("SHA-1", fpd)) + ":" + fpd.length + ":FP\n");
        files.put("daily.ldb", "Some.Logical;Target:0;0&1;aa;bb\n");       // must be ignored without error
        byte[] db = cvd(files, 27999);

        // ---- header ------------------------------------------------------------------------------------------------
        ClamCvd.Header h = ClamCvd.parseHeader(Arrays.copyOf(db, 512));
        ok(h.version == 27999 && h.sigs == 42, "header version/sigs parsed");

        // ---- parse everything (Android-only off) ---------------------------------------------------------------------
        MapStore all = new MapStore(); final int[] n = {0};
        ClamCvd.read(new ByteArrayInputStream(db), (k, hh, sz, nm) -> { all.put(k, hh, sz, nm); n[0]++; }, false);
        ok(n[0] == 6, "6 usable lines read when not filtering (got " + n[0] + ")");
        ok(all.sigs.size() == 4, "4 detections kept (Win.* included)");

        // ---- android-only filter -------------------------------------------------------------------------------------
        MapStore ms = new MapStore();
        ClamCvd.read(new ByteArrayInputStream(db), (k, hh, sz, nm) -> ms.put(k, hh, sz, nm), true);
        ok(ms.sigs.size() == 3 && !ms.sigs.containsValue("Win.Trojan.Other-3"), "android-only drops Win.* detections");

        // ---- scan --------------------------------------------------------------------------------------------------
        ApkScan.Result r = ApkScan.scan(apk, ms);
        Set<String> hit = new TreeSet<String>();
        for (ApkScan.Hit x : r.hits) hit.add(x.entry + "=" + x.name);
        System.out.println("     hits: " + hit);
        ok(hit.contains("classes.dex=Andr.Trojan.Test-1"), "sha256 signature found inside APK");
        ok(hit.contains("lib/w.so=Unix.Trojan.Wildcard-4"), "md5 wildcard-size signature found inside APK");
        ok(!hit.toString().contains("assets/fp.bin"), "false-positive list suppresses the match");
        ok(!hit.toString().contains("res/a.png"), "clean file not flagged");
        ok(r.hits.size() == 2 && r.files == 5, "5 files hashed (APK + 4 entries), 2 hits");

        // ---- whole-file match --------------------------------------------------------------------------------------
        MessageDigest sh = MessageDigest.getInstance("SHA-256");
        byte[] apkBytes = java.nio.file.Files.readAllBytes(apk.toPath());
        MapStore whole = new MapStore(); whole.put('S', sh.digest(apkBytes), apkBytes.length, "Andr.Whole.File-9");
        ok(ApkScan.scan(apk, whole).hits.size() == 1, "whole-APK hash matches");

        // ---- integrity: flip a byte in the payload -------------------------------------------------------------------
        byte[] broken = db.clone(); broken[600] ^= 0x55;
        boolean threw = false;
        try { ClamCvd.read(new ByteArrayInputStream(broken), (k, hh, sz, nm) -> { }, false); } catch (IOException e) { threw = true; System.out.println("     (" + e.getMessage() + ")"); }
        ok(threw, "corrupted database is rejected");

        // ---- truncated download --------------------------------------------------------------------------------------
        threw = false;
        try { ClamCvd.read(new ByteArrayInputStream(Arrays.copyOf(db, db.length - 40)), (k, hh, sz, nm) -> { }, false); } catch (IOException e) { threw = true; }
        ok(threw, "truncated database is rejected");

        // ---- not a database / not a zip ----------------------------------------------------------------------------
        threw = false;
        try { ClamCvd.read(new ByteArrayInputStream(new byte[2000]), (k, hh, sz, nm) -> { }, false); } catch (IOException e) { threw = true; }
        ok(threw, "random bytes are rejected as a database");
        File junk = File.createTempFile("jnk", ".apk"); java.nio.file.Files.write(junk.toPath(), "not a zip at all".getBytes());
        ApkScan.Result jr = ApkScan.scan(junk, ms);
        ok(jr.files == 1 && jr.note.length() > 0, "non-zip file: hashed whole, and a note says the archive was unreadable");

        // ---- keyless community feed lists ---------------------------------------------------------------------------
        String feed = "# header comment that is long enough to be considered a line\n" +
                "hash,family,source\n" +
                hex(dig("SHA-256", fine)) + "\n" +                                  // bare sha256
                hex(dig("MD5", bad)) + ",Trojan.X,mb\r\n" +                          // csv-style md5 with CRLF
                hex(dig("SHA-1", wild)).toUpperCase() + " extra\n" +                // upper case sha1 + trailing text
                "zz" + hex(dig("SHA-256", bad)).substring(2) + "\n" +               // not hex
                hex(dig("SHA-256", bad)) + "x\n" +                                  // hex run followed by junk
                hex(dig("MD5", bad)).substring(0, 31) + "\n\n";                    // wrong length
        MapStore fs = new MapStore(); final int[] fc = {0};
        int accepted = HashFeed.read(new ByteArrayInputStream(feed.getBytes()), "Malware.CommunityList", (k, hh, sz, nm) -> { fs.put(k, hh, sz, nm); fc[0]++; });
        ok(accepted == 3 && fc[0] == 3, "feed reader accepts exactly the 3 valid hashes (got " + accepted + ")");
        ApkScan.Result fr = ApkScan.scan(apk, fs);
        Set<String> fh = new TreeSet<String>(); for (ApkScan.Hit x2 : fr.hits) fh.add(x2.entry);
        ok(fh.contains("res/a.png") && fh.contains("classes.dex") && fh.contains("lib/w.so"), "feed hashes (sha256, md5, sha1) match files inside the APK: " + fh);

        System.out.println("\nALL " + checks + " CHECKS PASSED");
    }
}
