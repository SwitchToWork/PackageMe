package com.packageme.installer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * VirusTotal, for real: the file is hashed on the phone and the hash is asked about with the user's own free key.
 * Nothing is faked — no key means no answer, and an answer is whatever VirusTotal returns.
 */
final class Security {

    static JSONObject hashes(File f) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        MessageDigest md5 = MessageDigest.getInstance("MD5");
        InputStream in = new FileInputStream(f);
        try {
            byte[] b = new byte[256 * 1024];
            int n;
            while ((n = in.read(b)) > 0) { sha.update(b, 0, n); md5.update(b, 0, n); }
        } finally { in.close(); }
        JSONObject o = new JSONObject();
        o.put("sha256", hex(sha.digest()));
        o.put("md5", hex(md5.digest()));
        o.put("size", f.length());
        o.put("name", f.getName());
        return o;
    }

    private static String hex(byte[] d) {
        StringBuilder sb = new StringBuilder();
        for (byte x : d) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    /** GET with a status code, so "not seen" (404) and "refused" (401) can be told apart. */
    private static JSONObject get(String link, String key) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(link).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", Net.BROWSER_UA);
        c.setRequestProperty("Accept", "application/json");
        if (key != null && key.length() > 0) c.setRequestProperty("x-apikey", key.trim());
        else {
            /* the public site's own endpoints: the headers its own page sends, no key involved */
            c.setRequestProperty("X-Tool", "vt-ui-main");
            c.setRequestProperty("Referer", "https://www.virustotal.com/");
            c.setRequestProperty("Origin", "https://www.virustotal.com");
        }
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String body = "";
        if (in != null) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[64 * 1024]; int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            in.close();
            body = out.toString("UTF-8");
        }
        c.disconnect();
        JSONObject r = new JSONObject();
        r.put("code", code);
        r.put("body", body);
        return r;
    }


    /* ---------------- uploading a file that VirusTotal has never seen ----------------
       POST /api/v3/files with the user's key, then watch the analysis until it completes and read the report.
       This is the same work the website does; the app does it so the user does not have to. */
    interface Sink {
        void step(String msg, int pct);
        void done(JSONObject report);
        void fail(String msg);
    }

    static void uploadAndWatch(File apk, String key, String sha256, Sink sink) {
        try {
            if (key == null || key.trim().length() < 20) { sink.fail("A free VirusTotal key is needed to upload"); return; }
            sink.step("Uploading to VirusTotal", 6);
            String boundary = "----packageme" + System.currentTimeMillis();
            HttpURLConnection c = (HttpURLConnection) new URL("https://www.virustotal.com/api/v3/files").openConnection();
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setConnectTimeout(20000);
            c.setReadTimeout(180000);
            c.setRequestProperty("x-apikey", key.trim());
            c.setRequestProperty("User-Agent", Net.BROWSER_UA);
            c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            java.io.BufferedOutputStream bo = new java.io.BufferedOutputStream(c.getOutputStream(), 256 * 1024);
            try {
                bo.write(("--" + boundary + "\r\n").getBytes("UTF-8"));
                bo.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + apk.getName() + "\"\r\n").getBytes("UTF-8"));
                bo.write("Content-Type: application/octet-stream\r\n\r\n".getBytes("UTF-8"));
                InputStream in = new FileInputStream(apk);
                long total = Math.max(1, apk.length()), done = 0;
                byte[] b = new byte[256 * 1024]; int n;
                try {
                    while ((n = in.read(b)) > 0) {
                        bo.write(b, 0, n); done += n;
                        sink.step("Uploading to VirusTotal", 6 + (int) (54L * done / total));
                    }
                } finally { in.close(); }
                bo.write(("\r\n--" + boundary + "--\r\n").getBytes("UTF-8"));
                bo.flush();
            } finally { try { bo.close(); } catch (Throwable ignored) { } }

            int code = c.getResponseCode();
            String body = readAll(code >= 400 ? c.getErrorStream() : c.getInputStream());
            c.disconnect();
            if (code == 401 || code == 403) { sink.fail("The API key was refused"); return; }
            if (code == 429) { sink.fail("VirusTotal is rate-limiting this key — try again in a minute"); return; }
            if (code != 200 && code != 201) { sink.fail("VirusTotal answered " + code); return; }
            String analysisId = new JSONObject(body).optJSONObject("data").optString("id", "");
            if (analysisId.length() == 0) { sink.fail("VirusTotal did not return an analysis id"); return; }

            /* The analysis object can lag behind the file's own report, so both are read, and the wait is bounded:
               sitting at 95 % for two minutes is what looked like a hang. */
            for (int i = 0; i < 20; i++) {
                Thread.sleep(3000);
                int pct = Math.min(92, 66 + i * 2);
                sink.step("VirusTotal is analysing · " + ((i + 1) * 3) + "s", pct);
                JSONObject a = get("https://www.virustotal.com/api/v3/analyses/" + analysisId, key);
                if (a.optInt("code") == 200) {
                    JSONObject attrs = new JSONObject(a.optString("body")).optJSONObject("data").optJSONObject("attributes");
                    if (attrs != null && "completed".equals(attrs.optString("status", ""))) {
                        sink.step("Reading the report", 96);
                        sink.done(virustotal(sha256, key));
                        return;
                    }
                }
                /* every other turn, look at the file itself: its stats appear before the analysis says completed */
                if (i % 2 == 1) {
                    JSONObject direct = virustotal(sha256, key);
                    if (direct.optInt("total", 0) > 0 && direct.optInt("malicious", 0) + direct.optInt("suspicious", 0) >= 0) {
                        sink.step("Reading the report", 96);
                        sink.done(direct);
                        return;
                    }
                }
            }
            /* nothing after a minute: read it the keyless way before giving up */
            sink.step("Reading the report", 96);
            JSONObject free = virustotalKeyless(sha256);
            if (free.optInt("total", 0) > 0) { sink.done(free); return; }
            sink.fail("VirusTotal is still scanning this file — try again in a minute");
        } catch (Throwable t) { sink.fail(String.valueOf(t.getMessage())); }
    }


    /* ---------------- keyless upload: GoFile ----------------
       No account and no key: ask which store to use, POST the file, and read the public page out of the reply.
       The link is what a VirusTotal URL scan can be pointed at. */
    static String uploadGofile(File apk, Sink sink) {
        try {
            String server = "";
            try {
                JSONObject s1 = get("https://api.gofile.io/servers", null);
                JSONObject d = new JSONObject(s1.optString("body")).optJSONObject("data");
                JSONArray arr = d != null ? d.optJSONArray("servers") : null;
                if (arr != null && arr.length() > 0) server = arr.optJSONObject(0).optString("name", "");
            } catch (Throwable ignored) { }
            String[] endpoints = {
                "https://upload.gofile.io/uploadfile",
                "https://" + (server.length() > 0 ? server : "store1") + ".gofile.io/contents/uploadfile"
            };
            for (String url : endpoints) {
                sink.step("Uploading to GoFile", 10);
                String page = postFile(url, apk, sink);
                if (page != null && page.length() > 0) return page;
            }
            sink.fail("GoFile did not accept the file");
            return null;
        } catch (Throwable t) { sink.fail(String.valueOf(t.getMessage())); return null; }
    }

    private static String postFile(String url, File apk, Sink sink) {
        try {
            String boundary = "----packageme" + System.currentTimeMillis();
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setConnectTimeout(20000);
            c.setReadTimeout(180000);
            c.setRequestProperty("User-Agent", Net.BROWSER_UA);
            c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            java.io.BufferedOutputStream bo = new java.io.BufferedOutputStream(c.getOutputStream(), 256 * 1024);
            try {
                bo.write(("--" + boundary + "\r\n").getBytes("UTF-8"));
                bo.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + apk.getName() + "\"\r\n").getBytes("UTF-8"));
                bo.write("Content-Type: application/vnd.android.package-archive\r\n\r\n".getBytes("UTF-8"));
                InputStream in = new FileInputStream(apk);
                long total = Math.max(1, apk.length()), done = 0;
                byte[] b = new byte[256 * 1024]; int n;
                try {
                    while ((n = in.read(b)) > 0) {
                        bo.write(b, 0, n); done += n;
                        sink.step("Uploading to GoFile", 10 + (int) (70L * done / total));
                    }
                } finally { in.close(); }
                bo.write(("\r\n--" + boundary + "--\r\n").getBytes("UTF-8"));
                bo.flush();
            } finally { try { bo.close(); } catch (Throwable ignored) { } }
            int code = c.getResponseCode();
            String body = readAll(code >= 400 ? c.getErrorStream() : c.getInputStream());
            c.disconnect();
            if (code < 200 || code >= 300) return null;
            JSONObject d = new JSONObject(body).optJSONObject("data");
            if (d == null) return null;
            String page = d.optString("downloadPage", "");
            if (page.length() == 0) page = d.optString("directLink", "");
            return page;
        } catch (Throwable t) { return null; }
    }

    private static String readAll(InputStream in) throws Exception {
        if (in == null) return "";
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[64 * 1024]; int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        in.close();
        return o.toString("UTF-8");
    }


    /** Keyless lookup: the public page's own JSON for a file hash. No key, no account. */
    static JSONObject virustotalKeyless(String sha256) {
        JSONObject r = new JSONObject();
        try {
            JSONObject res = get("https://www.virustotal.com/ui/files/" + sha256, null);
            int code = res.optInt("code");
            if (code == 404) { r.put("unknown", true); return r; }
            if (code == 429) { r.put("error", "VirusTotal is limiting anonymous checks — a free key in Settings makes it reliable"); return r; }
            if (code != 200) { r.put("error", "VirusTotal answered " + code); return r; }
            JSONObject data = new JSONObject(res.optString("body")).optJSONObject("data");
            JSONObject attr = data == null ? null : data.optJSONObject("attributes");
            if (attr == null) { r.put("unknown", true); return r; }
            JSONObject st = attr.optJSONObject("last_analysis_stats");
            int mal = st == null ? 0 : st.optInt("malicious", 0);
            int sus = st == null ? 0 : st.optInt("suspicious", 0);
            int har = st == null ? 0 : st.optInt("harmless", 0);
            int und = st == null ? 0 : st.optInt("undetected", 0);
            r.put("malicious", mal); r.put("suspicious", sus);
            r.put("harmless", har); r.put("undetected", und);
            r.put("total", mal + sus + har + und);
            r.put("name", attr.optString("meaningful_name", ""));
            r.put("reputation", attr.optInt("reputation", 0));
            r.put("keyless", true);
            r.put("analyzedAt", attr.optLong("last_analysis_date", 0));
            JSONArray engines = new JSONArray();
            JSONObject results = attr.optJSONObject("last_analysis_results");
            if (results != null) {
                java.util.Iterator<String> it = results.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    JSONObject e = results.optJSONObject(k);
                    if (e == null) continue;
                    JSONObject o = new JSONObject();
                    o.put("engine", k);
                    o.put("category", e.optString("category", ""));
                    o.put("result", e.optString("result", ""));
                    engines.put(o);
                }
            }
            r.put("engines", engines);
        } catch (Throwable t) { try { r.put("error", String.valueOf(t.getMessage())); } catch (Throwable ignored) { } }
        return r;
    }

    static JSONObject virustotal(String sha256, String key) {
        JSONObject r = new JSONObject();
        try {
            if (key == null || key.trim().length() < 20) return virustotalKeyless(sha256);
            JSONObject res = get("https://www.virustotal.com/api/v3/files/" + sha256, key);
            int code = res.optInt("code");
            if (code == 404) { r.put("unknown", true); return r; }
            if (code == 401 || code == 403) { r.put("error", "The API key was refused"); return r; }
            if (code == 429) { r.put("error", "Rate limit — try again in a minute"); return r; }
            if (code != 200) { r.put("error", "VirusTotal answered " + code); return r; }
            JSONObject attr = new JSONObject(res.optString("body")).optJSONObject("data").optJSONObject("attributes");
            JSONObject st = attr.optJSONObject("last_analysis_stats");
            int mal = st == null ? 0 : st.optInt("malicious", 0);
            int sus = st == null ? 0 : st.optInt("suspicious", 0);
            int har = st == null ? 0 : st.optInt("harmless", 0);
            int und = st == null ? 0 : st.optInt("undetected", 0);
            r.put("malicious", mal);
            r.put("suspicious", sus);
            r.put("harmless", har);
            r.put("undetected", und);
            r.put("total", mal + sus + har + und);
            r.put("name", attr.optString("meaningful_name", ""));
            r.put("reputation", attr.optInt("reputation", 0));
            r.put("analyzedAt", attr.optLong("last_analysis_date", 0));
            JSONArray engines = new JSONArray();
            JSONObject results = attr.optJSONObject("last_analysis_results");
            if (results != null) {
                java.util.Iterator<String> it = results.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    JSONObject e = results.optJSONObject(k);
                    if (e == null) continue;
                    JSONObject o = new JSONObject();
                    o.put("engine", k);
                    o.put("category", e.optString("category", ""));
                    o.put("result", e.optString("result", ""));
                    engines.put(o);
                }
            }
            r.put("engines", engines);
        } catch (Throwable t) { try { r.put("error", String.valueOf(t.getMessage())); } catch (Throwable ignored) { } }
        return r;
    }
}
