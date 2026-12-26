package com.packageme.installer;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reads what the user handed us: .apk, .apks, .apkm, .xapk, or a .zip holding any of those.
 * Everything is unpacked into the app cache and grouped by package name, so one archive can
 * hold several apps (batch install) and one app can hold many split APKs.
 */
final class Pkg {

    static final class Apk {
        String name; File file; long size; boolean selected = true; String reason = "";
    }

    static final class Obb { File file; String rel; }

    static final class Group {
        String pkg, label = "", versionName = "", icon = "", sharedUid = "", source = "";
        long versionCode; int minSdk, targetSdk;
        boolean debuggable;
        List<String> perms = new ArrayList<String>();
        List<String> sigs = new ArrayList<String>();
        final List<Apk> apks = new ArrayList<Apk>();
        final List<Obb> obbs = new ArrayList<Obb>();
        File dir;
        boolean module; String moduleId = "", moduleAuthor = "", moduleDesc = ""; File moduleZip;
        boolean xposed; String xposedDesc = "", xposedMin = "";   // an LSPosed / Xposed module
    }

    private static int counter = 0;

    // ------------------------------------------------------------------ workspace
    static File workDir(Context c) {
        File d = new File(c.getCacheDir(), "in");
        d.mkdirs();
        return d;
    }

    static synchronized File newSlot(Context c) {
        File d = new File(workDir(c), System.currentTimeMillis() + "_" + (counter++));
        d.mkdirs();
        return d;
    }

    /** Remove stale slots (older than a day). */
    static void sweep(Context c) {
        try {
            File[] fs = workDir(c).listFiles();
            if (fs == null) return;
            long limit = System.currentTimeMillis() - 24L * 3600 * 1000;
            for (File f : fs) if (f.lastModified() < limit) deleteTree(f);
        } catch (Throwable ignored) { }
    }

    static void deleteTree(File f) {
        try {
            File[] k = f.listFiles();
            if (k != null) for (File x : k) deleteTree(x);
            f.delete();
        } catch (Throwable ignored) { }
    }

    /** The slot directory (direct child of the work dir) a cached file belongs to. */
    static File slotOf(Context c, File f) {
        try {
            File root = workDir(c).getCanonicalFile();
            File cur = f.getCanonicalFile();
            while (cur != null && !root.equals(cur.getParentFile())) cur = cur.getParentFile();
            return cur;
        } catch (Throwable t) { return null; }
    }

    static boolean insideCache(Context c, File f) {
        try {
            String root = workDir(c).getCanonicalPath() + File.separator;
            return f.getCanonicalPath().startsWith(root);
        } catch (Throwable t) { return false; }
    }

    // ------------------------------------------------------------------ analysis
    /** inputs: files already copied into one slot directory. */
    /** True when the file is a zip that carries an AndroidManifest.xml, i.e. an APK whatever it is called. */
    private static boolean hasManifest(File f) {
        java.util.zip.ZipFile z = null;
        try {
            z = new java.util.zip.ZipFile(f);
            return z.getEntry("AndroidManifest.xml") != null;
        } catch (Throwable t) {
            return false;
        } finally {
            if (z != null) try { z.close(); } catch (Throwable ignored) { }
        }
    }

