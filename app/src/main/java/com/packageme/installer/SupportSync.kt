package com.packageme.installer

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Dev Support over the same public channel the Hall of Fame uses.
 *
 * Each message is its own entry on the topic (never a rewritten list), so two people can write at the same time
 * without overwriting each other. A reply is an entry that carries the id of the message it answers, which is how
 * the thread is rebuilt on both sides.
 */
object SupportSync {

    private const val BASE = "https://ntfy.sh/"
    private const val TOPIC = "packageme_support_6c1f9a72b4"

    @JvmStatic
    fun send(json: String) {
        val c = URL(BASE + TOPIC).openConnection() as HttpURLConnection
        c.setRequestMethod("POST")
        c.setDoOutput(true)
        c.setConnectTimeout(15000)
        c.setReadTimeout(20000)
        c.setDoInput(true)
        c.setRequestProperty("Content-Type", "text/plain; charset=utf-8")
        c.setRequestProperty("User-Agent", Net.BROWSER_UA)
        c.setRequestProperty("Cache-Control", "no-cache")
        val body = json.toByteArray(Charsets.UTF_8)
        c.setFixedLengthStreamingMode(body.size)
        val out = c.getOutputStream()
        try { out.write(body); out.flush() } finally { out.close() }
        val code = c.getResponseCode()
        /* read the answer: an unfinished request is what makes some servers drop the message */
        if (code >= 200 && code < 300) {
            try {
                val inp = c.getInputStream()
                val buf = ByteArray(4096)
                while (inp.read(buf) > 0) { }
                inp.close()
            } catch (ignored: Throwable) { }
        } else {
            var why = ""
            try {
                val inp = c.getErrorStream()
                if (inp != null) {
                    val buf = ByteArray(2048)
                    val n = inp.read(buf)
                    if (n > 0) why = String(buf, 0, n, Charsets.UTF_8)
                    inp.close()
                }
            } catch (ignored: Throwable) { }
            c.disconnect()
            throw Exception("Server answered " + code + (if (why.length > 0) ": " + why.trim() else ""))
        }
        c.disconnect()
    }

    /** Every entry since the beginning of the cache, oldest first, as a JSON array. */
    @JvmStatic
    fun fetch(): String {
        var raw = ""
        try { raw = once("/json?poll=1&since=12h") } catch (ignored: Throwable) { }
        if (raw.length == 0) { try { raw = once("/json?poll=1&since=all") } catch (ignored: Throwable) { } }
        val out = StringBuilder("[")
        var first = true
        for (line in raw.split("\n")) {
            val t = line.trim()
            if (!t.startsWith("{")) continue
            if (!first) out.append(',')
            out.append(t)
            first = false
        }
        out.append(']')
        return out.toString()
    }

    private fun once(path: String): String {
        val c = URL(BASE + TOPIC + path).openConnection() as HttpURLConnection
        c.setConnectTimeout(15000)
        c.setReadTimeout(20000)
        c.setRequestProperty("User-Agent", Net.BROWSER_UA)
        val code = c.getResponseCode()
        if (code != 200) { c.disconnect(); throw Exception("Server answered " + code) }
        val inp = c.getInputStream()
        val b = ByteArrayOutputStream()
        try {
            val buf = ByteArray(64 * 1024)
            var n = inp.read(buf)
            while (n > 0) { b.write(buf, 0, n); n = inp.read(buf) }
        } finally { inp.close(); c.disconnect() }
        return b.toString("UTF-8")
    }
}
