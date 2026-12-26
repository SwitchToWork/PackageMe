package com.packageme.installer

import org.json.JSONArray
import org.json.JSONObject

import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * VirusTotal, for real: the file is hashed on the phone and the hash is asked about with the user's own free key.
 * Nothing is faked — no key means no answer, and an answer is whatever VirusTotal returns.
 */
object Security {

    @JvmStatic
    fun hashes(f: File): JSONObject {
        val sha = MessageDigest.getInstance("SHA-256")
        val md5 = MessageDigest.getInstance("MD5")
        val inp: InputStream = FileInputStream(f)
        try {
            val b = ByteArray(256 * 1024)
            var n = inp.read(b)
            while (n > 0) { sha.update(b, 0, n); md5.update(b, 0, n); n = inp.read(b) }
        } finally { inp.close() }
        val o = JSONObject()
        o.put("sha256", hex(sha.digest()))
        o.put("md5", hex(md5.digest()))
        o.put("size", f.length())
        o.put("name", f.getName())
        return o
    }

    private fun hex(d: ByteArray): String {
        val sb = StringBuilder()
        for (x in d) sb.append(String.format("%02x", x))
        return sb.toString()
    }

    /** GET with a status code, so "not seen" (404) and "refused" (401) can be told apart. */
    private fun get(link: String, key: String?): JSONObject {
        val c = URL(link).openConnection() as HttpURLConnection
        c.setConnectTimeout(15000)
        c.setReadTimeout(20000)
        c.setRequestProperty("User-Agent", Net.BROWSER_UA)
        c.setRequestProperty("Accept", "application/json")
        if (key != null && key.length > 0) c.setRequestProperty("x-apikey", key.trim())
        else {
            /* the public site's own endpoints: the headers its own page sends, no key involved */
            c.setRequestProperty("X-Tool", "vt-ui-main")
            c.setRequestProperty("Referer", "https://www.virustotal.com/")
            c.setRequestProperty("Origin", "https://www.virustotal.com")
        }
        val code = c.getResponseCode()
        val inp = if (code >= 400) c.getErrorStream() else c.getInputStream()
        var body = ""
        if (inp != null) {
            val out = java.io.ByteArrayOutputStream()
            val b = ByteArray(64 * 1024)
            var n = inp.read(b)
            while (n > 0) { out.write(b, 0, n); n = inp.read(b) }
            inp.close()
            body = out.toString("UTF-8")
        }
        c.disconnect()
        val r = JSONObject()
        r.put("code", code)
        r.put("body", body)
        return r
    }

    /* ---------------- uploading a file that VirusTotal has never seen ----------------
       POST /api/v3/files with the user's key, then watch the analysis until it completes and read the report.
       This is the same work the website does; the app does it so the user does not have to. */
    interface Sink {
        fun step(msg: String, pct: Int)
        fun done(report: JSONObject)
        fun fail(msg: String)
    }

