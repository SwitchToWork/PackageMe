package com.packageme.installer

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.X509Certificate
import java.util.ArrayList
import java.util.LinkedHashMap
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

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
object Clone {

    /** Signature algorithm id for RSASSA-PKCS1-v1_5 with SHA2-256, as APK Signature Scheme v2 names it. */
    private const val SIG_RSA_PKCS1_SHA256 = 0x0103
    private const val V2_BLOCK_ID = 0x7109871a

    /** Optional progress hook: the UI shows these as the clone is built. */
    fun interface Steps {
        fun step(what: String)
    }

    class Result {
        @JvmField
        var ok: Boolean = false

        @JvmField
        var message: String = ""

        @JvmField
        var file: File? = null

        @JvmField
        var newPackage: String = ""
    }

    /** A clone name of the same length as [pkg], so the manifest can be patched in place. */
    fun cloneName(pkg: String, index: Int): String {
        if (pkg.length < 4) return pkg
        val tail = Math.min(3, pkg.length - 2)
        val base = pkg.substring(0, pkg.length - tail)
        // base-26, letters only, so the first character of the tail stays a letter
        val sb = StringBuilder()
        var n = index
        for (i in 0 until tail) {
            sb.insert(0, ('a' + (n % 26)))
            n /= 26
        }
        val name = base + sb
        return if (name == pkg) cloneName(pkg, index + 1) else name
    }

    /** Reads the package name out of an APK's binary manifest. */
    fun packageOf(apk: File): String? {
        ZipFile(apk).use { zf ->
            val e = zf.getEntry("AndroidManifest.xml") ?: return null
            val xml = readAll(zf.getInputStream(e))
            return manifestPackage(xml)
        }
    }

    fun cloneApk(`in`: File, out: File, newPackage: String, key: PrivateKey, cert: X509Certificate): Result {
        return cloneApk(`in`, out, newPackage, key, cert, null)
    }

    fun cloneApk(
        `in`: File,
        out: File,
        newPackage: String,
        key: PrivateKey,
        cert: X509Certificate,
        steps: Steps?
    ): Result {
        val r = Result()
        r.newPackage = newPackage
        val tmp = File(out.parentFile, out.name + ".tmp")
        try {
            val patched = LinkedHashMap<String, ByteArray>()
            ZipFile(`in`).use { zf ->
                val manifest = zf.getEntry("AndroidManifest.xml")
                if (manifest == null) {
                    r.message = "No AndroidManifest.xml"
                    return r
                }
                val xml = readAll(zf.getInputStream(manifest))
                val oldPackage = manifestPackage(xml)
                if (oldPackage == null) {
                    r.message = "Cannot read the package name"
                    return r
                }
                if (oldPackage.length != newPackage.length) {
                    r.message = "Clone name must be " + oldPackage.length + " characters"
                    return r
                }
                patched["AndroidManifest.xml"] = patchManifest(xml, oldPackage, newPackage)
                if (steps != null) steps.step("Changing the package name")
                val arsc = zf.getEntry("resources.arsc")
                if (arsc != null) {
                    val table = readAll(zf.getInputStream(arsc))
                    patched["resources.arsc"] = patchArsc(table, oldPackage, newPackage)
                }
                rewriteZip(zf, tmp, patched)
            }
            if (steps != null) steps.step("Rebuilding the APK")
            sign(tmp, out, key, cert)
            if (steps != null) steps.step("Signing the clone")
            tmp.delete()
            r.ok = true
            r.file = out
            r.message = "Cloned as $newPackage"
            return r
        } catch (t: Throwable) {
            r.message = t.message.toString()
            tmp.delete()
            return r
        }
    }

    // ---- binary manifest -----------------------------------------------------------------------

