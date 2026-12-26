package com.packageme.installer

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.regex.Pattern

/** Downloads a package from an https link. Used only when the user switched network access on. */
object Net {
    /* a browser identity: Telegram and some CDNs serve a cut-down page to anything else, without the preview
       tags the Hall of Fame reads. This is why the pictures looked unavailable when they were public. */
    const val BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"

    fun interface Cb {
        fun progress(pct: Int, done: Long, total: Long)
    }

    class Cancel {
        @Volatile
        var on: Boolean = false
    }

    private const val MAX = 4L * 1024 * 1024 * 1024

    @JvmStatic
    fun download(dir: File, link: String, cb: Cb?, cancel: Cancel?): File {
        var u = link.trim()
        lateinit var c: HttpURLConnection
        var hops = 0
        while (true) {
            val url = URL(u)
            if (!"https".equals(url.getProtocol(), ignoreCase = true)) throw IOException("Only https links are allowed")
            c = url.openConnection() as HttpURLConnection
            c.setInstanceFollowRedirects(false)
            c.setConnectTimeout(15000)
            c.setReadTimeout(30000)
            c.setRequestProperty("User-Agent", "InstallerXOne/1.0")
            val code = c.getResponseCode()
            if (code >= 300 && code < 400) {
                val loc = c.getHeaderField("Location")
                c.disconnect()
                if (loc == null || ++hops > 5) throw IOException("Too many redirects")
                u = URL(url, loc).toString()
                continue
            }
            if (code != 200) { c.disconnect(); throw IOException("Server answered " + code) }
            break
        }
        var name: String? = null
        val cd = c.getHeaderField("Content-Disposition")
        if (cd != null) {
            val m = Pattern.compile("filename\\*?=(?:UTF-8'')?\"?([^\";]+)\"?", Pattern.CASE_INSENSITIVE).matcher(cd)
            if (m.find()) name = URLDecoder.decode(m.group(1), "UTF-8")
        }
        if (name == null || name!!.length == 0) {
            val path = URL(u).getPath()
            name = path.substring(path.lastIndexOf('/') + 1)
            try { name = URLDecoder.decode(name, "UTF-8") } catch (ignored: Throwable) { }
        }
        var nm: String = name!!.replace(Regex("[^A-Za-z0-9._-]"), "_")
        if (nm.length == 0) nm = "download"
        if (!nm.contains('.')) nm = nm + ".apk"
        val out = File(dir, nm)
        val total = c.getContentLengthLong()
        if (total > MAX) throw IOException("File is too large")
        val inp = c.getInputStream()
        val os = FileOutputStream(out)
        try {
            val buf = ByteArray(64 * 1024)
            var n: Int
            var done = 0L
            var last = -1
            n = inp.read(buf)
            while (n > 0) {
                if (cancel != null && cancel.on) throw IOException("Cancelled")
                os.write(buf, 0, n); done += n
                if (done > MAX) throw IOException("File is too large")
                val pct = if (total > 0) (100L * done / total).toInt() else -1
                if (cb != null && pct != last) { last = pct; cb.progress(pct, done, total) }
                n = inp.read(buf)
            }
        } finally { try { inp.close() } catch (ignored: Throwable) { }; os.close(); c.disconnect() }
        return out
    }

    /** GET a small JSON document. Only the GitHub API host is allowed (used by the update checker). */
    @JvmStatic
    fun getText(link: String): String {
        return getText(link, 1024 * 1024)
    }

    /** Same, but with a size cap the caller chooses (the debloat list is over a megabyte). */
    @JvmStatic
    fun getText(link: String, maxBytes: Int): String {
        val url = URL(link)
        if (!"https".equals(url.getProtocol(), ignoreCase = true) || !("api.github.com".equals(url.getHost(), ignoreCase = true)
                        || "raw.githubusercontent.com".equals(url.getHost(), ignoreCase = true)
                        || "github.com".equals(url.getHost(), ignoreCase = true)
                        || "www.github.com".equals(url.getHost(), ignoreCase = true)
                        || "t.me".equals(url.getHost(), ignoreCase = true)
                        || "ntfy.sh".equals(url.getHost(), ignoreCase = true)
                        || "telegram.me".equals(url.getHost(), ignoreCase = true)))
            throw IOException("Host not allowed")
        val c = url.openConnection() as HttpURLConnection
        c.setConnectTimeout(15000); c.setReadTimeout(20000)
        c.setRequestProperty("User-Agent", BROWSER_UA)
        c.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        c.setRequestProperty("Accept", if (url.getHost().startsWith("api."))
            "application/vnd.github+json" else "text/html,application/xhtml+xml,*/*")
        val code = c.getResponseCode()
        if (code != 200) { c.disconnect(); throw IOException("Server answered " + code) }
        val inp = c.getInputStream()
        val b = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        try {
            var n = inp.read(buf)
            while (n > 0) {
                b.write(buf, 0, n)
                if (b.size() > maxBytes) throw IOException("Answer too large (" + b.size() / 1024 + " KB)")
                n = inp.read(buf)
            }
        } finally { inp.close(); c.disconnect() }
        return b.toString("UTF-8")
    }
}
