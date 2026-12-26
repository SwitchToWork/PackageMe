package com.packageme.installer

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.Base64

import org.json.JSONArray
import org.json.JSONObject

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.ArrayList
import java.util.Collections
import java.util.Comparator
import java.util.LinkedHashMap
import java.util.Locale
import java.util.TreeSet
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Reads what the user handed us: .apk, .apks, .apkm, .xapk, or a .zip holding any of those.
 * Everything is unpacked into the app cache and grouped by package name, so one archive can
 * hold several apps (batch install) and one app can hold many split APKs.
 */
object Pkg {

    class Apk {
        @JvmField
        var name: String = ""

        @JvmField
        var file: File? = null

        @JvmField
        var size: Long = 0

        @JvmField
        var selected: Boolean = true

        @JvmField
        var reason: String = ""
    }

    class Obb {
        @JvmField
        var file: File? = null

        @JvmField
        var rel: String? = null
    }

    class Group {
        @JvmField
        var pkg: String? = null

        @JvmField
        var label: String = ""

        @JvmField
        var versionName: String = ""

        @JvmField
        var icon: String = ""

        @JvmField
        var sharedUid: String = ""

        @JvmField
        var source: String = ""

        @JvmField
        var versionCode: Long = 0

        @JvmField
        var minSdk: Int = 0

        @JvmField
        var targetSdk: Int = 0

        @JvmField
        var debuggable: Boolean = false

        @JvmField
        var perms: MutableList<String> = ArrayList()

        @JvmField
        var sigs: MutableList<String> = ArrayList()

        @JvmField
        val apks: MutableList<Apk> = ArrayList()

        @JvmField
        val obbs: MutableList<Obb> = ArrayList()

        @JvmField
        var dir: File? = null

        @JvmField
        var module: Boolean = false

        @JvmField
        var moduleId: String = ""

        @JvmField
        var moduleAuthor: String = ""

        @JvmField
        var moduleDesc: String = ""

        @JvmField
        var moduleZip: File? = null

        @JvmField
        var xposed: Boolean = false

        @JvmField
        var xposedDesc: String = ""

        @JvmField
        var xposedMin: String = ""   // an LSPosed / Xposed module
    }

    private var counter = 0

    // ------------------------------------------------------------------ workspace
    fun workDir(c: Context): File {
        val d = File(c.cacheDir, "in")
        d.mkdirs()
        return d
    }

    @Synchronized
    fun newSlot(c: Context): File {
        val d = File(workDir(c), "${System.currentTimeMillis()}_${counter++}")
        d.mkdirs()
        return d
    }

    /** Remove stale slots (older than a day). */
    fun sweep(c: Context) {
        try {
            val fs = workDir(c).listFiles() ?: return
            val limit = System.currentTimeMillis() - 24L * 3600 * 1000
            for (f in fs) if (f.lastModified() < limit) deleteTree(f)
        } catch (ignored: Throwable) {
        }
    }

    fun deleteTree(f: File) {
        try {
            val k = f.listFiles()
            if (k != null) for (x in k) deleteTree(x)
            f.delete()
        } catch (ignored: Throwable) {
        }
    }

    /** The slot directory (direct child of the work dir) a cached file belongs to. */
    fun slotOf(c: Context, f: File): File? {
        try {
            val root = workDir(c).canonicalFile
            var cur = f.canonicalFile
            while (root != cur.parentFile) {
                cur = cur.parentFile ?: return null
            }
            return cur
        } catch (t: Throwable) {
            return null
        }
    }

    fun insideCache(c: Context, f: File): Boolean {
        try {
            val root = workDir(c).canonicalPath + File.separator
            return f.canonicalPath.startsWith(root)
        } catch (t: Throwable) {
            return false
        }
    }

    // ------------------------------------------------------------------ analysis
    /** inputs: files already copied into one slot directory. */
    /** True when the file is a zip that carries an AndroidManifest.xml, i.e. an APK whatever it is called. */
    private fun hasManifest(f: File): Boolean {
        try {
            ZipFile(f).use { z -> return z.getEntry("AndroidManifest.xml") != null }
        } catch (t: Throwable) {
            return false
        }
    }

