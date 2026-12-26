package com.packageme.installer

import android.content.Context

import org.json.JSONArray
import org.json.JSONObject

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Hall of Fame sync over plain HTTPS.
 *
 * A raw MQTT socket on 8883 is refused on many mobile networks, so the list travels over ntfy.sh instead: a
 * public publish/subscribe service that needs no account, no key and no server of our own, and answers on 443
 * like any web request. The owner posts the list to a topic; every device reads the newest message on it.
 */
object HofSync {

    private const val BASE = "https://ntfy.sh/"
    private const val TOPIC = "packageme_hof_6c1f9a72b4"

    /** Posts the list to the shared channel. No account, no key, nothing of ours to run. */
    @JvmStatic
    fun push(json: String) {
        val c = URL(BASE + TOPIC).openConnection() as HttpURLConnection
        c.setRequestMethod("POST")
        c.setDoOutput(true)
        c.setConnectTimeout(15000)
        c.setReadTimeout(20000)
        c.setRequestProperty("Content-Type", "text/plain; charset=utf-8")
        c.setRequestProperty("X-Cache", "yes")
        c.setRequestProperty("X-Title", "PackageMe")
        val o = c.getOutputStream()
        try { o.write(json.toByteArray(Charsets.UTF_8)) } finally { o.close() }
        val code = c.getResponseCode()
        val body = readAll(c, code)
        c.disconnect()
        if (code < 200 || code >= 300) throw Exception("Server answered " + code + ": " + trim(body))
    }

    /** The newest message on the topic, or "" when there is none yet. */
    @JvmStatic
    fun pull(): String {
        /* since=all returns the whole cache (every publish), which is what made this slow. Ask for the last day
           only, and take the newest line. */
        var body = ""
        try { body = pullOnce("/raw?poll=1&since=24h") } catch (ignored: Throwable) { }
        if (body.length == 0) { try { body = pullOnce("/raw?poll=1&since=all") } catch (ignored: Throwable) { } }
        if (body.length == 0) { try { body = pullOnce("/raw?poll=1") } catch (ignored: Throwable) { } }
        var last = ""
        for (line in body.split("\n")) {
            val t = line.trim()
            if (t.startsWith("{")) last = t
        }
        return last
    }

    private fun pullOnce(path: String): String {
        val c = URL(BASE + TOPIC + path).openConnection() as HttpURLConnection
        c.setConnectTimeout(15000)
        c.setReadTimeout(20000)
        c.setRequestProperty("Accept", "text/plain")
        val code = c.getResponseCode()
        val body = readAll(c, code)
        c.disconnect()
        if (code < 200 || code >= 300) throw Exception("Server answered " + code + ": " + trim(body))
        return body
    }

    /**
     * The whole refresh, off the UI thread: the shared list, then every member's public page, then their picture
     * saved to a file. One answer goes back to the page, so it renders once instead of a dozen times.
     */
    @JvmStatic
    fun refresh(ctx: Context, cachedJson: String?): String = refresh(ctx, cachedJson, false)

