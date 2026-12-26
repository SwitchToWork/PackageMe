package com.packageme.installer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Downloads a package from an https link. Used only when the user switched network access on. */
final class Net {
    /* a browser identity: Telegram and some CDNs serve a cut-down page to anything else, without the preview
       tags the Hall of Fame reads. This is why the pictures looked unavailable when they were public. */
    static final String BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36";
    interface Cb { void progress(int pct, long done, long total); }

    static final class Cancel { volatile boolean on; }

    private static final long MAX = 4L * 1024 * 1024 * 1024;

    static File download(File dir, String link, Cb cb, Cancel cancel) throws Exception {
        String u = link.trim();
        HttpURLConnection c;
        int hops = 0;
        while (true) {
            URL url = new URL(u);
            if (!"https".equalsIgnoreCase(url.getProtocol())) throw new IOException("Only https links are allowed");
            c = (HttpURLConnection) url.openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setRequestProperty("User-Agent", "InstallerXOne/1.0");
            int code = c.getResponseCode();
            if (code >= 300 && code < 400) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null || ++hops > 5) throw new IOException("Too many redirects");
                u = new URL(url, loc).toString();
                continue;
            }
            if (code != 200) { c.disconnect(); throw new IOException("Server answered " + code); }
            break;
        }
        String name = null;
        String cd = c.getHeaderField("Content-Disposition");
        if (cd != null) {
            Matcher m = Pattern.compile("filename\\*?=(?:UTF-8'')?\"?([^\";]+)\"?", Pattern.CASE_INSENSITIVE).matcher(cd);
            if (m.find()) name = URLDecoder.decode(m.group(1), "UTF-8");
        }
        if (name == null || name.length() == 0) {
            String path = new URL(u).getPath();
            name = path.substring(path.lastIndexOf('/') + 1);
            try { name = URLDecoder.decode(name, "UTF-8"); } catch (Throwable ignored) { }
        }
        name = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (name.length() == 0) name = "download";
        if (name.indexOf('.') < 0) name = name + ".apk";
        File out = new File(dir, name);
        long total = c.getContentLengthLong();
        if (total > MAX) throw new IOException("File is too large");
        InputStream in = c.getInputStream();
        OutputStream os = new FileOutputStream(out);
        try {
            byte[] buf = new byte[64 * 1024]; int n; long done = 0; int last = -1;
            while ((n = in.read(buf)) > 0) {
                if (cancel != null && cancel.on) throw new IOException("Cancelled");
                os.write(buf, 0, n); done += n;
                if (done > MAX) throw new IOException("File is too large");
                int pct = total > 0 ? (int) (100L * done / total) : -1;
                if (cb != null && pct != last) { last = pct; cb.progress(pct, done, total); }
            }
        } finally { try { in.close(); } catch (Throwable ignored) { } os.close(); c.disconnect(); }
        return out;
    }

    /** GET a small JSON document. Only the GitHub API host is allowed (used by the update checker). */
    static String getText(String link) throws Exception {
        return getText(link, 1024 * 1024);
    }

    /** Same, but with a size cap the caller chooses (the debloat list is over a megabyte). */
    static String getText(String link, int maxBytes) throws Exception {
        URL url = new URL(link);
        if (!"https".equalsIgnoreCase(url.getProtocol()) || !("api.github.com".equalsIgnoreCase(url.getHost())
                || "raw.githubusercontent.com".equalsIgnoreCase(url.getHost())
                || "github.com".equalsIgnoreCase(url.getHost())
                || "www.github.com".equalsIgnoreCase(url.getHost())
                || "t.me".equalsIgnoreCase(url.getHost())
                || "ntfy.sh".equalsIgnoreCase(url.getHost())
                || "telegram.me".equalsIgnoreCase(url.getHost())))
            throw new IOException("Host not allowed");
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", BROWSER_UA);
        c.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
        c.setRequestProperty("Accept", url.getHost().startsWith("api.")
                ? "application/vnd.github+json" : "text/html,application/xhtml+xml,*/*");
        int code = c.getResponseCode();
        if (code != 200) { c.disconnect(); throw new IOException("Server answered " + code); }
        InputStream in = c.getInputStream();
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int n;
        try { while ((n = in.read(buf)) > 0) { b.write(buf, 0, n); if (b.size() > maxBytes) throw new IOException("Answer too large (" + b.size() / 1024 + " KB)"); } }
        finally { in.close(); c.disconnect(); }
        return b.toString("UTF-8");
    }
}