    fun analyze(c: Context, inputs: List<File>, slot: File): List<Group> {
        val pm = c.packageManager
        val groups = LinkedHashMap<String, Group>()
        val looseObbs = ArrayList<Obb>()
        var xapkPkg: String? = null

        for (`in` in inputs) {
            val n = `in`.name.lowercase(Locale.ROOT)
            val mod = readModule(`in`, slot)
            if (mod != null) {
                groups["module:" + mod.moduleId] = mod
                continue
            }
            val apks = ArrayList<File>()
            if ((n.endsWith(".apk") || hasManifest(`in`)) && !looksLikeBundle(`in`)) {
                apks.add(`in`)
            } else {
                val out = File(slot, "x" + (counter++))
                out.mkdirs()
                try {
                    xapkPkg = extract(`in`, out, apks, looseObbs, xapkPkg)
                } catch (t: Throwable) {
                    /* zstd or another packing the platform cannot unzip: say so instead of failing the lot */
                    Journal.add("extract failed for " + `in`.name + ": " + t)
                    throw Exception(
                        "This archive is packed with a compression Android cannot unpack ("
                                + t.message + "). If it is a root module, flash it through your root manager."
                    )
                }
                if (apks.isEmpty() && n.endsWith(".apk")) apks.add(`in`)
            }
            val orphans = ArrayList<File>()
            var last: Group? = null
            for (a in apks) {
                val pi = archiveInfo(pm, a.absolutePath)
                if (pi == null || pi.packageName == null) {
                    orphans.add(a)
                    continue
                }
                val existing = groups[pi.packageName]
                val g: Group
                if (existing == null) {
                    val ng = Group()
                    ng.pkg = pi.packageName
                    ng.dir = slot
                    ng.source = `in`.name
                    groups[pi.packageName] = ng
                    g = ng
                } else {
                    g = existing
                }
                val isSplit = isSplitName(a.name)
                last = g
                val k = Apk()
                k.name = a.name
                k.file = a
                k.size = a.length()
                g.apks.add(k)
                // Metadata comes from the base APK (not a config split).
                if (!isSplit || g.label.length == 0) {
                    fill(pm, g, pi, a)
                    try {
                        if (isXposedModule(a, pi)) {
                            g.xposed = true
                            val xi = xposedInfo(a, pi)
                            g.xposedDesc = xi[0]
                            g.xposedMin = xi[1]
                        }
                    } catch (ignored: Throwable) {
                    }
                }
            }
            if (orphans.isNotEmpty()) {
                var target: Group? = last
                if (target == null && groups.size == 1) target = groups.values.iterator().next()
                if (target != null) {
                    for (a in orphans) {
                        val k = Apk()
                        k.name = a.name
                        k.file = a
                        k.size = a.length()
                        target.apks.add(k)
                    }
                }
            }
        }

        // OBB files from XAPK archives belong to the app that ships them.
        if (looseObbs.isNotEmpty() && groups.isNotEmpty()) {
            val hint = xapkPkg
            val g: Group =
                if (hint != null && groups.containsKey(hint)) groups[hint]!! else groups.values.iterator().next()
            for (o in looseObbs) {
                if (o.rel == null) o.rel = "Android/obb/" + g.pkg + "/" + o.file!!.name
                g.obbs.add(o)
            }
        }

        val res = ArrayList<Group>(groups.values)
        for (g in res) autoSelect(g)
        return res
    }

