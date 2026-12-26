package com.packageme.installer

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build

import org.json.JSONArray
import org.json.JSONObject

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream

/**
 * The debloater data: the Universal Android Debloater list joined with
 * what is actually on this device. Entries carry the removal category, the source list, the
 * description and the dependency notes, so the UI can warn properly before anything is removed.
 */
object Debloat {

    /** MATCH_UNINSTALLED_PACKAGES: apps uninstalled for this user are still listed. */
    private const val FLAGS = PackageManager.GET_UNINSTALLED_PACKAGES

    private var LIST: JSONObject? = null

    private const val UAD_URL =
            "https://raw.githubusercontent.com/Universal-Debloater-Alliance/universal-android-debloater-next-generation/main/resources/assets/uad_lists.json"

    private fun cacheFile(c: Context): File = File(c.getFilesDir(), "uad.json")

    @JvmStatic
    @Synchronized
    fun forget() { LIST = null }

    @JvmStatic
    @Synchronized
    fun table(c: Context): JSONObject {
        if (LIST != null) return LIST!!
        var inp: InputStream? = null
        try {
            /* a list refreshed from GitHub wins over the one shipped in the APK */
            val cached = cacheFile(c)
            val stream: InputStream = if (cached.exists() && cached.length() > 1024) FileInputStream(cached) else c.getAssets().open("uad.json")
            inp = stream
            val bo = ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            var r = stream.read(buf)
            while (r > 0) { bo.write(buf, 0, r); r = stream.read(buf) }
            LIST = JSONObject(String(bo.toByteArray(), Charsets.UTF_8))
        } catch (t: Throwable) {
            Journal.add("debloat list failed: " + t)
            LIST = JSONObject()
        } finally {
            val i = inp
            if (i != null) try { i.close() } catch (ignored: Throwable) { }
        }
        return LIST!!
    }

    /** Downloads the current UAD list and stores it compactly; returns the number of entries. */
    @JvmStatic
    fun refresh(c: Context): Int {
        val raw = Net.getText(UAD_URL, 24 * 1024 * 1024)   // the list is ~1.6 MB of JSON
        val src = JSONObject(raw)
        val out = JSONObject()
        val it = src.keys()
        while (it.hasNext()) {
            val pkg = it.next()
            val v = src.optJSONObject(pkg)
            if (v == null) continue
            val r = v.optString("removal", "").trim()
            if (r.isEmpty()) continue
            var d = v.optString("description", "").trim()
            if (d.length > 700) d = d.substring(0, 697).trim() + "…"
            val e = JSONObject()
            e.put("r", r.substring(0, 1))
            e.put("l", v.optString("list", "Misc"))
            e.put("d", d)
            val dep = v.optJSONArray("dependencies")
            val need = v.optJSONArray("neededBy")
            if (dep != null && dep.length() > 0) e.put("dep", dep)
            if (need != null && need.length() > 0) e.put("need", need)
            out.put(pkg, e)
        }
        if (out.length() < 100) throw Exception("The downloaded list looks incomplete")
        val f = cacheFile(c)
        val os = FileOutputStream(f)
        try { os.write(out.toString().toByteArray(Charsets.UTF_8)) } finally { os.close() }
        forget()
        Journal.add("debloat list refreshed: " + out.length() + " entries")
        return out.length()
    }

    /** Everything on this device that the debloat list knows about, installed or removed for the user. */
    @JvmStatic
    fun json(c: Context): String {
        val table = table(c)
        val pm = c.getPackageManager()
        val all: List<PackageInfo> = pm.getInstalledPackages(FLAGS)
        val arr = JSONArray()
        for (pi in all) {
            val ai = pi.applicationInfo ?: continue
            /* Every package on the device is listed, exactly like the Apps tab. Packages the debloat
               list has never heard of come through with empty r/l/d and are shown as "No data". */
            val e = table.optJSONObject(pi.packageName)
            val o = JSONObject()
            o.put("pkg", pi.packageName)
            o.put("label", ai.loadLabel(pm)?.toString() ?: "null")
            o.put("sys", (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0)
            val installed = if (Build.VERSION.SDK_INT >= 29)
                (ai.flags and ApplicationInfo.FLAG_INSTALLED) != 0
            else ai.enabled
            o.put("on", installed)
            o.put("r", if (e == null) "" else e.optString("r"))
            o.put("l", if (e == null) "" else e.optString("l"))
            o.put("d", if (e == null) "" else e.optString("d"))
            if (e != null && e.has("dep")) o.put("dep", e.optJSONArray("dep"))
            if (e != null && e.has("need")) o.put("need", e.optJSONArray("need"))
            arr.put(o)
        }
        val ev = JSONObject()
        ev.put("t", "debloat")
        ev.put("list", arr)
        return ev.toString()
    }
}