    /** The `package` attribute value of the manifest element. */
    fun manifestPackage(xml: ByteArray): String? {
        try {
            val b = ByteBuffer.wrap(xml).order(ByteOrder.LITTLE_ENDIAN)
            if (b.getInt(0) != 0x00080003) return null
            var pos = 8
            var pool: MutableList<String>? = null
            while (pos + 8 <= xml.size) {
                val type = b.getShort(pos).toInt() and 0xffff
                val headerSize = b.getShort(pos + 2).toInt() and 0xffff
                val size = b.getInt(pos + 4)
                if (size <= 0 || pos + size > xml.size) break
                if (type == 0x0001) {
                    pool = readStringPool(b, pos)
                } else if (type == 0x0102) {
                    val p = pool
                    if (p != null) {
                        // START_ELEMENT: find the attribute whose name is "package"
                        val ext = pos + headerSize
                        val attrStart = b.getShort(ext + 8).toInt() and 0xffff
                        val attrSize = b.getShort(ext + 10).toInt() and 0xffff
                        val attrCount = b.getShort(ext + 12).toInt() and 0xffff
                        for (i in 0 until attrCount) {
                            val a = ext + attrStart + (i * attrSize)
                            val nameIdx = b.getInt(a + 4)
                            val rawIdx = b.getInt(a + 8)
                            if (nameIdx >= 0 && nameIdx < p.size && "package" == p[nameIdx]) {
                                if (rawIdx >= 0 && rawIdx < p.size) return p[rawIdx]
                            }
                        }
                    }
                }
                pos += size
            }
        } catch (ignored: Throwable) {
        }
        return null
    }

    private fun readStringPool(b: ByteBuffer, chunk: Int): MutableList<String> {
        val headerSize = b.getShort(chunk + 2).toInt() and 0xffff
        val stringCount = b.getInt(chunk + 8)
        val flags = b.getInt(chunk + 16)
        val stringsStart = b.getInt(chunk + 20)
        val utf8 = (flags and 0x100) != 0
        val out = ArrayList<String>(stringCount)
        for (i in 0 until stringCount) {
            val off = b.getInt(chunk + headerSize + (i * 4))
            val at = chunk + stringsStart + off
            try {
                if (utf8) {
                    var len = b.get(at).toInt() and 0xff
                    var p = at + 1
                    if ((len and 0x80) != 0) {
                        len = ((len and 0x7f) shl 8) or (b.get(p).toInt() and 0xff)
                        p++
                    }
                    val s = ByteArray(len)
                    for (k in 0 until len) s[k] = b.get(p + k)
                    out.add(String(s, Charsets.UTF_8))
                } else {
                    var len = b.getShort(at).toInt() and 0xffff
                    var p = at + 2
                    if ((len and 0x8000) != 0) {
                        len = ((len and 0x7fff) shl 16) or (b.getShort(p).toInt() and 0xffff)
                        p += 2
                    }
                    val s = CharArray(len)
                    for (k in 0 until len) s[k] = b.getChar(p + (k * 2))
                    out.add(String(s))
                }
            } catch (t: Throwable) {
                out.add("")
            }
        }
        return out
    }

