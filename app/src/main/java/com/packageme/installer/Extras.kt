package com.packageme.installer

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build

import org.json.JSONArray
import org.json.JSONObject

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.ArrayList

/** Sharing an installed app's APKs, backing them up, reading its permissions and the module state. */
object Extras {

    /** Every APK that makes up an installed package (base plus splits). */
    fun apkFiles(c: Context, pkg: String): List<File> {
        val pm = c.packageManager
        val pi = pm.getPackageInfo(pkg, 0)
        val out = ArrayList<File>()
        val ai = pi.applicationInfo
        if (ai == null) return out
        if (ai.sourceDir != null) out.add(File(ai.sourceDir))
        if (ai.splitSourceDirs != null) for (s in ai.splitSourceDirs) if (s != null) out.add(File(s))
        return out
    }

    private fun copy(from: File, to: File) {
        val `in`: InputStream = FileInputStream(from)
        try {
            val os: OutputStream = FileOutputStream(to)
            try {
                val buf = ByteArray(64 * 1024)
                var n = `in`.read(buf)
                while (n > 0) {
                    os.write(buf, 0, n)
                    n = `in`.read(buf)
                }
            } finally {
                os.close()
            }
        } finally {
            `in`.close()
        }
    }

    /** Copies the APKs to the cache and returns an intent that shares them. */
    fun shareIntent(c: Context, pkg: String, label: String?): Intent {
        val files = apkFiles(c, pkg)
        if (files.isEmpty()) throw Exception("No APK found for this app")
        val dir = File(c.cacheDir, "apks")
        if (!dir.exists() && !dir.mkdirs()) throw Exception("Cannot create the share folder")
        val uris = ArrayList<Uri>()
        for (f in files) {
            val dst = File(dir, pkg + (if (f.name == "base.apk") ".apk" else "-" + f.name))
            copy(f, dst)
            uris.add(ApkProvider.uriFor(dst.name))
        }
        val i: Intent
        if (uris.size == 1) {
            i = Intent(Intent.ACTION_SEND)
            i.putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            i = Intent(Intent.ACTION_SEND_MULTIPLE)
            i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        i.type = "application/vnd.android.package-archive"
        i.putExtra(Intent.EXTRA_SUBJECT, (if (label == null || label.isEmpty()) pkg else label) + ".apk")
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return i
    }

    /** Writes the APKs into the app's external files folder and returns the folder path. */
    fun backup(c: Context, pkg: String): String {
        val files = apkFiles(c, pkg)
        if (files.isEmpty()) throw Exception("No APK found for this app")
        var base = c.getExternalFilesDir(null)
        if (base == null) base = File(c.filesDir, "backups")
        val dir = File(base, "backups/$pkg")
        if (!dir.exists() && !dir.mkdirs()) throw Exception("Cannot create the backup folder")
        for (f in files) {
            val dst = File(dir, f.name)
            if (dst.exists()) dst.delete()
            copy(f, dst)
        }
        return dir.absolutePath
    }

    /** Requested and granted permissions of a package. */
    fun permissions(c: Context, pkg: String): String {
        val pm = c.packageManager
        val pi = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
        val arr = JSONArray()
        val req = pi.requestedPermissions
        if (req != null) {
            for (p in req) {
                if (p == null) continue
                val o = JSONObject()
                o.put("p", p)
                o.put("on", pm.checkPermission(p, pkg) == PackageManager.PERMISSION_GRANTED)
                arr.put(o)
            }
        }
        val out = JSONObject()
        out.put("pkg", pkg)
        out.put("list", arr)
        return out.toString()
    }

    private fun installed(c: Context, pkg: String): Boolean {
        return try {
            c.packageManager.getPackageInfo(pkg, 0)
            true
        } catch (t: Throwable) {
            false
        }
    }

    /** Whether the installer module / hook is active, and which manager could open it. */
    fun moduleState(c: Context): String {
        val o = JSONObject()
        o.put(
            "lsposed",
            installed(c, "org.lsposed.manager") || installed(c, "de.robv.android.xposed.installer")
        )
        o.put(
            "magisk",
            installed(c, "com.topjohnwu.magisk") || installed(c, "io.github.huskydg.magisk")
                    || installed(c, "com.dergoogler.mmrl")
        )
        var hook = ""
        try {
            val sp = Class.forName("android.os.SystemProperties")
            hook = sp!!.getMethod("get", String::class.java, String::class.java)
                .invoke(null, "packageme.hook", "").toString()
        } catch (ignored: Throwable) {
        }
        var mod = ""
        try {
            val sp = Class.forName("android.os.SystemProperties")
            mod = sp!!.getMethod("get", String::class.java, String::class.java)
                .invoke(null, "packageme.module", "").toString()
        } catch (ignored: Throwable) {
        }
        o.put("hook", hook)
        o.put("module", mod)
        o.put("active", "1" == hook || "1" == mod)
        o.put("sdk", Build.VERSION.SDK_INT)
        return o.toString()
    }

    /** Opens LSPosed (or Vector) so the freshly installed module can be enabled and scoped. */
    fun openLsposed(c: Context): Boolean {
        val managers = arrayOf(
            "org.lsposed.manager", "org.lsposed.manager.debug", "io.github.vvb2060.vector",
            "com.vector.module", "de.robv.android.xposed.installer"
        )
        for (m in managers) {
            try {
                val i = c.packageManager.getLaunchIntentForPackage(m)
                if (i != null) {
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    c.startActivity(i)
                    return true
                }
            } catch (ignored: Throwable) {
            }
        }
        return false
    }

    /** The secret codes the managers answer to; a privileged broadcast opens them without a launcher. */
    fun lsposedSecretCommand(): String {
        val action = if (Build.VERSION.SDK_INT >= 29)
            "android.telephony.action.SECRET_CODE" else "android.provider.Telephony.SECRET_CODE"
        return "am broadcast -a $action -d android_secret_code://5776733 ; " +
                "am broadcast -a $action -d android_secret_code://832867"
    }

    /** Opens whichever module manager is installed. */
    fun openModuleManager(c: Context): Boolean {
        val targets = arrayOf(
            "org.lsposed.manager", "de.robv.android.xposed.installer",
            "com.topjohnwu.magisk", "io.github.huskydg.magisk", "com.dergoogler.mmrl"
        )
        for (t in targets) {
            try {
                val i = c.packageManager.getLaunchIntentForPackage(t)
                if (i != null) {
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    c.startActivity(i)
                    return true
                }
            } catch (ignored: Throwable) {
            }
        }
        return false
    }
}