    /** force: ignore the day-old cache and take the live name, bio and picture for every member. */
    @JvmStatic
    fun refresh(ctx: Context, cachedJson: String?, force: Boolean): String {
        val body = pull()
        val list = if (body.length > 0) JSONObject(body)
            else if (cachedJson != null && cachedJson.length > 0) JSONObject(cachedJson)
            else JSONObject("{\"members\":[]}")

        val members: JSONArray = list.optJSONArray("members") ?: JSONArray().also { list.put("members", it) }

        val dir = File(ctx.getFilesDir(), "hof")
        if (!dir.exists()) dir.mkdirs()

        /* everyone at once: waiting for five people one after another is what made the pictures crawl in */
        val work = java.util.ArrayList<Runnable>()
        for (i in 0 until members.length()) {
            val m = members.optJSONObject(i)
            if (m == null) continue
            val login = clean(m.optString("login", ""))
            val tg = clean(m.optString("telegram", ""))
            val complete = m.optString("name").length > 0 && m.optString("bio").length > 0
                    && m.optString("picLocal").length > 0 && m.optLong("fetchedAt", 0) > 0
            val fetched = m.optLong("fetchedAt", 0)
            work.add(Runnable {
                try {
                    if (!force && complete && System.currentTimeMillis() - fetched < 24 * 3600 * 1000L) return@Runnable
                    if (force) m.put("picLocal", "")   /* a fresh picture, not the file already on disk */
                    if (login.length > 0 && !fillGithub(m, login, force)) fill(m, "https://github.com/" + login, "ghAvatar", "name", login, force)
                    if (tg.length > 0) fill(m, "https://t.me/" + tg, "tgAvatar", "name", tg, force)
                    val pic = m.optString("ghAvatar", m.optString("tgAvatar", ""))
                    if (pic.length > 0 && m.optString("picLocal").length == 0)
                        m.put("picLocal", cachePicture(ctx, dir, small(pic)))
                    val done = m.optString("name").length > 0 && m.optString("bio").length > 0
                            && (m.optString("picLocal").length > 0 || m.optString("ghAvatar").length > 0
                                || m.optString("tgAvatar").length > 0)
                    if (!done) Journal.add("incomplete: " + (if (login.length > 0) login else tg))
                    m.put("fetchedAt", if (done) System.currentTimeMillis() else 0L)
                } catch (t: Throwable) { Journal.add("member failed: " + t) }
            })
        }
        val pool = java.util.concurrent.Executors.newFixedThreadPool(4)
        try {
            val futures = java.util.ArrayList<java.util.concurrent.Future<*>>()
            for (r in work) futures.add(pool.submit(r))
            for (f in futures) {
                try { f.get(25, java.util.concurrent.TimeUnit.SECONDS) } catch (ignored: Throwable) { }
            }
        } finally { pool.shutdownNow() }
        return list.toString()
    }

    /** GitHub's own API: a few hundred bytes instead of a whole page, and it carries the picture too. */
    private fun fillGithub(m: JSONObject, login: String): Boolean { return fillGithub(m, login, false) }

    private fun fillGithub(m: JSONObject, login: String, live: Boolean): Boolean {
        try {
            val body = Net.getText("https://api.github.com/users/" + login, 512 * 1024)
            val u = JSONObject(body)
            val name = u.optString("name", "")
            val bio = u.optString("bio", "")
            val avatar = u.optString("avatar_url", "")
            val cur = m.optString("name", "")
            if (name.length > 0 && (cur.length == 0 || cur.equals(login, ignoreCase = true) || cur.equals("@" + login, ignoreCase = true)))
                m.put("name", name)
            if (bio.length > 0 && m.optString("bio").length == 0) m.put("bio", bio)
            if (avatar.length > 0) m.put("ghAvatar", avatar)
            if (live && name.length > 0) m.put("name", name)
            Journal.add("github profile " + login + ": " + (if (name.length > 0) "ok" else "no name"))
            return name.length > 0 || avatar.length > 0
        } catch (t: Throwable) {
            Journal.add("github api " + login + " failed: " + t)
            return false
        }
    }

    private fun fill(m: JSONObject, url: String, picKey: String, nameKey: String, handle: String) { fill(m, url, picKey, nameKey, handle, false) }