    /** A Magisk / KernelSU / APatch module is a zip with module.prop at its root. */
    /**
     * Reads module.prop without java.util.zip when it can, because modern zips are often compressed with
     * zstd (method 95) and the platform's ZipFile refuses to open those at all. The root manager can flash
     * such a zip perfectly well, so the file must still be recognised as a module.
     */
    private fun readModule(f: File, slot: File): Group? {
        var txt: String? = null
        try {
            ZipFile(f).use { z ->
                val e = z.getEntry("module.prop")
                if (e != null) txt = readAll(z.getInputStream(e))
            }
        } catch (ignored: Throwable) {
            /* zstd or otherwise unreadable to the platform: fall back to scanning the bytes */
        }
        if (txt == null) txt = findEntry(f, "module.prop")
        if (txt == null && !looksLikeModuleZip(f)) return null
        val g = Group()
        g.module = true
        g.moduleZip = f
        g.dir = slot
        g.source = f.name
        val text = txt
        if (text != null) {
            for (line in text.split("\n")) {
                val i = line.indexOf('=')
                if (i < 1) continue
                val k = line.substring(0, i).trim()
                val v = line.substring(i + 1).trim()
                if ("id" == k) g.moduleId = v
                else if ("name" == k) g.label = v
                else if ("version" == k) g.versionName = v
                else if ("versionCode" == k) {
                    try {
                        g.versionCode = v.toLong()
                    } catch (ignored: Throwable) {
                    }
                }
                else if ("author" == k) g.moduleAuthor = v
                else if ("description" == k) g.moduleDesc = v
            }
        }
        if (g.moduleId.length == 0) {
            val n = f.name
            val dot = n.lastIndexOf('.')
            g.moduleId = if (dot > 0) n.substring(0, dot) else n
        }
        g.pkg = g.moduleId
        if (g.label.length == 0) g.label = g.moduleId
        if (g.moduleDesc.length == 0) g.moduleDesc = "Read by the root manager"
        val a = Apk()
        a.name = f.name
        a.file = f
        a.size = f.length()
        g.apks.add(a)
        return g
    }

    /** True when the file carries the bytes "module.prop", i.e. it is a module zip whatever its packing. */
    private fun looksLikeModuleZip(f: File): Boolean {
        try {
            if (!f.name.lowercase(Locale.ROOT).endsWith(".zip")) return false
            val needle = "module.prop".toByteArray(Charsets.UTF_8)
            val r = java.io.RandomAccessFile(f, "r")
            try {
                val buf = ByteArray(256 * 1024)
                var pos = 0L
                val keep = needle.size - 1
                while (pos < r.length()) {
                    val n = r.read(buf, keep, buf.size - keep)
                    if (n <= 0) break
                    for (i in keep until keep + n) {
                        var hit = true
                        for (k in 0 until needle.size) {
                            if (buf[i - keep + k] != needle[k]) {
                                hit = false
                                break
                            }
                        }
                        if (hit) return true
                    }
                    val tail = ByteArray(keep)
                    System.arraycopy(buf, buf.size - keep, tail, 0, keep)
                    System.arraycopy(tail, 0, buf, 0, keep)
                    pos += n
                }
            } finally {
                r.close()
            }
        } catch (ignored: Throwable) {
        }
        return false
    }

    /** Pulls one entry out of a zip by walking the local headers — works with zstd-packed archives. */
    private fun findEntry(f: File, name: String): String? {
        val needle: ByteArray
        try {
            needle = name.toByteArray(Charsets.UTF_8)
        } catch (e: Exception) {
            return null
        }
        try {
            var all = ByteArray(Math.min(f.length(), 96L * 1024 * 1024).toInt())
            val `in` = FileInputStream(f)
            try {
                var got = 0
                while (got < all.size) {
                    val n = `in`.read(all, got, all.size - got)
                    if (n <= 0) break
                    got += n
                }
                if (got < all.size) {
                    val cut = ByteArray(got)
                    System.arraycopy(all, 0, cut, 0, got)
                    all = cut
                }
            } finally {
                `in`.close()
            }

            for (i in 0..(all.size - 30 - needle.size)) {
                if (all[i].toInt() != 0x50 || all[i + 1].toInt() != 0x4b ||
                    all[i + 2].toInt() != 0x03 || all[i + 3].toInt() != 0x04
                ) continue
                val method = (all[i + 8].toInt() and 0xFF) or ((all[i + 9].toInt() and 0xFF) shl 8)
                val csize: Long = (all[i + 18].toInt() and 0xFF).toLong() or
                        ((all[i + 19].toInt() and 0xFF).toLong() shl 8) or
                        ((all[i + 20].toInt() and 0xFF).toLong() shl 16) or
                        ((all[i + 21].toInt() and 0xFF).toLong() shl 24)
                val nlen = (all[i + 26].toInt() and 0xFF) or ((all[i + 27].toInt() and 0xFF) shl 8)
                val xlen = (all[i + 28].toInt() and 0xFF) or ((all[i + 29].toInt() and 0xFF) shl 8)
                if (nlen != needle.size) continue
                var same = true
                for (k in 0 until nlen) {
                    if (all[i + 30 + k] != needle[k]) {
                        same = false
                        break
                    }
                }
                if (!same) continue
                val data = i + 30 + nlen + xlen
                if (csize <= 0L || data.toLong() + csize > all.size.toLong()) return null
                if (method == 0) return String(all, data, csize.toInt(), Charsets.UTF_8)
                if (method == 8) {
                    val inf = java.util.zip.Inflater()
                    try {
                        inf.setInput(all, data, csize.toInt())
                        val out = ByteArray(64 * 1024)
                        val n = inf.inflate(out)
                        return if (n <= 0) null else String(out, 0, n, Charsets.UTF_8)
                    } finally {
                        inf.end()
                    }
                }
                return null
            }
        } catch (ignored: Throwable) {
        }
        return null
    }