    /** Rewrites every pool entry that equals the old package name; the length never changes. */
    fun patchManifest(xml: ByteArray, oldPkg: String, newPkg: String): ByteArray {
        val out = xml.clone()
        val b = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 8
        var pool: MutableList<String>? = null
        var poolPos = -1
        while (pos + 8 <= out.size) {
            val type = b.getShort(pos).toInt() and 0xffff
            val size = b.getInt(pos + 4)
            if (size <= 0 || pos + size > out.size) break
            if (type == 0x0001) {
                val headerSize = b.getShort(pos + 2).toInt() and 0xffff
                val stringCount = b.getInt(pos + 8)
                val flags = b.getInt(pos + 16)
                val stringsStart = b.getInt(pos + 20)
                val utf8 = (flags and 0x100) != 0
                for (i in 0 until stringCount) {
                    val off = b.getInt(pos + headerSize + (i * 4))
                    val at = pos + stringsStart + off
                    if (utf8) {
                        var len = b.get(at).toInt() and 0xff
                        var p = at + 1
                        if ((len and 0x80) != 0) {
                            len = ((len and 0x7f) shl 8) or (b.get(p).toInt() and 0xff)
                            p++
                        }
                        if (len != newPkg.length) continue
                        val cur = String(out, p, len, Charsets.UTF_8)
                        if (cur == oldPkg) {
                            val nb = newPkg.toByteArray(Charsets.UTF_8)
                            System.arraycopy(nb, 0, out, p, nb.size)
                        }
                    } else {
                        var len = b.getShort(at).toInt() and 0xffff
                        var p = at + 2
                        if ((len and 0x8000) != 0) {
                            len = ((len and 0x7fff) shl 16) or (b.getShort(p).toInt() and 0xffff)
                            p += 2
                        }
                        if (len != newPkg.length) continue
                        val cur = StringBuilder()
                        for (k in 0 until len) cur.append(b.getChar(p + (k * 2)))
                        if (cur.toString() == oldPkg) {
                            for (k in 0 until len) {
                                b.putChar(p + (k * 2), newPkg[k])
                            }
                        }
                    }
                }
                pool = readStringPool(b, pos)
                poolPos = pos
            } else if (type == 0x0102) {
                val p = pool
                if (p != null) {
                    raiseMinSdk(b, out, pos, p)
                    patchProviders(b, out, pos, p, poolPos, oldPkg, newPkg)
                }
            }
            pos += size
        }
        return out
    }

    /**
     * A provider's authority is a literal string that usually starts with the package name
     * (`com.foo.app.provider`). Two packages may not own one authority, so every provider's
     * authorities are rewritten to start with the clone's package name — this is what makes a clone
     * installable next to the original instead of failing with INSTALL_FAILED_CONFLICTING_PROVIDER.
     */
    private fun patchProviders(
        b: ByteBuffer,
        out: ByteArray,
        chunkPos: Int,
        pool: List<String>,
        poolPos: Int,
        oldPkg: String,
        newPkg: String
    ) {
        if (poolPos < 0) return
        try {
            val headerSize = b.getShort(chunkPos + 2).toInt() and 0xffff
            val ext = chunkPos + headerSize
            val nameIdx = b.getInt(ext + 4)
            if (nameIdx < 0 || nameIdx >= pool.size) return
            val element = pool[nameIdx]
            val provider = "provider" == element
            val attrStart = b.getShort(ext + 8).toInt() and 0xffff
            val attrSize = b.getShort(ext + 10).toInt() and 0xffff
            val attrCount = b.getShort(ext + 12).toInt() and 0xffff
            for (i in 0 until attrCount) {
                val a = ext + attrStart + (i * attrSize)
                val attrName = b.getInt(a + 4)
                if (attrName < 0 || attrName >= pool.size) continue
                val name = pool[attrName]
                // a provider's authorities, and any component's process name, carry the package name
                val wanted = (provider && "authorities" == name) || "process" == name
                if (!wanted) continue
                val raw = b.getInt(a + 8)
                if (raw >= 0 && raw < pool.size) {
                    patchPoolAll(b, out, poolPos, raw, oldPkg, newPkg)
                }
            }
        } catch (ignored: Throwable) {
        }
    }