    static List<Group> analyze(Context c, List<File> inputs, File slot) throws Exception {
        PackageManager pm = c.getPackageManager();
        LinkedHashMap<String, Group> groups = new LinkedHashMap<String, Group>();
        List<Obb> looseObbs = new ArrayList<Obb>();
        String xapkPkg = null;

        for (File in : inputs) {
            String n = in.getName().toLowerCase(Locale.ROOT);
            Group mod = readModule(in, slot);
            if (mod != null) { groups.put("module:" + mod.moduleId, mod); continue; }
            List<File> apks = new ArrayList<File>();
            if ((n.endsWith(".apk") || hasManifest(in)) && !looksLikeBundle(in)) {
                apks.add(in);
            } else {
                File out = new File(slot, "x" + (counter++));
                out.mkdirs();
                try {
                    xapkPkg = extract(in, out, apks, looseObbs, xapkPkg);
                } catch (Throwable t) {
                    /* zstd or another packing the platform cannot unzip: say so instead of failing the lot */
                    Journal.add("extract failed for " + in.getName() + ": " + t);
                    throw new Exception("This archive is packed with a compression Android cannot unpack ("
                            + t.getMessage() + "). If it is a root module, flash it through your root manager.");
                }
                if (apks.isEmpty() && n.endsWith(".apk")) apks.add(in);
            }
            List<File> orphans = new ArrayList<File>();
            Group last = null;
            for (File a : apks) {
                PackageInfo pi = archiveInfo(pm, a.getAbsolutePath());
                if (pi == null || pi.packageName == null) { orphans.add(a); continue; }
                Group g = groups.get(pi.packageName);
                boolean isSplit = isSplitName(a.getName());
                if (g == null) {
                    g = new Group(); g.pkg = pi.packageName; g.dir = slot;
                    g.source = in.getName();
                    groups.put(pi.packageName, g);
                }
                last = g;
                Apk k = new Apk(); k.name = a.getName(); k.file = a; k.size = a.length();
                g.apks.add(k);
                // Metadata comes from the base APK (not a config split).
                if (!isSplit || g.label.length() == 0) {
                    fill(pm, g, pi, a);
                    try {
                        if (isXposedModule(a, pi)) {
                            g.xposed = true;
                            String[] xi = xposedInfo(a, pi);
                            g.xposedDesc = xi[0];
                            g.xposedMin = xi[1];
                        }
                    } catch (Throwable ignored) { }
                }
            }
            if (!orphans.isEmpty()) {
                Group target = last;
                if (target == null && groups.size() == 1) target = groups.values().iterator().next();
                if (target != null) {
                    for (File a : orphans) {
                        Apk k = new Apk(); k.name = a.getName(); k.file = a; k.size = a.length();
                        target.apks.add(k);
                    }
                }
            }
        }

        // OBB files from XAPK archives belong to the app that ships them.
        if (!looseObbs.isEmpty() && !groups.isEmpty()) {
            Group g = (xapkPkg != null && groups.containsKey(xapkPkg)) ? groups.get(xapkPkg) : groups.values().iterator().next();
            for (Obb o : looseObbs) {
                if (o.rel == null) o.rel = "Android/obb/" + g.pkg + "/" + o.file.getName();
                g.obbs.add(o);
            }
        }

        List<Group> res = new ArrayList<Group>(groups.values());
        for (Group g : res) autoSelect(g);
        return res;
    }

    /** A Magisk / KernelSU / APatch module is a zip with module.prop at its root. */
    /**
     * Reads module.prop without java.util.zip when it can, because modern zips are often compressed with
     * zstd (method 95) and the platform's ZipFile refuses to open those at all. The root manager can flash
     * such a zip perfectly well, so the file must still be recognised as a module.
     */
    private static Group readModule(File f, File slot) {
        String txt = null;
        try {
            ZipFile z = new ZipFile(f);
            try {
                ZipEntry e = z.getEntry("module.prop");
                if (e != null) txt = readAll(z.getInputStream(e));
            } finally { z.close(); }
        } catch (Throwable ignored) {
            /* zstd or otherwise unreadable to the platform: fall back to scanning the bytes */
        }
        if (txt == null) txt = findEntry(f, "module.prop");
        if (txt == null && !looksLikeModuleZip(f)) return null;
        Group g = new Group();
        g.module = true; g.moduleZip = f; g.dir = slot; g.source = f.getName();
        if (txt != null) {
            for (String line : txt.split("\n")) {
                int i = line.indexOf('=');
                if (i < 1) continue;
                String k = line.substring(0, i).trim(), v = line.substring(i + 1).trim();
                if ("id".equals(k)) g.moduleId = v;
                else if ("name".equals(k)) g.label = v;
                else if ("version".equals(k)) g.versionName = v;
                else if ("versionCode".equals(k)) { try { g.versionCode = Long.parseLong(v); } catch (Throwable ignored) { } }
                else if ("author".equals(k)) g.moduleAuthor = v;
                else if ("description".equals(k)) g.moduleDesc = v;
            }
        }
        if (g.moduleId.length() == 0) {
            String n = f.getName();
            int dot = n.lastIndexOf('.');
            g.moduleId = dot > 0 ? n.substring(0, dot) : n;
        }
        g.pkg = g.moduleId;
        if (g.label.length() == 0) g.label = g.moduleId;
        if (g.moduleDesc.length() == 0) g.moduleDesc = "Read by the root manager";
        Apk a = new Apk(); a.name = f.getName(); a.file = f; a.size = f.length(); g.apks.add(a);
        return g;
    }

