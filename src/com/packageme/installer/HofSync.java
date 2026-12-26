package com.packageme.installer;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Hall of Fame sync over plain HTTPS.
 *
 * A raw MQTT socket on 8883 is refused on many mobile networks, so the list travels over ntfy.sh instead: a
 * public publish/subscribe service that needs no account, no key and no server of our own, and answers on 443
 * like any web request. The owner posts the list to a topic; every device reads the newest message on it.
 */
final class HofSync {

    private static final String BASE = "https://ntfy.sh/";
    private static final String TOPIC = "packageme_hof_6c1f9a72b4";


    /** Posts the list to the shared channel. No account, no key, nothing of ours to run. */
    static void push(String json) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + TOPIC).openConnection();
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
        c.setRequestProperty("X-Cache", "yes");
        c.setRequestProperty("X-Title", "PackageMe");
        OutputStream o = c.getOutputStream();
        try { o.write(json.getBytes("UTF-8")); } finally { o.close(); }
        int code = c.getResponseCode();
        String body = readAll(c, code);
        c.disconnect();
        if (code < 200 || code >= 300) throw new Exception("Server answered " + code + ": " + trim(body));
    }

    /** The newest message on the topic, or "" when there is none yet. */
    static String pull() throws Exception {
        /* since=all returns the whole cache (every publish), which is what made this slow. Ask for the last day
           only, and take the newest line. */
        String body = "";
        try { body = pullOnce("/raw?poll=1&since=24h"); } catch (Throwable ignored) { }
        if (body.length() == 0) { try { body = pullOnce("/raw?poll=1&since=all"); } catch (Throwable ignored) { } }
        if (body.length() == 0) { try { body = pullOnce("/raw?poll=1"); } catch (Throwable ignored) { } }
        String last = "";
        for (String line : body.split("\n")) {
            String t = line.trim();
            if (t.startsWith("{")) last = t;
        }
        return last;
    }

    private static String pullOnce(String path) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + TOPIC + path).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("Accept", "text/plain");
        int code = c.getResponseCode();
        String body = readAll(c, code);
        c.disconnect();
        if (code < 200 || code >= 300) throw new Exception("Server answered " + code + ": " + trim(body));
        return body;
    }


    /**
     * The whole refresh, off the UI thread: the shared list, then every member's public page, then their picture
     * saved to a file. One answer goes back to the page, so it renders once instead of a dozen times.
     */
    static String refresh(Context ctx, String cachedJson) throws Exception { return refresh(ctx, cachedJson, false); }

    /** force: ignore the day-old cache and take the live name, bio and picture for every member. */
    static String refresh(Context ctx, String cachedJson, final boolean force) throws Exception {
        JSONObject list;
        String body = pull();
        if (body.length() > 0) list = new JSONObject(body);
        else if (cachedJson != null && cachedJson.length() > 0) list = new JSONObject(cachedJson);
        else list = new JSONObject("{\"members\":[]}");

        JSONArray members = list.optJSONArray("members");
        if (members == null) { members = new JSONArray(); list.put("members", members); }

        File dir = new File(ctx.getFilesDir(), "hof");
        if (!dir.exists()) dir.mkdirs();

        /* everyone at once: waiting for five people one after another is what made the pictures crawl in */
        java.util.List<Runnable> work = new java.util.ArrayList<Runnable>();
        for (int i = 0; i < members.length(); i++) {
            final JSONObject m = members.optJSONObject(i);
            if (m == null) continue;
            final String login = clean(m.optString("login", ""));
            final String tg = clean(m.optString("telegram", ""));
            final boolean complete = m.optString("name").length() > 0 && m.optString("bio").length() > 0
                    && m.optString("picLocal").length() > 0 && m.optLong("fetchedAt", 0) > 0;
            final long fetched = m.optLong("fetchedAt", 0);
            work.add(new Runnable() { public void run() {
                try {
                    if (!force && complete && System.currentTimeMillis() - fetched < 24 * 3600 * 1000L) return;
                    if (force) m.put("picLocal", "");   /* a fresh picture, not the file already on disk */
                    if (login.length() > 0 && !fillGithub(m, login, force)) fill(m, "https://github.com/" + login, "ghAvatar", "name", login, force);
                    if (tg.length() > 0) fill(m, "https://t.me/" + tg, "tgAvatar", "name", tg, force);
                    String pic = m.optString("ghAvatar", m.optString("tgAvatar", ""));
                    if (pic.length() > 0 && m.optString("picLocal").length() == 0)
                        m.put("picLocal", cachePicture(ctx, dir, small(pic)));
                    boolean done = m.optString("name").length() > 0 && m.optString("bio").length() > 0
                            && (m.optString("picLocal").length() > 0 || m.optString("ghAvatar").length() > 0
                                || m.optString("tgAvatar").length() > 0);
                    if (!done) Journal.add("incomplete: " + (login.length() > 0 ? login : tg));
                    m.put("fetchedAt", done ? System.currentTimeMillis() : 0);
                } catch (Throwable t) { Journal.add("member failed: " + t); }
            }});
        }
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(4);
        try {
            java.util.List<java.util.concurrent.Future<?>> futures = new java.util.ArrayList<java.util.concurrent.Future<?>>();
            for (Runnable r : work) futures.add(pool.submit(r));
            for (java.util.concurrent.Future<?> f : futures) {
                try { f.get(25, java.util.concurrent.TimeUnit.SECONDS); } catch (Throwable ignored) { }
            }
        } finally { pool.shutdownNow(); }
        return list.toString();
    }

    /** GitHub's own API: a few hundred bytes instead of a whole page, and it carries the picture too. */
    private static boolean fillGithub(JSONObject m, String login) { return fillGithub(m, login, false); }

    private static boolean fillGithub(JSONObject m, String login, boolean live) {
        try {
            String body = Net.getText("https://api.github.com/users/" + login, 512 * 1024);
            JSONObject u = new JSONObject(body);
            String name = u.optString("name", "");
            String bio = u.optString("bio", "");
            String avatar = u.optString("avatar_url", "");
            String cur = m.optString("name", "");
            if (name.length() > 0 && (cur.length() == 0 || cur.equalsIgnoreCase(login) || cur.equalsIgnoreCase("@" + login)))
                m.put("name", name);
            if (bio.length() > 0 && m.optString("bio").length() == 0) m.put("bio", bio);
            if (avatar.length() > 0) m.put("ghAvatar", avatar);
            if (live && name.length() > 0) m.put("name", name);
            Journal.add("github profile " + login + ": " + (name.length() > 0 ? "ok" : "no name"));
            return name.length() > 0 || avatar.length() > 0;
        } catch (Throwable t) {
            Journal.add("github api " + login + " failed: " + t);
            return false;
        }
    }

    private static void fill(JSONObject m, String url, String picKey, String nameKey, String handle) { fill(m, url, picKey, nameKey, handle, false); }

    /** live: take the page's name and bio even when the member already has some — that is the point of a refresh. */
    private static void fill(JSONObject m, String url, String picKey, String nameKey, String handle, boolean live) {
        try {
            /* a cache-buster, so a page that changed is not answered from a stored copy */
            String bust = url + (url.indexOf('?') > -1 ? "&" : "?") + "v=" + System.currentTimeMillis();
            String html = Net.getText(bust, 2 * 1024 * 1024);
            String title = meta(html, "og:title");
            String desc = meta(html, "og:description");
            String image = meta(html, "og:image");
            if (title.length() > 0) {
                String nm = title.replaceAll("\\s*[·|]\\s*GitHub.*$", "").replaceAll("^GitHub\\s*[-–]\\s*", "").trim();
                String cur = m.optString(nameKey, "");
                if (live || cur.length() == 0 || cur.equalsIgnoreCase(handle) || cur.equalsIgnoreCase("@" + handle)) m.put(nameKey, nm);
            }
            if (desc.length() > 0 && (live || m.optString("bio").length() == 0))
                m.put("bio", desc.replaceAll("\\s+", " ").trim());
            if (image.length() > 0) m.put(picKey, image);
            Journal.add("profile " + handle + ": " + (image.length() > 0 ? "ok" : "no picture"));
        } catch (Throwable t) { Journal.add("profile " + handle + " failed: " + t); }
    }

    /** Ask for a small version: 120 px is plenty for a 42 px circle. */
    private static String small(String url) {
        if (url.contains("avatars.githubusercontent.com")) return url + (url.contains("?") ? "&" : "?") + "s=120";
        if (url.contains("t.me/i/userpic/")) return url.replace("/userpic/320/", "/userpic/160/");
        if (url.contains("github.com/") && url.endsWith(".png")) return url + "?size=120";
        return url;
    }

    private static String cachePicture(Context ctx, File dir, String url) throws Exception {
        /* the name carries the moment it was fetched: a refreshed picture must be a new file, otherwise the
           page (and the WebView) keep serving the old bytes from the same address */
        String ext = url.toLowerCase().endsWith(".png") ? ".png" : ".jpg";
        String name = "hof-" + Integer.toHexString(url.hashCode()) + "-" + System.currentTimeMillis() + ext;
        File dst = new File(dir, name);
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", Net.BROWSER_UA);
        c.setRequestProperty("Accept", "image/avif,image/webp,image/*,*/*;q=0.8");
        c.setRequestProperty("Referer", "https://t.me/");
        if (c.getResponseCode() != 200) throw new Exception("picture refused");
        InputStream in = c.getInputStream();
        try {
            OutputStream out = new java.io.FileOutputStream(dst);
            try {
                byte[] buf = new byte[16 * 1024]; int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            } finally { out.close(); }
        } finally { in.close(); c.disconnect(); }
        return ApkProvider.uriFor(name).toString();
    }

    private static String clean(String v) {
        return v == null ? "" : v.replaceAll("^https?://(www\\.)?(github\\.com|t\\.me|telegram\\.me)/", "")
                .replaceAll("^@", "").replaceAll("/+$", "").split("[/?#]")[0].trim();
    }

    private static String meta(String html, String prop) {
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("<meta[^>]*?(?:property|name)=[\"']" + prop + "[\"'][^>]*?>", java.util.regex.Pattern.CASE_INSENSITIVE)
                    .matcher(html);
            if (!m.find()) return "";
            java.util.regex.Matcher c = java.util.regex.Pattern
                    .compile("content=[\"']([^\"']*)[\"']", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(m.group());
            return c.find() ? c.group(1) : "";
        } catch (Throwable t) { return ""; }
    }

    private static String readAll(HttpURLConnection c, int code) throws Exception {
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        if (in == null) return "";
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try {
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        } finally { in.close(); }
        return b.toString("UTF-8");
    }

    private static String trim(String s) {
        if (s == null) return "";
        return s.length() > 160 ? s.substring(0, 160) : s;
    }
}