    /**
     * Replaces every [oldPkg] inside string pool entry [idx]. A provider may list several
     * authorities ("com.app.provider;com.app.files"), so every occurrence has to go, and the names are the
     * same length, which keeps the patch in place.
     */
    private fun patchPoolAll(
        b: ByteBuffer,
        out: ByteArray,
        poolPos: Int,
        idx: Int,
        oldPkg: String,
        newPkg: String
    ) {
        val headerSize = b.getShort(poolPos + 2).toInt() and 0xffff
        val flags = b.getInt(poolPos + 16)
        val stringsStart = b.getInt(poolPos + 20)
        val utf8 = (flags and 0x100) != 0
        val off = b.getInt(poolPos + headerSize + (idx * 4))
        val at = poolPos + stringsStart + off
        if (utf8) {
            var len = b.get(at).toInt() and 0xff
            var p = at + 1
            if ((len and 0x80) != 0) {
                len = ((len and 0x7f) shl 8) or (b.get(p).toInt() and 0xff)
                p++
            }
            if (len < oldPkg.length) return
            val cur = String(out, p, len, Charsets.UTF_8)
            if (!cur.contains(oldPkg)) return
            val nb = newPkg.toByteArray(Charsets.UTF_8)
            val ob = oldPkg.toByteArray(Charsets.UTF_8)
            val replaced = cur.replace(oldPkg, newPkg)
            System.arraycopy(
                replaced.toByteArray(Charsets.UTF_8), 0, out, p,
                if (nb.isEmpty()) 0 else replaced.length
            )
        } else {
            var len = b.getShort(at).toInt() and 0xffff
            var p = at + 2
            if ((len and 0x8000) != 0) {
                len = ((len and 0x7fff) shl 16) or (b.getShort(p).toInt() and 0xffff)
                p += 2
            }
            if (len < oldPkg.length) return
            val cur = StringBuilder()
            for (k in 0 until len) cur.append(b.getChar(p + (k * 2)))
            if (cur.indexOf(oldPkg) < 0) return
            val replaced = cur.toString().replace(oldPkg, newPkg)
            var k = 0
            while (k < len && k < replaced.length) {
                b.putChar(p + (k * 2), replaced[k])
                k++
            }
        }
    }

    /**
     * The clone is signed with APK Signature Scheme v2 only, which Android honours from API 24 on, so the
     * manifest's minSdkVersion is raised to 26 (the version this app itself runs on). Without this a
     * package that claims minSdk 21 would be rejected as unsigned on older devices.
     */
    private fun raiseMinSdk(b: ByteBuffer, out: ByteArray, chunkPos: Int, pool: List<String>) {
        try {
            val headerSize = b.getShort(chunkPos + 2).toInt() and 0xffff
            val ext = chunkPos + headerSize
            val nameIdx = b.getInt(ext + 4)
            if (nameIdx < 0 || nameIdx >= pool.size || "uses-sdk" != pool[nameIdx]) return
            val attrStart = b.getShort(ext + 8).toInt() and 0xffff
            val attrSize = b.getShort(ext + 10).toInt() and 0xffff
            val attrCount = b.getShort(ext + 12).toInt() and 0xffff
            for (i in 0 until attrCount) {
                val a = ext + attrStart + (i * attrSize)
                val attrName = b.getInt(a + 4)
                if (attrName >= 0 && attrName < pool.size && "minSdkVersion" == pool[attrName]) {
                    // typed value: size(2) res0(1) dataType(1) data(4); 0x10 = TYPE_INT_DEC
                    out[a + 15] = 0x10.toByte()
                    b.putInt(a + 16, 26)
                    return
                }
            }
        } catch (ignored: Throwable) {
        }
    }

    /** The resource table carries the package name in a fixed 128-character UTF-16 field. */
    fun patchArsc(table: ByteArray, oldPkg: String, newPkg: String): ByteArray {
        val out = table.clone()
        val b = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        if (out.size < 12 || b.getShort(0).toInt() != 0x0002) return out
        var pos = if (b.getInt(2) == 0) 12 else b.getShort(2).toInt()
        while (pos + 8 <= out.size) {
            val type = b.getShort(pos).toInt() and 0xffff
            val size = b.getInt(pos + 4)
            if (size <= 0 || pos + size > out.size) break
            if (type == 0x0200) { // RES_TABLE_PACKAGE_TYPE
                val nameAt = pos + 12
                val cur = StringBuilder()
                for (k in 0 until 128) {
                    val c = b.getChar(nameAt + (k * 2))
                    if (c == '\u0000') break
                    cur.append(c)
                }
                if (cur.toString() == oldPkg) {
                    for (k in 0 until 128) b.putChar(nameAt + (k * 2), '\u0000')
                    for (k in 0 until newPkg.length) b.putChar(nameAt + (k * 2), newPkg[k])
                }
            }
            pos += size
        }
        return out
    }

