package com.packageme.installer;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Iterator;
import java.util.List;

/**
 * The debloater data: the Universal Android Debloater list joined with
 * what is actually on this device. Entries carry the removal category, the source list, the
 * description and the dependency notes, so the UI can warn properly before anything is removed.
 */
final class Debloat {

    /** MATCH_UNINSTALLED_PACKAGES: apps uninstalled for this user are still listed. */
    private static final int FLAGS = PackageManager.GET_UNINSTALLED_PACKAGES;

    private static JSONObject LIST;

    private Debloat() {
    }

    private static final String UAD_URL =
            "https://raw.githubusercontent.com/Universal-Debloater-Alliance/universal-android-debloater-next-generation/main/resources/assets/uad_lists.json";

    private static File cacheFile(Context c) { return new File(c.getFilesDir(), "uad.json"); }

    static synchronized void forget() { LIST = null; }

    static synchronized JSONObject table(Context c) {
        if (LIST != null) return LIST;
        InputStream in = null;
        try {
            /* a list refreshed from GitHub wins over the one shipped in the APK */
            File cached = cacheFile(c);
            in = cached.exists() && cached.length() > 1024 ? new FileInputStream(cached) : c.getAssets().open("uad.json");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[64 * 1024];
            int r;
            while ((r = in.read(buf)) > 0) bo.write(buf, 0, r);
            LIST = new JSONObject(new String(bo.toByteArray(), "UTF-8"));
        } catch (Throwable t) {
            Journal.add("debloat list failed: " + t);
            LIST = new JSONObject();
        } finally {
            if (in != null) try { in.close(); } catch (Throwable ignored) { }
        }
        return LIST;
    }

    /** Downloads the current UAD list and stores it compactly; returns the number of entries. */
    static int refresh(Context c) throws Exception {
        String raw = Net.getText(UAD_URL, 24 * 1024 * 1024);   // the list is ~1.6 MB of JSON
        JSONObject src = new JSONObject(raw);
        JSONObject out = new JSONObject();
        Iterator<String> it = src.keys();
        while (it.hasNext()) {
            String pkg = it.next();
            JSONObject v = src.optJSONObject(pkg);
            if (v == null) continue;
            String r = v.optString("removal", "").trim();
            if (r.isEmpty()) continue;
            String d = v.optString("description", "").trim();
            if (d.length() > 700) d = d.substring(0, 697).trim() + "…";
            JSONObject e = new JSONObject();
            e.put("r", r.substring(0, 1));
            e.put("l", v.optString("list", "Misc"));
            e.put("d", d);
            JSONArray dep = v.optJSONArray("dependencies");
            JSONArray need = v.optJSONArray("neededBy");
            if (dep != null && dep.length() > 0) e.put("dep", dep);
            if (need != null && need.length() > 0) e.put("need", need);
            out.put(pkg, e);
        }
        if (out.length() < 100) throw new Exception("The downloaded list looks incomplete");
        File f = cacheFile(c);
        FileOutputStream os = new FileOutputStream(f);
        try { os.write(out.toString().getBytes("UTF-8")); } finally { os.close(); }
        forget();
        Journal.add("debloat list refreshed: " + out.length() + " entries");
        return out.length();
    }

    /** Everything on this device that the debloat list knows about, installed or removed for the user. */
    static String json(Context c) throws Exception {
        JSONObject table = table(c);
        PackageManager pm = c.getPackageManager();
        List<PackageInfo> all = pm.getInstalledPackages(FLAGS);
        JSONArray arr = new JSONArray();
        for (PackageInfo pi : all) {
            ApplicationInfo ai = pi.applicationInfo;
            if (ai == null) continue;
            /* Every package on the device is listed, exactly like the Apps tab. Packages the debloat
               list has never heard of come through with empty r/l/d and are shown as "No data". */
            JSONObject e = table.optJSONObject(pi.packageName);
            JSONObject o = new JSONObject();
            o.put("pkg", pi.packageName);
            o.put("label", String.valueOf(ai.loadLabel(pm)));
            o.put("sys", (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0);
            boolean installed = Build.VERSION.SDK_INT >= 29
                    ? (ai.flags & ApplicationInfo.FLAG_INSTALLED) != 0
                    : ai.enabled;
            o.put("on", installed);
            o.put("r", e == null ? "" : e.optString("r"));
            o.put("l", e == null ? "" : e.optString("l"));
            o.put("d", e == null ? "" : e.optString("d"));
            if (e != null && e.has("dep")) o.put("dep", e.optJSONArray("dep"));
            if (e != null && e.has("need")) o.put("need", e.optJSONArray("need"));
            arr.put(o);
        }
        JSONObject ev = new JSONObject();
        ev.put("t", "debloat");
        ev.put("list", arr);
        return ev.toString();
    }
}