    /** live: take the page's name and bio even when the member already has some — that is the point of a refresh. */
    private fun fill(m: JSONObject, url: String, picKey: String, nameKey: String, handle: String, live: Boolean) {
        try {
            /* a cache-buster, so a page that changed is not answered from a stored copy */
            val bust = url + (if (url.indexOf('?') > -1) "&" else "?") + "v=" + System.currentTimeMillis()
            val html = Net.getText(bust, 2 * 1024 * 1024)
            val title = meta(html, "og:title")
            val desc = meta(html, "og:description")
            val image = meta(html, "og:image")
            if (title.length > 0) {
                val nm = title.replace(Regex("\\s*[·|]\\s*GitHub.*$"), "").replace(Regex("^GitHub\\s*[-–]\\s*"), "").trim()
                val cur = m.optString(nameKey, "")
                if (live || cur.length == 0 || cur.equals(handle, ignoreCase = true) || cur.equals("@" + handle, ignoreCase = true)) m.put(nameKey, nm)
            }
            if (desc.length > 0 && (live || m.optString("bio").length == 0))
                m.put("bio", desc.replace(Regex("\\s+"), " ").trim())
            if (image.length > 0) m.put(picKey, image)
            Journal.add("profile " + handle + ": " + (if (image.length > 0) "ok" else "no picture"))
        } catch (t: Throwable) { Journal.add("profile " + handle + " failed: " + t) }
    }

    /** Ask for a small version: 120 px is plenty for a 42 px circle. */
    private fun small(url: String): String {
        if (url.contains("avatars.githubusercontent.com")) return url + (if (url.contains("?")) "&" else "?") + "s=120"
        if (url.contains("t.me/i/userpic/")) return url.replace("/userpic/320/", "/userpic/160/")
        if (url.contains("github.com/") && url.endsWith(".png")) return url + "?size=120"
        return url
    }

    private fun cachePicture(ctx: Context, dir: File, url: String): String {
        /* the name carries the moment it was fetched: a refreshed picture must be a new file, otherwise the
           page (and the WebView) keep serving the old bytes from the same address */
        val ext = if (url.lowercase().endsWith(".png")) ".png" else ".jpg"
        val name = "hof-" + Integer.toHexString(url.hashCode()) + "-" + System.currentTimeMillis() + ext
        val dst = File(dir, name)
        val c = URL(url).openConnection() as HttpURLConnection
        c.setConnectTimeout(15000)
        c.setReadTimeout(20000)
        c.setRequestProperty("User-Agent", Net.BROWSER_UA)
        c.setRequestProperty("Accept", "image/avif,image/webp,image/*,*/*;q=0.8")
        c.setRequestProperty("Referer", "https://t.me/")
        if (c.getResponseCode() != 200) throw Exception("picture refused")
        val inp = c.getInputStream()
        try {
            val out = java.io.FileOutputStream(dst)
            try {
                val buf = ByteArray(16 * 1024)
                var n = inp.read(buf)
                while (n > 0) { out.write(buf, 0, n); n = inp.read(buf) }
            } finally { out.close() }
        } finally { inp.close(); c.disconnect() }
        return ApkProvider.uriFor(name).toString()
    }

    private fun clean(v: String?): String {
        return if (v == null) "" else v.replace(Regex("^https?://(www\\.)?(github\\.com|t\\.me|telegram\\.me)/"), "")
                .replace(Regex("^@"), "").replace(Regex("/+$"), "").split(Regex("[/?#]"))[0].trim()
    }

    private fun meta(html: String, prop: String): String {
        try {
            val m = java.util.regex.Pattern
                    .compile("<meta[^>]*?(?:property|name)=[\"']" + prop + "[\"'][^>]*?>", java.util.regex.Pattern.CASE_INSENSITIVE)
                    .matcher(html)
            if (!m.find()) return ""
            val c = java.util.regex.Pattern
                    .compile("content=[\"']([^\"']*)[\"']", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(m.group())
            return if (c.find()) c.group(1) else ""
        } catch (t: Throwable) { return "" }
    }

    private fun readAll(c: HttpURLConnection, code: Int): String {
        val inp: InputStream? = if (code >= 400) c.getErrorStream() else c.getInputStream()
        if (inp == null) return ""
        val b = ByteArrayOutputStream()
        try {
            val buf = ByteArray(8192)
            var n = inp.read(buf)
            while (n > 0) { b.write(buf, 0, n); n = inp.read(buf) }
        } finally { inp.close() }
        return b.toString("UTF-8")
    }

    private fun trim(s: String?): String {
        if (s == null) return ""
        return if (s.length > 160) s.substring(0, 160) else s
    }
}
