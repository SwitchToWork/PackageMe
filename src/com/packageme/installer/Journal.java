package com.packageme.installer;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Small rolling text log, shown in Settings > Logs. */
final class Journal {
    private static File file;
    private static final long MAX = 256 * 1024;

    static synchronized void init(Context c) { file = new File(c.getFilesDir(), "install.log"); }

    static synchronized void add(String line) {
        try {
            if (file == null) return;
            if (file.length() > MAX) {
                String t = read();
                t = t.substring(t.length() / 2);
                FileOutputStream o = new FileOutputStream(file, false);
                o.write(t.getBytes("UTF-8")); o.close();
            }
            String ts = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date());
            FileOutputStream o = new FileOutputStream(file, true);
            o.write((ts + "  " + line + "\n").getBytes("UTF-8"));
            o.close();
        } catch (Throwable ignored) { }
    }

    /** The whole log plus a short header, for the "export" action. */
    static synchronized String dump(Context c) {
        StringBuilder b = new StringBuilder();
        b.append("PackageMe log\n");
        b.append("Device: ").append(android.os.Build.MANUFACTURER).append(" ").append(android.os.Build.MODEL).append("\n");
        b.append("Android ").append(android.os.Build.VERSION.RELEASE)
                .append(" (API ").append(android.os.Build.VERSION.SDK_INT).append(")\n");
        try { b.append("App: ").append(c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName).append("\n"); } catch (Throwable ignored) { }
        b.append("-----\n").append(read());
        return b.toString();
    }

    static synchronized String read() {
        try {
            if (file == null || !file.exists()) return "";
            java.io.FileInputStream in = new java.io.FileInputStream(file);
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            in.close();
            return b.toString("UTF-8");
        } catch (Throwable t) { return ""; }
    }

    static synchronized void clear() { try { if (file != null) file.delete(); } catch (Throwable ignored) { } }
}