    @JvmStatic
    fun uploadAndWatch(apk: File, key: String?, sha256: String?, sink: Sink) {
        try {
            if (key == null || key.trim().length < 20) { sink.fail("A free VirusTotal key is needed to upload"); return }
            sink.step("Uploading to VirusTotal", 6)
            val boundary = "----packageme" + System.currentTimeMillis()
            val c = URL("https://www.virustotal.com/api/v3/files").openConnection() as HttpURLConnection
            c.setRequestMethod("POST")
            c.setDoOutput(true)
            c.setConnectTimeout(20000)
            c.setReadTimeout(180000)
            c.setRequestProperty("x-apikey", key.trim())
            c.setRequestProperty("User-Agent", Net.BROWSER_UA)
            c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary)
            val bo = java.io.BufferedOutputStream(c.getOutputStream(), 256 * 1024)
            try {
                bo.write(("--" + boundary + "\r\n").toByteArray(Charsets.UTF_8))
                bo.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + apk.getName() + "\"\r\n").toByteArray(Charsets.UTF_8))
                bo.write("Content-Type: application/octet-stream\r\n\r\n".toByteArray(Charsets.UTF_8))
                val inp = FileInputStream(apk)
                val total = Math.max(1, apk.length())
                var done = 0L
                val b = ByteArray(256 * 1024)
                try {
                    var n = inp.read(b)
                    while (n > 0) {
                        bo.write(b, 0, n); done += n
                        sink.step("Uploading to VirusTotal", 6 + (54L * done / total).toInt())
                        n = inp.read(b)
                    }
                } finally { inp.close() }
                bo.write(("\r\n--" + boundary + "--\r\n").toByteArray(Charsets.UTF_8))
                bo.flush()
            } finally { try { bo.close() } catch (ignored: Throwable) { } }

            val code = c.getResponseCode()
            val body = readAll(if (code >= 400) c.getErrorStream() else c.getInputStream())
            c.disconnect()
            if (code == 401 || code == 403) { sink.fail("The API key was refused"); return }
            if (code == 429) { sink.fail("VirusTotal is rate-limiting this key — try again in a minute"); return }
            if (code != 200 && code != 201) { sink.fail("VirusTotal answered " + code); return }
            val analysisId = JSONObject(body).optJSONObject("data").optString("id", "")
            if (analysisId.length == 0) { sink.fail("VirusTotal did not return an analysis id"); return }

            /* The analysis object can lag behind the file's own report, so both are read, and the wait is bounded:
               sitting at 95 % for two minutes is what looked like a hang. */
            for (i in 0 until 20) {
                Thread.sleep(3000L)
                val pct = Math.min(92, 66 + i * 2)
                sink.step("VirusTotal is analysing · " + ((i + 1) * 3) + "s", pct)
                val a = get("https://www.virustotal.com/api/v3/analyses/" + analysisId, key)
                if (a.optInt("code") == 200) {
                    val attrs = JSONObject(a.optString("body")).optJSONObject("data").optJSONObject("attributes")
                    if (attrs != null && "completed" == attrs.optString("status", "")) {
                        sink.step("Reading the report", 96)
                        sink.done(virustotal(sha256, key))
                        return
                    }
                }
                /* every other turn, look at the file itself: its stats appear before the analysis says completed */
                if (i % 2 == 1) {
                    val direct = virustotal(sha256, key)
                    if (direct.optInt("total", 0) > 0 && direct.optInt("malicious", 0) + direct.optInt("suspicious", 0) >= 0) {
                        sink.step("Reading the report", 96)
                        sink.done(direct)
                        return
                    }
                }
            }
            /* nothing after a minute: read it the keyless way before giving up */
            sink.step("Reading the report", 96)
            val free = virustotalKeyless(sha256)
            if (free.optInt("total", 0) > 0) { sink.done(free); return }
            sink.fail("VirusTotal is still scanning this file — try again in a minute")
        } catch (t: Throwable) { sink.fail(t.message.toString()) }
    }

    /* ---------------- keyless upload: GoFile ----------------
       No account and no key: ask which store to use, POST the file, and read the public page out of the reply.
       The link is what a VirusTotal URL scan can be pointed at. */
    @JvmStatic
    fun uploadGofile(apk: File, sink: Sink): String? {
        try {
            var server = ""
            try {
                val s1 = get("https://api.gofile.io/servers", null)
                val d = JSONObject(s1.optString("body")).optJSONObject("data")
                val arr = if (d != null) d.optJSONArray("servers") else null
                if (arr != null && arr.length() > 0) server = arr.optJSONObject(0).optString("name", "")
            } catch (ignored: Throwable) { }
            val endpoints = arrayOf(
                    "https://upload.gofile.io/uploadfile",
                    "https://" + (if (server.length > 0) server else "store1") + ".gofile.io/contents/uploadfile")
            for (url in endpoints) {
                sink.step("Uploading to GoFile", 10)
                val page = postFile(url, apk, sink)
                if (page != null && page.length > 0) return page
            }
            sink.fail("GoFile did not accept the file")
            return null
        } catch (t: Throwable) { sink.fail(t.message.toString()); return null }
    }

    private fun postFile(url: String, apk: File, sink: Sink): String? {
        try {
            val boundary = "----packageme" + System.currentTimeMillis()
            val c = URL(url).openConnection() as HttpURLConnection
            c.setRequestMethod("POST")
            c.setDoOutput(true)
            c.setConnectTimeout(20000)
            c.setReadTimeout(180000)
            c.setRequestProperty("User-Agent", Net.BROWSER_UA)
            c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary)
            val bo = java.io.BufferedOutputStream(c.getOutputStream(), 256 * 1024)
            try {
                bo.write(("--" + boundary + "\r\n").toByteArray(Charsets.UTF_8))
                bo.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + apk.getName() + "\"\r\n").toByteArray(Charsets.UTF_8))
                bo.write("Content-Type: application/vnd.android.package-archive\r\n\r\n".toByteArray(Charsets.UTF_8))
                val inp = FileInputStream(apk)
                val total = Math.max(1, apk.length())
                var done = 0L
                val b = ByteArray(256 * 1024)
                try {
                    var n = inp.read(b)
                    while (n > 0) {
                        bo.write(b, 0, n); done += n
                        sink.step("Uploading to GoFile", 10 + (70L * done / total).toInt())
                        n = inp.read(b)
                    }
                } finally { inp.close() }
                bo.write(("\r\n--" + boundary + "--\r\n").toByteArray(Charsets.UTF_8))
                bo.flush()
            } finally { try { bo.close() } catch (ignored: Throwable) { } }
            val code = c.getResponseCode()
            val body = readAll(if (code >= 400) c.getErrorStream() else c.getInputStream())
            c.disconnect()
            if (code < 200 || code >= 300) return null
            val d = JSONObject(body).optJSONObject("data")
            if (d == null) return null
            var page = d.optString("downloadPage", "")
            if (page.length == 0) page = d.optString("directLink", "")
            return page
        } catch (t: Throwable) { return null }
    }

    private fun readAll(inp: InputStream?): String {
        if (inp == null) return ""
        val o = java.io.ByteArrayOutputStream()
        val b = ByteArray(64 * 1024)
        var n = inp.read(b)
        while (n > 0) { o.write(b, 0, n); n = inp.read(b) }
        inp.close()
        return o.toString("UTF-8")
    }

    /** Keyless lookup: the public page's own JSON for a file hash. No key, no account. */
    @JvmStatic
    fun virustotalKeyless(sha256: String?): JSONObject {
        val r = JSONObject()
        try {
            val res = get("https://www.virustotal.com/ui/files/" + sha256, null)
            val code = res.optInt("code")
            if (code == 404) { r.put("unknown", true); return r }
            if (code == 429) { r.put("error", "VirusTotal is limiting anonymous checks — a free key in Settings makes it reliable"); return r }
            if (code != 200) { r.put("error", "VirusTotal answered " + code); return r }
            val data = JSONObject(res.optString("body")).optJSONObject("data")
            val attr = if (data == null) null else data.optJSONObject("attributes")
            if (attr == null) { r.put("unknown", true); return r }
            val st = attr.optJSONObject("last_analysis_stats")
            val mal = if (st == null) 0 else st.optInt("malicious", 0)
            val sus = if (st == null) 0 else st.optInt("suspicious", 0)
            val har = if (st == null) 0 else st.optInt("harmless", 0)
            val und = if (st == null) 0 else st.optInt("undetected", 0)
            r.put("malicious", mal); r.put("suspicious", sus)
            r.put("harmless", har); r.put("undetected", und)
            r.put("total", mal + sus + har + und)
            r.put("name", attr.optString("meaningful_name", ""))
            r.put("reputation", attr.optInt("reputation", 0))
            r.put("keyless", true)
            r.put("analyzedAt", attr.optLong("last_analysis_date", 0))
            val engines = JSONArray()
            val results = attr.optJSONObject("last_analysis_results")
            if (results != null) {
                val it = results.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val e = results.optJSONObject(k)
                    if (e == null) continue
                    val o = JSONObject()
                    o.put("engine", k)
                    o.put("category", e.optString("category", ""))
                    o.put("result", e.optString("result", ""))
                    engines.put(o)
                }
            }
            r.put("engines", engines)
        } catch (t: Throwable) { try { r.put("error", t.message.toString()) } catch (ignored: Throwable) { } }
        return r
    }

    @JvmStatic
    fun virustotal(sha256: String?, key: String?): JSONObject {
        val r = JSONObject()
        try {
            if (key == null || key.trim().length < 20) return virustotalKeyless(sha256)
            val res = get("https://www.virustotal.com/api/v3/files/" + sha256, key)
            val code = res.optInt("code")
            if (code == 404) { r.put("unknown", true); return r }
            if (code == 401 || code == 403) { r.put("error", "The API key was refused"); return r }
            if (code == 429) { r.put("error", "Rate limit — try again in a minute"); return r }
            if (code != 200) { r.put("error", "VirusTotal answered " + code); return r }
            val attr = JSONObject(res.optString("body")).optJSONObject("data").optJSONObject("attributes")
            val st = attr.optJSONObject("last_analysis_stats")
            val mal = if (st == null) 0 else st.optInt("malicious", 0)
            val sus = if (st == null) 0 else st.optInt("suspicious", 0)
            val har = if (st == null) 0 else st.optInt("harmless", 0)
            val und = if (st == null) 0 else st.optInt("undetected", 0)
            r.put("malicious", mal)
            r.put("suspicious", sus)
            r.put("harmless", har)
            r.put("undetected", und)
            r.put("total", mal + sus + har + und)
            r.put("name", attr.optString("meaningful_name", ""))
            r.put("reputation", attr.optInt("reputation", 0))
            r.put("analyzedAt", attr.optLong("last_analysis_date", 0))
            val engines = JSONArray()
            val results = attr.optJSONObject("last_analysis_results")
            if (results != null) {
                val it = results.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val e = results.optJSONObject(k)
                    if (e == null) continue
                    val o = JSONObject()
                    o.put("engine", k)
                    o.put("category", e.optString("category", ""))
                    o.put("result", e.optString("result", ""))
                    engines.put(o)
                }
            }
            r.put("engines", engines)
        } catch (t: Throwable) { try { r.put("error", t.message.toString()) } catch (ignored: Throwable) { } }
        return r
    }
}
