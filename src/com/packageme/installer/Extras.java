package com.packageme.installer;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** Sharing an installed app's APKs, backing them up, reading its permissions and the module state. */
final class Extras {

    private Extras() {
    }

    /** Every APK that makes up an installed package (base plus splits). */
    static List<File> apkFiles(Context c, String pkg) throws Exception {
        PackageManager pm = c.getPackageManager();
        PackageInfo pi = pm.getPackageInfo(pkg, 0);
        List<File> out = new ArrayList<File>();
        ApplicationInfo ai = pi.applicationInfo;
        if (ai == null) return out;
        if (ai.sourceDir != null) out.add(new File(ai.sourceDir));
        if (ai.splitSourceDirs != null) for (String s : ai.splitSourceDirs) if (s != null) out.add(new File(s));
        return out;
    }

    private static void copy(File from, File to) throws Exception {
        InputStream in = new FileInputStream(from);
        try {
            OutputStream os = new FileOutputStream(to);
            try {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            } finally {
                os.close();
            }
        } finally {
            in.close();
        }
    }

    /** Copies the APKs to the cache and returns an intent that shares them. */
    static Intent shareIntent(Context c, String pkg, String label) throws Exception {
        List<File> files = apkFiles(c, pkg);
        if (files.isEmpty()) throw new Exception("No APK found for this app");
        File dir = new File(c.getCacheDir(), "apks");
        if (!dir.exists() && !dir.mkdirs()) throw new Exception("Cannot create the share folder");
        ArrayList<Uri> uris = new ArrayList<Uri>();
        for (File f : files) {
            File dst = new File(dir, pkg + (f.getName().equals("base.apk") ? ".apk" : "-" + f.getName()));
            copy(f, dst);
            uris.add(ApkProvider.uriFor(dst.getName()));
        }
        Intent i;
        if (uris.size() == 1) {
            i = new Intent(Intent.ACTION_SEND);
            i.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        } else {
            i = new Intent(Intent.ACTION_SEND_MULTIPLE);
            i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        }
        i.setType("application/vnd.android.package-archive");
        i.putExtra(Intent.EXTRA_SUBJECT, (label == null || label.isEmpty() ? pkg : label) + ".apk");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    /** Writes the APKs into the app's external files folder and returns the folder path. */
    static String backup(Context c, String pkg) throws Exception {
        List<File> files = apkFiles(c, pkg);
        if (files.isEmpty()) throw new Exception("No APK found for this app");
        File base = c.getExternalFilesDir(null);
        if (base == null) base = new File(c.getFilesDir(), "backups");
        File dir = new File(base, "backups/" + pkg);
        if (!dir.exists() && !dir.mkdirs()) throw new Exception("Cannot create the backup folder");
        for (File f : files) {
            File dst = new File(dir, f.getName());
            if (dst.exists()) dst.delete();
            copy(f, dst);
        }
        return dir.getAbsolutePath();
    }

    /** Requested and granted permissions of a package. */
    static String permissions(Context c, String pkg) throws Exception {
        PackageManager pm = c.getPackageManager();
        PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS);
        JSONArray arr = new JSONArray();
        String[] req = pi.requestedPermissions;
        if (req != null) {
            for (String p : req) {
                if (p == null) continue;
                JSONObject o = new JSONObject();
                o.put("p", p);
                o.put("on", pm.checkPermission(p, pkg) == PackageManager.PERMISSION_GRANTED);
                arr.put(o);
            }
        }
        JSONObject out = new JSONObject();
        out.put("pkg", pkg);
        out.put("list", arr);
        return out.toString();
    }

    private static boolean installed(Context c, String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Whether the installer module / hook is active, and which manager could open it. */
    static String moduleState(Context c) throws Exception {
        JSONObject o = new JSONObject();
        o.put("lsposed", installed(c, "org.lsposed.manager") || installed(c, "de.robv.android.xposed.installer"));
        o.put("magisk", installed(c, "com.topjohnwu.magisk") || installed(c, "io.github.huskydg.magisk")
                || installed(c, "com.dergoogler.mmrl"));
        String hook = "";
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            hook = String.valueOf(sp.getMethod("get", String.class, String.class).invoke(null, "packageme.hook", ""));
        } catch (Throwable ignored) { }
        String mod = "";
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            mod = String.valueOf(sp.getMethod("get", String.class, String.class).invoke(null, "packageme.module", ""));
        } catch (Throwable ignored) { }
        o.put("hook", hook);
        o.put("module", mod);
        o.put("active", "1".equals(hook) || "1".equals(mod));
        o.put("sdk", Build.VERSION.SDK_INT);
        return o.toString();
    }

    /** Opens LSPosed (or Vector) so the freshly installed module can be enabled and scoped. */
    static boolean openLsposed(Context c) {
        String[] managers = {"org.lsposed.manager", "org.lsposed.manager.debug", "io.github.vvb2060.vector",
                "com.vector.module", "de.robv.android.xposed.installer"};
        for (String m : managers) {
            try {
                Intent i = c.getPackageManager().getLaunchIntentForPackage(m);
                if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i); return true; }
            } catch (Throwable ignored) { }
        }
        return false;
    }

    /** The secret codes the managers answer to; a privileged broadcast opens them without a launcher. */
    static String lsposedSecretCommand() {
        String action = Build.VERSION.SDK_INT >= 29
                ? "android.telephony.action.SECRET_CODE" : "android.provider.Telephony.SECRET_CODE";
        return "am broadcast -a " + action + " -d android_secret_code://5776733 ; "
                + "am broadcast -a " + action + " -d android_secret_code://832867";
    }

    /** Opens whichever module manager is installed. */
    static boolean openModuleManager(Context c) {
        String[] targets = {"org.lsposed.manager", "de.robv.android.xposed.installer",
                "com.topjohnwu.magisk", "io.github.huskydg.magisk", "com.dergoogler.mmrl"};
        for (String t : targets) {
            try {
                Intent i = c.getPackageManager().getLaunchIntentForPackage(t);
                if (i != null) {
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    c.startActivity(i);
                    return true;
                }
            } catch (Throwable ignored) { }
        }
        return false;
    }
}