    // ---- zip -----------------------------------------------------------------------------------

    private fun rewriteZip(zf: ZipFile, outFile: File, patched: Map<String, ByteArray>) {
        RandomAccessFile(outFile, "rw").use { out ->
            out.setLength(0)
            val central = ArrayList<Array<Any>>()
            val en = zf.entries()
            while (en.hasMoreElements()) {
                val e = en.nextElement()
                val name = e.name
                val isDir = e.isDirectory
                // the old signature files would claim a scheme the new archive no longer has
                if (isSignatureFile(name)) continue
                val fixed = patched[name]
                val store = isDir || "resources.arsc" == name
                val localOffset = out.filePointer
                val nameBytes = name.toByteArray(Charsets.UTF_8)
                val method = if (store) 0 else 8
                var crc = 0L
                var csize = 0L
                var usize = 0L

                var extra: ByteArray? = null
                if ("resources.arsc" == name) {
                    // 4-byte alignment of the data, as Android 11+ wants for resources.arsc
                    val nameAndHeader = 30 + nameBytes.size
                    val pad = ((4 - ((localOffset + nameAndHeader + 4) % 4)) % 4).toInt()
                    val ex = ByteArray(4 + pad)
                    ex[0] = 0x35.toByte()   // 0xd935, the id zipalign uses
                    ex[1] = 0xd9.toByte()
                    ex[2] = pad.toByte()
                    ex[3] = 0
                    extra = ex
                }
                val exBytes = extra
                val extraLen = if (exBytes == null) 0 else exBytes.size
                writeLocalHeader(out, nameBytes, method, exBytes)
                val dataStart = out.filePointer
                if (isDir) {
                    crc = 0
                    csize = 0
                    usize = 0
                } else {
                    val crc32 = CRC32()
                    if (store) {
                        val data = if (fixed != null) fixed else readAll(zf.getInputStream(e))
                        crc32.update(data)
                        out.write(data)
                        usize = data.size.toLong()
                        csize = data.size.toLong()
                        crc = crc32.value
                    } else {
                        val def = Deflater(Deflater.DEFAULT_COMPRESSION, true)
                        val rafOut = object : OutputStream() {
                            override fun write(b: Int) {
                                out.write(b)
                            }

                            override fun write(b: ByteArray, off: Int, len: Int) {
                                out.write(b, off, len)
                            }
                        }
                        val dos = DeflaterOutputStream(rafOut, def, 65536)
                        val src: InputStream =
                            if (fixed != null) java.io.ByteArrayInputStream(fixed) else zf.getInputStream(e)
                        src.use { `in` ->
                            val buf = ByteArray(65536)
                            var r = `in`.read(buf)
                            while (r > 0) {
                                dos.write(buf, 0, r)
                                crc32.update(buf, 0, r)
                                usize += r
                                r = `in`.read(buf)
                            }
                        }
                        dos.finish()
                        def.end()
                        csize = out.filePointer - dataStart
                        crc = crc32.value
                    }
                }
                val afterData = out.filePointer
                // patch the local header with the real crc and sizes
                out.seek(localOffset + 14)
                writeIntLE(out, crc.toInt())
                writeIntLE(out, csize.toInt())
                writeIntLE(out, usize.toInt())
                out.seek(afterData)
                central.add(arrayOf<Any>(nameBytes, method, crc, csize, usize, localOffset, extraLen))
            }

            val cdStart = out.filePointer
            for (c in central) {
                val nameBytes = c[0] as ByteArray
                val method = c[1] as Int
                val crc = c[2] as Long
                val csize = c[3] as Long
                val usize = c[4] as Long
                val localOffset = c[5] as Long
                writeIntLE(out, 0x02014b50)         // central directory header
                writeShortLE(out, 0x0201)           // version made by
                writeShortLE(out, 20)               // version needed
                writeShortLE(out, 0)                // flags
                writeShortLE(out, method)
                writeShortLE(out, 0)                // time
                writeShortLE(out, 0)                // date
                writeIntLE(out, crc.toInt())
                writeIntLE(out, csize.toInt())
                writeIntLE(out, usize.toInt())
                writeShortLE(out, nameBytes.size)
                writeShortLE(out, 0)                // extra
                writeShortLE(out, 0)                // comment
                writeShortLE(out, 0)                // disk
                writeShortLE(out, 0)                // internal attrs
                writeIntLE(out, 0)                  // external attrs
                writeIntLE(out, localOffset.toInt())
                out.write(nameBytes)
            }
            val cdSize = out.filePointer - cdStart
            writeIntLE(out, 0x06054b50)
            writeShortLE(out, 0)
            writeShortLE(out, 0)
            writeShortLE(out, central.size)
            writeShortLE(out, central.size)
            writeIntLE(out, cdSize.toInt())
            writeIntLE(out, cdStart.toInt())
            writeShortLE(out, 0)
        }
    }