    /** True when the file carries the bytes "module.prop", i.e. it is a module zip whatever its packing. */
    private static boolean looksLikeModuleZip(File f) {
        try {
            if (!f.getName().toLowerCase(Locale.ROOT).endsWith(".zip")) return false;
            byte[] needle = "module.prop".getBytes("UTF-8");
            java.io.RandomAccessFile r = new java.io.RandomAccessFile(f, "r");
            try {
                byte[] buf = new byte[256 * 1024];
                long pos = 0;
                int keep = needle.length - 1;
                while (pos < r.length()) {
                    int n = r.read(buf, keep, buf.length - keep);
                    if (n <= 0) break;
                    for (int i = keep; i < keep + n; i++) {
                        boolean hit = true;
                        for (int k = 0; k < needle.length; k++) {
                            if (buf[i - keep + k] != needle[k]) { hit = false; break; }
                        }
                        if (hit) return true;
                    }
                    byte[] tail = new byte[keep];
                    System.arraycopy(buf, buf.length - keep, tail, 0, keep);
                    System.arraycopy(tail, 0, buf, 0, keep);
                    pos += n;
                }
            } finally { r.close(); }
        } catch (Throwable ignored) { }
        return false;
    }

    /** Pulls one entry out of a zip by walking the local headers — works with zstd-packed archives. */
    private static String findEntry(File f, String name) {
        byte[] needle;
        try { needle = name.getBytes("UTF-8"); } catch (Exception e) { return null; }
        try {
            byte[] all = new byte[(int) Math.min(f.length(), 96L * 1024 * 1024)];
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            try {
                int got = 0;
                while (got < all.length) {
                    int n = in.read(all, got, all.length - got);
                    if (n <= 0) break;
                    got += n;
                }
                if (got < all.length) {
                    byte[] cut = new byte[got];
                    System.arraycopy(all, 0, cut, 0, got);
                    all = cut;
                }
            } finally { in.close(); }

            for (int i = 0; i + 30 + needle.length <= all.length; i++) {
                if (all[i] != 0x50 || all[i + 1] != 0x4b || all[i + 2] != 0x03 || all[i + 3] != 0x04) continue;
                int method = (all[i + 8] & 0xFF) | ((all[i + 9] & 0xFF) << 8);
                long csize = (all[i + 18] & 0xFF) | ((all[i + 19] & 0xFF) << 8) | ((all[i + 20] & 0xFF) << 16) | ((long) (all[i + 21] & 0xFF) << 24);
                int nlen = (all[i + 26] & 0xFF) | ((all[i + 27] & 0xFF) << 8);
                int xlen = (all[i + 28] & 0xFF) | ((all[i + 29] & 0xFF) << 8);
                if (nlen != needle.length) continue;
                boolean same = true;
                for (int k = 0; k < nlen; k++) if (all[i + 30 + k] != needle[k]) { same = false; break; }
                if (!same) continue;
                int data = i + 30 + nlen + xlen;
                if (csize <= 0 || data + csize > all.length) return null;
                if (method == 0) return new String(all, data, (int) csize, "UTF-8");
                if (method == 8) {
                    java.util.zip.Inflater inf = new java.util.zip.Inflater();
                    try {
                        inf.setInput(all, data, (int) csize);
                        byte[] out = new byte[64 * 1024];
                        int n = inf.inflate(out);
                        return n <= 0 ? null : new String(out, 0, n, "UTF-8");
                    } finally { inf.end(); }
                }
                return null;
            }
        } catch (Throwable ignored) { }
        return null;
    }