    private fun looksLikeBundle(f: File): Boolean {
        try {
            ZipFile(f).use { z ->
                if (z.getEntry("AndroidManifest.xml") != null) return false
                val e = z.entries()
                while (e.hasMoreElements()) {
                    val nm = e.nextElement().name.lowercase(Locale.ROOT)
                    if (nm.endsWith(".apk")) return true
                }
            }
        } catch (ignored: Throwable) {
        }
        return false
    }

    /** Unpacks every .apk (and any .obb) in an archive. Returns the package name from manifest.json, if any. */
    private fun extract(
        archive: File,
        outDir: File,
        apks: MutableList<File>,
        obbs: MutableList<Obb>,
        pkgHint: String?
    ): String? {
        var pkg = pkgHint
        val z = ZipFile(archive)
        try {
            val mf = z.getEntry("manifest.json")
            if (mf != null) {
                try {
                    val m = JSONObject(readAll(z.getInputStream(mf)))
                    val p = m.optString("package_name", "")
                    if (p.length > 0) pkg = p
                } catch (ignored: Throwable) {
                }
            }
            val en = z.entries()
            var idx = 0
            while (en.hasMoreElements()) {
                val e = en.nextElement()
                if (e.isDirectory) continue
                val full = e.name
                if (full.startsWith("__MACOSX") || full.contains("..")) continue
                val lower = full.lowercase(Locale.ROOT)
                val base = full.substring(full.lastIndexOf('/') + 1)
                if (base.isEmpty()) continue
                if (lower.endsWith(".apk")) {
                    val f = uniqueFile(outDir, base, idx++)
                    copyEntry(z, e, f)
                    apks.add(f)
                } else if (lower.endsWith(".obb")) {
                    val f = uniqueFile(outDir, base, idx++)
                    copyEntry(z, e, f)
                    val o = Obb()
                    o.file = f
                    val a = full.indexOf("Android/obb/")
                    o.rel = if (a >= 0) full.substring(a) else null
                    obbs.add(o)
                }
            }
        } finally {
            z.close()
        }
        Collections.sort(apks, Comparator<File> { a, b ->
            val sa = isSplitName(a.name)
            val sb = isSplitName(b.name)
            if (sa != sb) {
                if (sa) 1 else -1
            } else {
                a.name.compareTo(b.name)
            }
        })
        return pkg
    }

    private fun uniqueFile(dir: File, base: String, idx: Int): File {
        val safe = base.replace(Regex("[^A-Za-z0-9._-]"), "_")
        var f = File(dir, safe)
        if (f.exists()) f = File(dir, "${idx}_$safe")
        return f
    }