    private fun isSignatureFile(name: String): Boolean {
        val upper = name.uppercase(Locale.US)
        if (!upper.startsWith("META-INF/")) return false
        return upper.endsWith(".SF") || upper.endsWith(".RSA") || upper.endsWith(".DSA") ||
                upper.endsWith(".EC") || upper == "META-INF/MANIFEST.MF"
    }

    private fun writeLocalHeader(out: RandomAccessFile, name: ByteArray, method: Int, extra: ByteArray?) {
        val extraLen = if (extra == null) 0 else extra.size
        writeIntLE(out, 0x04034b50)
        writeShortLE(out, 20)
        writeShortLE(out, 0)
        writeShortLE(out, method)
        writeShortLE(out, 0)
        writeShortLE(out, 0)
        writeIntLE(out, 0)
        writeIntLE(out, 0)
        writeIntLE(out, 0)
        writeShortLE(out, name.size)
        writeShortLE(out, extraLen)
        out.write(name)
        if (extra != null && extraLen > 0) out.write(extra)
    }

    private fun writeIntLE(out: RandomAccessFile, v: Int) {
        out.write(v and 0xff)
        out.write((v ushr 8) and 0xff)
        out.write((v ushr 16) and 0xff)
        out.write((v ushr 24) and 0xff)
    }

    private fun writeShortLE(out: RandomAccessFile, v: Int) {
        out.write(v and 0xff)
        out.write((v ushr 8) and 0xff)
    }

    // ---- v2 signing ----------------------------------------------------------------------------

    /** Signs the archive with APK Signature Scheme v2, streaming so a big APK does not blow the heap. */
    fun sign(unsigned: File, signed: File, key: PrivateKey, cert: X509Certificate) {
        RandomAccessFile(unsigned, "r").use { `in` ->
            val length = `in`.length()
            if (length < 22) throw IOException("Not an APK")
            // find the end of central directory in the last 64 KB
            val tailLen = Math.min(65558L, length).toInt()
            val tail = ByteArray(tailLen)
            `in`.seek(length - tailLen)
            `in`.readFully(tail)
            var eocdInTail = -1
            var i = tailLen - 22
            while (i >= 0) {
                if (readInt(tail, i) == 0x06054b50) {
                    eocdInTail = i
                    break
                }
                i--
            }
            if (eocdInTail < 0) throw IOException("No end of central directory")
            val eocdOffset = length - tailLen + eocdInTail
            val cdSize = readInt(tail, eocdInTail + 12)
            val cdOffset = readInt(tail, eocdInTail + 16)
            val eocdLen = (length - eocdOffset).toInt()
            val eocdBytes = java.util.Arrays.copyOfRange(tail, eocdInTail, eocdInTail + eocdLen)
            val eocdPatched = eocdBytes.clone()
            putInt(eocdPatched, 16, cdOffset) // where the signing block will start

            val digest = streamingDigest(`in`, cdOffset.toLong(), cdSize, eocdPatched)

            val blockBytes = signingBlock(digest, key, cert)

            FileOutputStream(signed).use { out ->
                copy(`in`, out, 0L, cdOffset.toLong())
                out.write(blockBytes)
                copy(`in`, out, cdOffset.toLong(), length)
                // rewrite the EOCD that the copy above already wrote, with the moved CD offset
                val eocdAt = cdOffset.toLong() + blockBytes.size + (eocdOffset - cdOffset)
                val finalEocd = eocdBytes.clone()
                putInt(finalEocd, 16, cdOffset + blockBytes.size)
                out.flush()
                RandomAccessFile(signed, "rw").use { fix ->
                    fix.seek(eocdAt)
                    fix.write(finalEocd)
                }
            }
        }
    }

