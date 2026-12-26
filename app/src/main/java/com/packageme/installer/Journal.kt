package com.packageme.installer

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Small rolling text log, shown in Settings > Logs. */
object Journal {
    private var file: File? = null
    private const val MAX = 256 * 1024L

    @Synchronized
    fun init(c: Context) {
        file = File(c.filesDir, "install.log")
    }

    @Synchronized
    fun add(line: String) {
        try {
            val f = file ?: return
            if (f.length() > MAX) {
                var t = read()
                t = t.substring(t.length / 2)
                val o = FileOutputStream(f, false)
                o.write(t.toByteArray(Charsets.UTF_8))
                o.close()
            }
            val ts = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
            val o = FileOutputStream(f, true)
            o.write((ts + "  " + line + "\n").toByteArray(Charsets.UTF_8))
            o.close()
        } catch (ignored: Throwable) {
        }
    }

    /** The whole log plus a short header, for the "export" action. */
    @Synchronized
    fun dump(c: Context): String {
        val b = StringBuilder()
        b.append("PackageMe log\n")
        b.append("Device: ").append(android.os.Build.MANUFACTURER).append(" ").append(android.os.Build.MODEL).append("\n")
        b.append("Android ").append(android.os.Build.VERSION.RELEASE)
            .append(" (API ").append(android.os.Build.VERSION.SDK_INT).append(")\n")
        try {
            b.append("App: ").append(c.packageManager.getPackageInfo(c.packageName, 0).versionName).append("\n")
        } catch (ignored: Throwable) {
        }
        b.append("-----\n").append(read())
        return b.toString()
    }

    @Synchronized
    fun read(): String {
        try {
            val f = file
            if (f == null || !f.exists()) return ""
            val `in` = java.io.FileInputStream(f)
            val b = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var n = `in`.read(buf)
            while (n > 0) {
                b.write(buf, 0, n)
                n = `in`.read(buf)
            }
            `in`.close()
            return b.toString("UTF-8")
        } catch (t: Throwable) {
            return ""
        }
    }

    @Synchronized
    fun clear() {
        try {
            file?.delete()
        } catch (ignored: Throwable) {
        }
    }
}
