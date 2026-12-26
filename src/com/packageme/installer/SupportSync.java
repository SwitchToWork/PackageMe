package com.packageme.installer;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Dev Support over the same public channel the Hall of Fame uses.
 *
 * Each message is its own entry on the topic (never a rewritten list), so two people can write at the same time
 * without overwriting each other. A reply is an entry that carries the id of the message it answers, which is how
 * the thread is rebuilt on both sides.
 */
final class SupportSync {

    private static final String BASE = "https://ntfy.sh/";
    private static final String TOPIC = "packageme_support_6c1f9a72b4";

    static void send(String json) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + TOPIC).openConnection();
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setDoInput(true);
        c.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
        c.setRequestProperty("User-Agent", Net.BROWSER_UA);
        c.setRequestProperty("Cache-Control", "no-cache");
        byte[] body = json.getBytes("UTF-8");
        c.setFixedLengthStreamingMode(body.length);
        OutputStream out = c.getOutputStream();
        try { out.write(body); out.flush(); } finally { out.close(); }
        int code = c.getResponseCode();
        /* read the answer: an unfinished request is what makes some servers drop the message */
        if (code >= 200 && code < 300) {
            try {
                InputStream in = c.getInputStream();
                byte[] buf = new byte[4096];
                while (in.read(buf) > 0) { }
                in.close();
            } catch (Throwable ignored) { }
        } else {
            String why = "";
            try {
                InputStream in = c.getErrorStream();
                if (in != null) { byte[] buf = new byte[2048]; int n = in.read(buf); if (n > 0) why = new String(buf, 0, n, "UTF-8"); in.close(); }
            } catch (Throwable ignored) { }
            c.disconnect();
            throw new Exception("Server answered " + code + (why.length() > 0 ? ": " + why.trim() : ""));
        }
        c.disconnect();
    }

    /** Every entry since the beginning of the cache, oldest first, as a JSON array. */
    static String fetch() throws Exception {
        String raw = "";
        try { raw = once("/json?poll=1&since=12h"); } catch (Throwable ignored) { }
        if (raw.length() == 0) { try { raw = once("/json?poll=1&since=all"); } catch (Throwable ignored) { } }
        StringBuilder out = new StringBuilder("[");
        boolean first = true;
        for (String line : raw.split("\n")) {
            String t = line.trim();
            if (!t.startsWith("{")) continue;
            if (!first) out.append(',');
            out.append(t);
            first = false;
        }
        out.append(']');
        return out.toString();
    }

    private static String once(String path) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + TOPIC + path).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", Net.BROWSER_UA);
        int code = c.getResponseCode();
        if (code != 200) { c.disconnect(); throw new Exception("Server answered " + code); }
        InputStream in = c.getInputStream();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try {
            byte[] buf = new byte[64 * 1024]; int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        } finally { in.close(); c.disconnect(); }
        return b.toString("UTF-8");
    }
}