    private fun copyEntry(z: ZipFile, e: ZipEntry, to: File) {
        val `in` = z.getInputStream(e)
        val out: OutputStream = FileOutputStream(to)
        try {
            val b = ByteArray(64 * 1024)
            var n = `in`.read(b)
            while (n > 0) {
                out.write(b, 0, n)
                n = `in`.read(b)
            }
        } finally {
            try {
                `in`.close()
            } catch (ignored: Throwable) {
            }
            out.close()
        }
    }

    private fun readAll(`in`: InputStream): String {
        val b = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var n = `in`.read(buf)
        while (n > 0) {
            b.write(buf, 0, n)
            n = `in`.read(buf)
        }
        `in`.close()
        return b.toString("UTF-8")
    }

    fun isSplitName(name: String): Boolean {
        val n = name.lowercase(Locale.ROOT)
        return n.startsWith("split_") || n.startsWith("config.") || n.contains(".config.") || n.startsWith("split-")
    }

    // ------------------------------------------------------------------ package info
    /** True when the APK carries the markers of an Xposed / LSPosed module. */
    fun isXposedModule(apk: File, pi: PackageInfo?): Boolean {
        try {
            ZipFile(apk).use { z ->
                if (z.getEntry("META-INF/xposed/module.prop") != null) return true
                if (z.getEntry("assets/xposed_init") != null) return true
            }
        } catch (ignored: Throwable) {
        }
        try {
            val m = pi?.applicationInfo?.metaData
            if (m != null) {
                if (m.containsKey("xposedmodule")) return true
                if (m.containsKey("xposedminversion")) return true
                if (m.containsKey("xposeddescription")) return true
            }
        } catch (ignored: Throwable) {
        }
        return false
    }

    /** The description / minimum API an Xposed module declares, when it declares any. */
    fun xposedInfo(apk: File, pi: PackageInfo?): Array<String> {
        var desc = ""
        var min = ""
        try {
            val m = pi?.applicationInfo?.metaData
            if (m != null) {
                val d = m.get("xposeddescription")
                val v = m.get("xposedminversion")
                if (d != null) desc = d.toString()
                if (v != null) min = v.toString()
            }
        } catch (ignored: Throwable) {
        }
        try {
            ZipFile(apk).use { z ->
                val e = z.getEntry("META-INF/xposed/module.prop")
                if (e != null) {
                    val pr = java.util.Properties()
                    val `in` = z.getInputStream(e)
                    try {
                        pr.load(`in`)
                    } finally {
                        `in`.close()
                    }
                    if (desc.isEmpty()) desc = pr.getProperty("description", "")
                    if (min.isEmpty()) min = pr.getProperty("minApiVersion", pr.getProperty("minApi", ""))
                }
            }
        } catch (ignored: Throwable) {
        }
        return arrayOf(desc, min)
    }

    fun archiveInfo(pm: PackageManager, path: String): PackageInfo? {
        var flags = PackageManager.GET_PERMISSIONS or PackageManager.GET_META_DATA
        flags = flags or (if (Build.VERSION.SDK_INT >= 28)
            PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)
        try {
            var pi = pm.getPackageArchiveInfo(path, flags)
            if (pi == null) pi = pm.getPackageArchiveInfo(path, 0)
            return pi
        } catch (t: Throwable) {
            return null
        }
    }

    fun sigs(pi: PackageInfo): MutableList<String> {
        val out = TreeSet<String>()
        try {
            var ss: Array<Signature>? = null
            if (Build.VERSION.SDK_INT >= 28) {
                val si = pi.signingInfo
                if (si != null) ss = if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
            }
            if (ss == null && pi.signatures != null) {
                ss = pi.signatures
            }
            val arr = ss
            if (arr != null) {
                for (s in arr) {
                    val md = MessageDigest.getInstance("SHA-256")
                    val d = md.digest(s.toByteArray())
                    val sb = StringBuilder()
                    for (b in d) sb.append(String.format("%02x", b))
                    out.add(sb.toString())
                }
            }
        } catch (ignored: Throwable) {
        }
        return ArrayList(out)
    }