    private fun copy(`in`: RandomAccessFile, out: OutputStream, from: Long, to: Long) {
        `in`.seek(from)
        val buf = ByteArray(1024 * 256)
        var left = to - from
        while (left > 0) {
            val n = `in`.read(buf, 0, Math.min(buf.size.toLong(), left).toInt())
            if (n < 0) break
            out.write(buf, 0, n)
            left -= n
        }
    }

    /** The v2 digest, computed by reading the three sections in 1 MB chunks. */
    private fun streamingDigest(`in`: RandomAccessFile, cdOffset: Long, cdSize: Int, eocdPatched: ByteArray): ByteArray {
        val chunkDigests = java.util.ArrayList<ByteArray>()
        // 1. contents of the ZIP entries, 2. the central directory, 3. the EOCD
        digestRange(`in`, 0L, cdOffset, chunkDigests)
        digestRange(`in`, cdOffset, cdOffset + cdSize, chunkDigests)
        val s3Len = eocdPatched.size
        var off = 0
        while (off < s3Len) {
            val len = Math.min(1024 * 1024, s3Len - off)
            val md = MessageDigest.getInstance("SHA-256")
            md.update(0xa5.toByte())
            md.update(uint32(len))
            md.update(eocdPatched, off, len)
            chunkDigests.add(md.digest())
            off += 1024 * 1024
        }
        val md = MessageDigest.getInstance("SHA-256")
        md.update(0x5a.toByte())
        md.update(uint32(chunkDigests.size))
        for (d in chunkDigests) md.update(d)
        return md.digest()
    }

    private fun digestRange(`in`: RandomAccessFile, from: Long, to: Long, out: MutableList<ByteArray>) {
        `in`.seek(from)
        val buf = ByteArray(1024 * 1024)
        var left = to - from
        while (left > 0) {
            val len = Math.min(buf.size.toLong(), left).toInt()
            `in`.readFully(buf, 0, len)
            val md = MessageDigest.getInstance("SHA-256")
            md.update(0xa5.toByte())
            md.update(uint32(len))
            md.update(buf, 0, len)
            out.add(md.digest())
            left -= len
        }
    }

    /** The signed-data / signatures / public key structure wrapped in the APK Signing Block. */
    private fun signingBlock(digest: ByteArray, key: PrivateKey, cert: X509Certificate): ByteArray {
        val signedData = ByteArrayOutputStream()
        val digests = ByteArrayOutputStream()
        val one = ByteArrayOutputStream()
        writeIntLE(one, SIG_RSA_PKCS1_SHA256)
        writeLp(one, digest)
        writeLp(digests, one.toByteArray())
        writeLp(signedData, digests.toByteArray())

        val certs = ByteArrayOutputStream()
        writeLp(certs, cert.encoded)
        writeLp(signedData, certs.toByteArray())
        writeLp(signedData, ByteArray(0)) // additional attributes

        val signedDataBytes = signedData.toByteArray()
        val s = Signature.getInstance("SHA256withRSA")
        s.initSign(key)
        s.update(signedDataBytes)
        val sig = s.sign()

        val signatures = ByteArrayOutputStream()
        val sigOne = ByteArrayOutputStream()
        writeIntLE(sigOne, SIG_RSA_PKCS1_SHA256)
        writeLp(sigOne, sig)
        writeLp(signatures, sigOne.toByteArray())

        val signer = ByteArrayOutputStream()
        writeLp(signer, signedDataBytes)
        writeLp(signer, signatures.toByteArray())
        writeLp(signer, cert.publicKey.encoded)

        val signers = ByteArrayOutputStream()
        writeLp(signers, signer.toByteArray())
        val v2 = ByteArrayOutputStream()
        writeLp(v2, signers.toByteArray())

        val v2Bytes = v2.toByteArray()
        val pairSize = 8 + 4 + v2Bytes.size
        val block = ByteArrayOutputStream()
        writeLongLE(block, (pairSize + 8 + 16).toLong())
        writeLongLE(block, (4 + v2Bytes.size).toLong())
        writeIntLE(block, V2_BLOCK_ID)
        block.write(v2Bytes)
        writeLongLE(block, (pairSize + 8 + 16).toLong())
        block.write("APK Sig Block 42".toByteArray(Charsets.UTF_8))
        return block.toByteArray()
    }