    private static boolean looksLikeBundle(File f) {
        try {
            ZipFile z = new ZipFile(f);
            try {
                if (z.getEntry("AndroidManifest.xml") != null) return false;
                Enumeration<? extends ZipEntry> e = z.entries();
                while (e.hasMoreElements()) {
                    String nm = e.nextElement().getName().toLowerCase(Locale.ROOT);
                    if (nm.endsWith(".apk")) return true;
                }
            } finally { z.close(); }
        } catch (Throwable ignored) { }
        return false;
    }

    /** Unpacks every .apk (and any .obb) in an archive. Returns the package name from manifest.json, if any. */
    private static String extract(File archive, File outDir, List<File> apks, List<Obb> obbs, String pkgHint) throws Exception {
        String pkg = pkgHint;
        ZipFile z = new ZipFile(archive);
        try {
            ZipEntry mf = z.getEntry("manifest.json");
            if (mf != null) {
                try {
                    JSONObject m = new JSONObject(readAll(z.getInputStream(mf)));
                    String p = m.optString("package_name", "");
                    if (p.length() > 0) pkg = p;
                } catch (Throwable ignored) { }
            }
            Enumeration<? extends ZipEntry> en = z.entries();
            int idx = 0;
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                String full = e.getName();
                if (full.startsWith("__MACOSX") || full.contains("..")) continue;
                String lower = full.toLowerCase(Locale.ROOT);
                String base = full.substring(full.lastIndexOf('/') + 1);
                if (base.length() == 0) continue;
                if (lower.endsWith(".apk")) {
                    File f = uniqueFile(outDir, base, idx++);
                    copyEntry(z, e, f);
                    apks.add(f);
                } else if (lower.endsWith(".obb")) {
                    File f = uniqueFile(outDir, base, idx++);
                    copyEntry(z, e, f);
                    Obb o = new Obb(); o.file = f;
                    int a = full.indexOf("Android/obb/");
                    o.rel = a >= 0 ? full.substring(a) : null;
                    obbs.add(o);
                }
            }
        } finally { z.close(); }
        Collections.sort(apks, new java.util.Comparator<File>() {
            public int compare(File a, File b) {
                boolean sa = isSplitName(a.getName()), sb = isSplitName(b.getName());
                if (sa != sb) return sa ? 1 : -1;
                return a.getName().compareTo(b.getName());
            }
        });
        return pkg;
    }

    private static File uniqueFile(File dir, String base, int idx) {
        String safe = base.replaceAll("[^A-Za-z0-9._-]", "_");
        File f = new File(dir, safe);
        if (f.exists()) f = new File(dir, idx + "_" + safe);
        return f;
    }

    private static void copyEntry(ZipFile z, ZipEntry e, File to) throws Exception {
        InputStream in = z.getInputStream(e);
        OutputStream out = new FileOutputStream(to);
        try {
            byte[] b = new byte[64 * 1024]; int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
        } finally { try { in.close(); } catch (Throwable ignored) { } out.close(); }
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[4096]; int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return b.toString("UTF-8");
    }

    static boolean isSplitName(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.startsWith("split_") || n.startsWith("config.") || n.contains(".config.") || n.startsWith("split-");
    }

    // ------------------------------------------------------------------ package info
    @SuppressWarnings("deprecation")
    /** True when the APK carries the markers of an Xposed / LSPosed module. */
    static boolean isXposedModule(File apk, PackageInfo pi) {
        try {
            java.util.zip.ZipFile z = new java.util.zip.ZipFile(apk);
            try {
                if (z.getEntry("META-INF/xposed/module.prop") != null) return true;
                if (z.getEntry("assets/xposed_init") != null) return true;
            } finally { z.close(); }
        } catch (Throwable ignored) { }
        try {
            android.os.Bundle m = pi == null || pi.applicationInfo == null ? null : pi.applicationInfo.metaData;
            if (m != null) {
                if (m.containsKey("xposedmodule")) return true;
                if (m.containsKey("xposedminversion")) return true;
                if (m.containsKey("xposeddescription")) return true;
            }
        } catch (Throwable ignored) { }
        return false;
    }

    /** The description / minimum API an Xposed module declares, when it declares any. */
    static String[] xposedInfo(File apk, PackageInfo pi) {
        String desc = "", min = "";
        try {
            android.os.Bundle m = pi == null || pi.applicationInfo == null ? null : pi.applicationInfo.metaData;
            if (m != null) {
                Object d = m.get("xposeddescription");
                Object v = m.get("xposedminversion");
                if (d != null) desc = String.valueOf(d);
                if (v != null) min = String.valueOf(v);
            }
        } catch (Throwable ignored) { }
        try {
            java.util.zip.ZipFile z = new java.util.zip.ZipFile(apk);
            try {
                java.util.zip.ZipEntry e = z.getEntry("META-INF/xposed/module.prop");
                if (e != null) {
                    java.util.Properties pr = new java.util.Properties();
                    java.io.InputStream in = z.getInputStream(e);
                    try { pr.load(in); } finally { in.close(); }
                    if (desc.length() == 0) desc = pr.getProperty("description", "");
                    if (min.length() == 0) min = pr.getProperty("minApiVersion", pr.getProperty("minApi", ""));
                }
            } finally { z.close(); }
        } catch (Throwable ignored) { }
        return new String[]{ desc == null ? "" : desc, min == null ? "" : min };
    }

    static PackageInfo archiveInfo(PackageManager pm, String path) {
        int flags = PackageManager.GET_PERMISSIONS | PackageManager.GET_META_DATA;
        flags |= Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        try {
            PackageInfo pi = pm.getPackageArchiveInfo(path, flags);
            if (pi == null) pi = pm.getPackageArchiveInfo(path, 0);
            return pi;
        } catch (Throwable t) { return null; }
    }

    @SuppressWarnings("deprecation")
    static List<String> sigs(PackageInfo pi) {
        TreeSet<String> out = new TreeSet<String>();
        try {
            Signature[] ss = null;
            if (Build.VERSION.SDK_INT >= 28 && pi.signingInfo != null) {
                ss = pi.signingInfo.hasMultipleSigners() ? pi.signingInfo.getApkContentsSigners() : pi.signingInfo.getSigningCertificateHistory();
            } else if (pi.signatures != null) ss = pi.signatures;
            if (ss != null) {
                for (Signature s : ss) {
                    MessageDigest md = MessageDigest.getInstance("SHA-256");
                    byte[] d = md.digest(s.toByteArray());
                    StringBuilder sb = new StringBuilder();
                    for (byte b : d) sb.append(String.format("%02x", b));
                    out.add(sb.toString());
                }
            }
        } catch (Throwable ignored) { }
        return new ArrayList<String>(out);
    }

    @SuppressWarnings("deprecation")
    private static void fill(PackageManager pm, Group g, PackageInfo pi, File apk) {
        try {
            ApplicationInfo ai = pi.applicationInfo;
            if (ai != null) {
                ai.sourceDir = apk.getAbsolutePath();
                ai.publicSourceDir = apk.getAbsolutePath();
                g.label = String.valueOf(ai.loadLabel(pm));
                g.icon = iconData(ai.loadIcon(pm), 96);
                g.minSdk = Build.VERSION.SDK_INT >= 24 ? ai.minSdkVersion : 0;
                g.targetSdk = ai.targetSdkVersion;
                g.debuggable = (ai.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
            }
            g.versionName = pi.versionName == null ? "" : pi.versionName;
            g.versionCode = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
            g.sharedUid = pi.sharedUserId == null ? "" : pi.sharedUserId;
            g.perms.clear();
            if (pi.requestedPermissions != null) g.perms.addAll(Arrays.asList(pi.requestedPermissions));
            g.sigs = sigs(pi);
            if (g.label.length() == 0) g.label = g.pkg;
        } catch (Throwable ignored) { }
    }

    static String iconData(Drawable d, int px) {
        try {
            if (d == null) return "";
            Bitmap bm;
            if (d instanceof BitmapDrawable && ((BitmapDrawable) d).getBitmap() != null) {
                bm = Bitmap.createScaledBitmap(((BitmapDrawable) d).getBitmap(), px, px, true);
            } else {
                bm = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(bm);
                d.setBounds(0, 0, px, px);
                d.draw(cv);
            }
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            bm.compress(Bitmap.CompressFormat.PNG, 90, o);
            return "data:image/png;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP);
        } catch (Throwable t) { return ""; }
    }

    // ------------------------------------------------------------------ split selection
    /** Keep only the splits this device can use: its ABI, nearest screen density and its languages. */
    static void autoSelect(Group g) {
        List<String> abis = new ArrayList<String>();
        for (String a : Build.SUPPORTED_ABIS) abis.add(a.toLowerCase(Locale.ROOT).replace('-', '_'));
        boolean abiSplitFound = false, matchedAbi = false;
        for (Apk a : g.apks) {
            String ab = abiOf(a.name);
            if (ab != null) { abiSplitFound = true; if (abis.contains(ab)) matchedAbi = true; }
        }
        String[] dens = {"ldpi", "mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"};
        int[] dv = {120, 160, 240, 320, 480, 640};
        int dpi = android.content.res.Resources.getSystem().getDisplayMetrics().densityDpi;
        int best = 0, bd = Integer.MAX_VALUE;
        for (int i = 0; i < dv.length; i++) { int d = Math.abs(dv[i] - dpi); if (d < bd) { bd = d; best = i; } }
        String wantDen = dens[best];
        boolean anyDen = false, denMatch = false;
        for (Apk a : g.apks) { String d = denOf(a.name, dens); if (d != null) { anyDen = true; if (d.equals(wantDen)) denMatch = true; } }
        String lang = Locale.getDefault().getLanguage().toLowerCase(Locale.ROOT);
        for (Apk a : g.apks) {
            a.selected = true; a.reason = "";
            if (!isSplitName(a.name)) continue;
            String ab = abiOf(a.name);
            if (ab != null && abiSplitFound && matchedAbi) {
                // Only the best ABI is needed: the first of the device's preference list that exists.
                String pick = null;
                for (String x : abis) { for (Apk b : g.apks) if (x.equals(abiOf(b.name))) { pick = x; break; } if (pick != null) break; }
                if (pick != null && !pick.equals(ab)) { a.selected = false; a.reason = "other CPU"; }
                continue;
            }
            String d = denOf(a.name, dens);
            if (d != null && anyDen && denMatch && !d.equals(wantDen)) { a.selected = false; a.reason = "other screen density"; continue; }
            String lg = langOf(a.name);
            if (lg != null && !lg.equals(lang) && !lg.equals("en")) { a.selected = false; a.reason = "other language"; }
        }
    }

    private static String abiOf(String name) {
        String n = name.toLowerCase(Locale.ROOT).replace('-', '_');
        String[] k = {"arm64_v8a", "armeabi_v7a", "armeabi", "x86_64", "x86", "mips64", "mips"};
        for (String s : k) if (n.endsWith("." + s + ".apk") || n.endsWith("_" + s + ".apk")) return s;
        return null;
    }

    private static String denOf(String name, String[] dens) {
        String n = name.toLowerCase(Locale.ROOT);
        for (String d : dens) if (n.endsWith("." + d + ".apk") || n.endsWith("_" + d + ".apk")) return d;
        return null;
    }

    private static String langOf(String name) {
        String n = name.toLowerCase(Locale.ROOT).replace(".apk", "");
        int i = Math.max(n.lastIndexOf('.'), n.lastIndexOf('_'));
        if (i < 0) return null;
        String t = n.substring(i + 1);
        if (t.length() == 2 && t.matches("[a-z]{2}") && (n.startsWith("config.") || n.startsWith("split_config.") || n.contains("config." + t))) return t;
        return null;
    }

    // ------------------------------------------------------------------ JSON for the UI
    static JSONObject toJson(Context c, Group g) throws Exception {
        PackageManager pm = c.getPackageManager();
        JSONObject o = new JSONObject();
        o.put("pkg", g.pkg); o.put("label", g.label);
        o.put("versionName", g.versionName); o.put("versionCode", g.versionCode);
        o.put("minSdk", g.minSdk); o.put("targetSdk", g.targetSdk);
        o.put("icon", g.icon); o.put("sharedUid", g.sharedUid); o.put("debuggable", g.debuggable);
        o.put("source", g.source);
        if (g.xposed) {
            JSONObject x = new JSONObject();
            x.put("desc", g.xposedDesc);
            x.put("min", g.xposedMin);
            o.put("xposed", x);
        }
        if (g.module) {
            JSONObject m = new JSONObject();
            m.put("id", g.moduleId); m.put("author", g.moduleAuthor); m.put("desc", g.moduleDesc);
            o.put("module", m);
        }
        JSONArray perms = new JSONArray();
        for (String p : g.perms) perms.put(p);
        o.put("perms", perms);
        JSONArray sg = new JSONArray();
        for (String s : g.sigs) sg.put(s);
        o.put("sigs", sg);

        long total = 0;
        JSONArray apks = new JSONArray();
        for (Apk a : g.apks) {
            JSONObject j = new JSONObject();
            j.put("name", a.name); j.put("size", a.size); j.put("sel", a.selected);
            j.put("path", a.file.getAbsolutePath()); j.put("reason", a.reason);
            j.put("split", isSplitName(a.name));
            apks.put(j);
            if (a.selected) total += a.size;
        }
        o.put("apks", apks); o.put("size", total);
        JSONArray obbs = new JSONArray();
        for (Obb b : g.obbs) {
            JSONObject j = new JSONObject();
            j.put("path", b.file.getAbsolutePath()); j.put("rel", b.rel); j.put("size", b.file.length());
            obbs.put(j);
        }
        o.put("obbs", obbs);

        // What is already installed?
        JSONObject inst = null;
        String kind = "install";
        if (!g.module) try {
            int fl = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
            PackageInfo cur = pm.getPackageInfo(g.pkg, fl);
            inst = new JSONObject();
            long cv = Build.VERSION.SDK_INT >= 28 ? cur.getLongVersionCode() : cur.versionCode;
            inst.put("versionName", cur.versionName == null ? "" : cur.versionName);
            inst.put("versionCode", cv);
            List<String> cs = sigs(cur);
            String m = "unknown";
            if (!cs.isEmpty() && !g.sigs.isEmpty()) {
                m = "mismatch";
                for (String s : g.sigs) if (cs.contains(s)) { m = "match"; break; }
            }
            inst.put("sig", m);
            inst.put("system", (cur.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0);
            kind = g.versionCode > cv ? "update" : (g.versionCode < cv ? "downgrade" : "reinstall");
        } catch (PackageManager.NameNotFoundException ignored) { }
        o.put("installed", inst == null ? JSONObject.NULL : inst);
        o.put("kind", kind);
        return o;
    }
}