    private fun fill(pm: PackageManager, g: Group, pi: PackageInfo, apk: File) {
        try {
            val ai = pi.applicationInfo
            if (ai != null) {
                ai.sourceDir = apk.absolutePath
                ai.publicSourceDir = apk.absolutePath
                g.label = ai.loadLabel(pm).toString()
                g.icon = iconData(ai.loadIcon(pm), 96)
                g.minSdk = if (Build.VERSION.SDK_INT >= 24) ai.minSdkVersion else 0
                g.targetSdk = ai.targetSdkVersion
                g.debuggable = (ai.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            }
            g.versionName = pi.versionName ?: ""
            g.versionCode = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()
            g.sharedUid = pi.sharedUserId ?: ""
            g.perms.clear()
            val rp = pi.requestedPermissions
            if (rp != null) g.perms.addAll(rp.toList())
            g.sigs = sigs(pi)
            if (g.label.length == 0) g.label = g.pkg ?: ""
        } catch (ignored: Throwable) {
        }
    }

    fun iconData(d: Drawable?, px: Int): String {
        try {
            if (d == null) return ""
            val bm: Bitmap
            if (d is BitmapDrawable && d.bitmap != null) {
                bm = Bitmap.createScaledBitmap(d.bitmap, px, px, true)
            } else {
                bm = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
                val cv = Canvas(bm)
                d.setBounds(0, 0, px, px)
                d.draw(cv)
            }
            val o = ByteArrayOutputStream()
            bm.compress(Bitmap.CompressFormat.PNG, 90, o)
            return "data:image/png;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP)
        } catch (t: Throwable) {
            return ""
        }
    }

    // ------------------------------------------------------------------ split selection
    /** Keep only the splits this device can use: its ABI, nearest screen density and its languages. */
    fun autoSelect(g: Group) {
        val abis = ArrayList<String>()
        for (a in Build.SUPPORTED_ABIS) abis.add(a.lowercase(Locale.ROOT).replace('-', '_'))
        var abiSplitFound = false
        var matchedAbi = false
        for (a in g.apks) {
            val ab = abiOf(a.name)
            if (ab != null) {
                abiSplitFound = true
                if (abis.contains(ab)) matchedAbi = true
            }
        }
        val dens = arrayOf("ldpi", "mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")
        val dv = intArrayOf(120, 160, 240, 320, 480, 640)
        val dpi = android.content.res.Resources.getSystem().displayMetrics.densityDpi
        var best = 0
        var bd = Int.MAX_VALUE
        for (i in dv.indices) {
            val d = Math.abs(dv[i] - dpi)
            if (d < bd) {
                bd = d
                best = i
            }
        }
        val wantDen = dens[best]
        var anyDen = false
        var denMatch = false
        for (a in g.apks) {
            val d = denOf(a.name, dens)
            if (d != null) {
                anyDen = true
                if (d == wantDen) denMatch = true
            }
        }
        val lang = Locale.getDefault().language.lowercase(Locale.ROOT)
        for (a in g.apks) {
            a.selected = true
            a.reason = ""
            if (!isSplitName(a.name)) continue
            val ab = abiOf(a.name)
            if (ab != null && abiSplitFound && matchedAbi) {
                // Only the best ABI is needed: the first of the device's preference list that exists.
                var pick: String? = null
                for (x in abis) {
                    for (b in g.apks) if (x == abiOf(b.name)) {
                        pick = x
                        break
                    }
                    if (pick != null) break
                }
                if (pick != null && pick != ab) {
                    a.selected = false
                    a.reason = "other CPU"
                }
                continue
            }
            val d = denOf(a.name, dens)
            if (d != null && anyDen && denMatch && d != wantDen) {
                a.selected = false
                a.reason = "other screen density"
                continue
            }
            val lg = langOf(a.name)
            if (lg != null && lg != lang && lg != "en") {
                a.selected = false
                a.reason = "other language"
            }
        }
    }

    private fun abiOf(name: String): String? {
        val n = name.lowercase(Locale.ROOT).replace('-', '_')
        val k = arrayOf("arm64_v8a", "armeabi_v7a", "armeabi", "x86_64", "x86", "mips64", "mips")
        for (s in k) if (n.endsWith(".$s.apk") || n.endsWith("_$s.apk")) return s
        return null
    }

    private fun denOf(name: String, dens: Array<String>): String? {
        val n = name.lowercase(Locale.ROOT)
        for (d in dens) if (n.endsWith(".$d.apk") || n.endsWith("_$d.apk")) return d
        return null
    }

    private fun langOf(name: String): String? {
        val n = name.lowercase(Locale.ROOT).replace(".apk", "")
        val i = Math.max(n.lastIndexOf('.'), n.lastIndexOf('_'))
        if (i < 0) return null
        val t = n.substring(i + 1)
        if (t.length == 2 && t.matches(Regex("[a-z]{2}")) &&
            (n.startsWith("config.") || n.startsWith("split_config.") || n.contains("config.$t"))
        ) return t
        return null
    }

    // ------------------------------------------------------------------ JSON for the UI
    fun toJson(c: Context, g: Group): JSONObject {
        val pm = c.packageManager
        val o = JSONObject()
        o.put("pkg", g.pkg)
        o.put("label", g.label)
        o.put("versionName", g.versionName)
        o.put("versionCode", g.versionCode)
        o.put("minSdk", g.minSdk)
        o.put("targetSdk", g.targetSdk)
        o.put("icon", g.icon)
        o.put("sharedUid", g.sharedUid)
        o.put("debuggable", g.debuggable)
        o.put("source", g.source)
        if (g.xposed) {
            val x = JSONObject()
            x.put("desc", g.xposedDesc)
            x.put("min", g.xposedMin)
            o.put("xposed", x)
        }
        if (g.module) {
            val m = JSONObject()
            m.put("id", g.moduleId)
            m.put("author", g.moduleAuthor)
            m.put("desc", g.moduleDesc)
            o.put("module", m)
        }
        val perms = JSONArray()
        for (p in g.perms) perms.put(p)
        o.put("perms", perms)
        val sg = JSONArray()
        for (s in g.sigs) sg.put(s)
        o.put("sigs", sg)

        var total = 0L
        val apks = JSONArray()
        for (a in g.apks) {
            val j = JSONObject()
            j.put("name", a.name)
            j.put("size", a.size)
            j.put("sel", a.selected)
            j.put("path", a.file!!.absolutePath)
            j.put("reason", a.reason)
            j.put("split", isSplitName(a.name))
            apks.put(j)
            if (a.selected) total += a.size
        }
        o.put("apks", apks)
        o.put("size", total)
        val obbs = JSONArray()
        for (b in g.obbs) {
            val j = JSONObject()
            j.put("path", b.file!!.absolutePath)
            j.put("rel", b.rel)
            j.put("size", b.file!!.length())
            obbs.put(j)
        }
        o.put("obbs", obbs)

        // What is already installed?
        var inst: JSONObject? = null
        var kind = "install"
        if (!g.module) {
            try {
                val fl = if (Build.VERSION.SDK_INT >= 28)
                    PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
                val cur = pm.getPackageInfo(g.pkg!!, fl)
                val ins = JSONObject()
                inst = ins
                val cv = if (Build.VERSION.SDK_INT >= 28) cur.longVersionCode else cur.versionCode.toLong()
                ins.put("versionName", if (cur.versionName == null) "" else cur.versionName)
                ins.put("versionCode", cv)
                val cs = sigs(cur)
                var m = "unknown"
                if (cs.isNotEmpty() && g.sigs.isNotEmpty()) {
                    m = "mismatch"
                    for (s in g.sigs) if (cs.contains(s)) {
                        m = "match"
                        break
                    }
                }
                ins.put("sig", m)
                ins.put("system", ((cur.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0)
                kind = if (g.versionCode > cv) "update" else (if (g.versionCode < cv) "downgrade" else "reinstall")
            } catch (ignored: PackageManager.NameNotFoundException) {
            }
        }
        o.put("installed", if (inst == null) JSONObject.NULL else inst)
        o.put("kind", kind)
        return o
    }
}