    /**
     * The CHUNKED_SHA256 digest of APK Signature Scheme v2, exactly as apksig computes it:
     * every 1 MB chunk is hashed as 0xa5 + uint32 length + bytes, then the whole is hashed as
     * 0x5a + uint32 chunk count + the chunk digests.
     */
    private fun contentDigest(beforeCd: ByteArray, cd: ByteArray, eocd: ByteArray): ByteArray {
        val chunkDigests = java.util.ArrayList<ByteArray>()
        val sections = arrayOf(beforeCd, cd, eocd)
        for (section in sections) {
            var offset = 0
            while (offset < section.size) {
                val len = Math.min(1024 * 1024, section.size - offset)
                val md = MessageDigest.getInstance("SHA-256")
                md.update(0xa5.toByte())
                md.update(uint32(len))
                md.update(section, offset, len)
                chunkDigests.add(md.digest())
                offset += len
            }
        }
        val md = MessageDigest.getInstance("SHA-256")
        md.update(0x5a.toByte())
        md.update(uint32(chunkDigests.size))
        for (d in chunkDigests) md.update(d)
        return md.digest()
    }

    private fun uint32(v: Int): ByteArray {
        return byteArrayOf(v.toByte(), (v ushr 8).toByte(), (v ushr 16).toByte(), (v ushr 24).toByte())
    }

    private fun findEocd(apk: ByteArray): Int {
        var i = apk.size - 22
        while (i >= 0 && i > apk.size - 65558) {
            if (readInt(apk, i) == 0x06054b50) return i
            i--
        }
        throw IllegalStateException("No end of central directory")
    }

    private fun readInt(b: ByteArray, at: Int): Int {
        return (b[at].toInt() and 0xff) or ((b[at + 1].toInt() and 0xff) shl 8) or
                ((b[at + 2].toInt() and 0xff) shl 16) or ((b[at + 3].toInt() and 0xff) shl 24)
    }

    private fun putInt(b: ByteArray, at: Int, v: Int) {
        b[at] = v.toByte()
        b[at + 1] = (v ushr 8).toByte()
        b[at + 2] = (v ushr 16).toByte()
        b[at + 3] = (v ushr 24).toByte()
    }

    private fun writeIntLE(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xff)
        out.write((v ushr 8) and 0xff)
        out.write((v ushr 16) and 0xff)
        out.write((v ushr 24) and 0xff)
    }

    private fun writeLongLE(out: ByteArrayOutputStream, v: Long) {
        for (i in 0 until 8) out.write(((v ushr (8 * i)) and 0xff).toInt())
    }

    private fun writeLp(out: ByteArrayOutputStream, data: ByteArray) {
        writeIntLE(out, data.size)
        out.write(data, 0, data.size)
    }

    fun readAll(`in`: InputStream): ByteArray {
        val bos = ByteArrayOutputStream()
        val buf = ByteArray(65536)
        var r = `in`.read(buf)
        while (r > 0) {
            bos.write(buf, 0, r)
            r = `in`.read(buf)
        }
        return bos.toByteArray()
    }
}
