package com.packageme.installer;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.content.IntentSender;
import android.content.pm.PackageInstaller;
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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/** The install / uninstall engine. One code path for Root and Shizuku (pm), one for the system PackageInstaller. */
final class Installer {

    static final String ACTION_RESULT = "com.packageme.installer.RESULT";
    private static final Pattern PKG = Pattern.compile("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$");
    private static final AtomicInteger IDS = new AtomicInteger(1000);

    // ------------------------------------------------------------------ options
    static final class Opts {
        String mode = "auto";          // auto | root | shizuku | system
        boolean replace = true;        // -r
        boolean downgrade = false;     // -d
        boolean testOnly = false;      // -t
        boolean grantAll = false;      // -g
        boolean allUsers = false;      // --user all
        int userId = 0;
        boolean bypassTarget = false;  // --bypass-low-target-sdk-block
        boolean skipVerify = true;     // --skip-verification: the scan reads the whole package again
        String installer = "";         // -i <package>, declares the install source
        int reason = 0;                // --install-reason
        String dexopt = "";            // "", speed-profile, speed, everything, quicken
        boolean deleteSource = true;
        boolean copyObb = true;
        boolean sigCheck = true;          // compare certificates before installing (a client-side check)
        boolean deleteOriginal = false; // also remove the file the user picked (when Android allows it)
        int clearSec = 0;               // success notification disappears after this many seconds (0 = stays)

        static Opts from(JSONObject o) {
            Opts p = new Opts();
            if (o == null) return p;
            p.mode = o.optString("mode", "auto");
            p.replace = o.optBoolean("replace", true);
            p.downgrade = o.optBoolean("downgrade", false);
            p.skipVerify = o.optBoolean("skipVerify", true);
            p.testOnly = o.optBoolean("testOnly", false);
            p.grantAll = o.optBoolean("grantAll", false);
            p.allUsers = o.optBoolean("allUsers", false);
            p.userId = o.optInt("userId", 0);
            p.bypassTarget = o.optBoolean("bypassTarget", false);
            p.installer = o.optString("installer", "");
            p.reason = o.optInt("reason", 0);
            p.dexopt = o.optString("dexopt", "");
            p.deleteSource = o.optBoolean("deleteSource", true);
            p.copyObb = o.optBoolean("copyObb", true);
            p.sigCheck = o.optBoolean("sigCheck", true);
            p.deleteOriginal = o.optBoolean("deleteOriginal", false);
            p.clearSec = Math.max(0, Math.min(600, o.optInt("clearSec", 0)));
            return p;
        }
    }

    static final class Job {
        String id, pkg, label;
        boolean clone;                 // install a second copy under a free package name
        String cloneName = "";         // set once the rewrite succeeded
        final List<File> files = new ArrayList<File>();
        final List<File> obbFiles = new ArrayList<File>();
        final List<String> obbRel = new ArrayList<String>();
        Opts opts = new Opts();
        boolean background, module;
        boolean quietProgress;          // the panel is on screen, so the notification stays quiet
        volatile boolean cancelled;
    }

    static final class Outcome {
        boolean ok; String code = ""; String msg = ""; String clone = ""; String method = "";
        Outcome(boolean ok, String code, String msg) { this.ok = ok; this.code = code; this.msg = msg; }
    }

    interface Progress { void on(String stage, int pct, String msg); }

    // ------------------------------------------------------------------ parsing a job from the UI
    static Job parse(Context c, JSONObject o) throws Exception {
        Job j = new Job();
        j.id = o.getString("id");
        j.pkg = o.optString("pkg", "");
        j.label = o.optString("label", j.pkg);
        j.background = o.optBoolean("background", false);
        j.quietProgress = o.optBoolean("quietProgress", false);
        j.clone = o.optBoolean("clone", false);
        j.module = o.optBoolean("module", false);
        j.opts = Opts.from(o.optJSONObject("opts"));
        if (j.opts.installer.length() > 0 && !PKG.matcher(j.opts.installer).matches())
            throw new IllegalArgumentException("Invalid installer package name");
        JSONArray fs = o.getJSONArray("files");
        for (int i = 0; i < fs.length(); i++) {
            File f = new File(fs.getString(i));
            if (!Pkg.insideCache(c, f) || !f.isFile()) throw new IllegalArgumentException("Unknown file");
            j.files.add(f);
        }
        if (j.files.isEmpty()) throw new IllegalArgumentException("Nothing selected");
        JSONArray ob = o.optJSONArray("obbs");
        if (ob != null) {
            for (int i = 0; i < ob.length(); i++) {
                JSONObject b = ob.getJSONObject(i);
                File f = new File(b.getString("path"));
                String rel = b.optString("rel", "");
                if (!Pkg.insideCache(c, f) || !f.isFile()) continue;
                if (!rel.startsWith("Android/obb/") || rel.contains("..")) continue;
                j.obbFiles.add(f); j.obbRel.add(rel);
            }
        }
        return j;
    }

    // ------------------------------------------------------------------ which authorizer
    /** Returns a shell launcher for the requested mode, or null for the system installer. Sets modeUsed[0]. */
    static Shell.Launcher pick(String mode, String[] modeUsed) {
        if ("adb".equals(mode)) {
            if (Adb.get().isConnected()) { modeUsed[0] = "ADB"; return Shell.adb(); }
            modeUsed[0] = "none";
            return null;
        }
        if ("auto".equals(mode) && Adb.get().isConnected()) { modeUsed[0] = "ADB"; return Shell.adb(); }
        if ("shizuku".equals(mode) || "auto".equals(mode)) {
            Shell.Launcher s = Shell.shizuku();
            if (s != null) { modeUsed[0] = "Shizuku"; return s; }
            if ("shizuku".equals(mode)) { modeUsed[0] = "none"; return null; }
        }
        if ("root".equals(mode) || "auto".equals(mode)) {
            if (Shell.rootAvailable(false)) { modeUsed[0] = "Root"; return Shell.root(); }
            if ("root".equals(mode)) { modeUsed[0] = "none"; return null; }
        }
        modeUsed[0] = "System";
        return null;
    }

    // ------------------------------------------------------------------ install
    static Outcome install(Context c, Job j, Progress p) {
        if (j.clone) {
            Outcome bad = cloneJob(c, j, p);
            if (bad != null) return bad;
        }
        /* "system" means hand the package to Android's own installer — the only install path that needs no
           root, no Shizuku and no system-app rights. */
        String[] used = new String[1];
        Shell.Launcher l = pick(j.module ? "root" : j.opts.mode, used);
        if ("none".equals(used[0])) {
            return new Outcome(false, "NO_AUTHORIZER", j.opts.mode.equals("root")
                    ? "Root access was not granted." : "Shizuku is not running or has not been allowed.");
        }
        Journal.add("install " + j.pkg + " via " + used[0] + " (" + j.files.size() + " file(s)"
                + (j.opts.sigCheck ? ", signature check on" : ", signature check off") + ")");
        Outcome r;
        try {
            if (j.module) r = flashModule(c, l, j, p);
            else r = (l != null) ? installShell(c, l, j, p) : installSession(c, j, p);
        } catch (Throwable t) {
            r = new Outcome(false, "EXCEPTION", String.valueOf(t.getMessage()));
        }
        Journal.add((r.ok ? "OK   " : "FAIL ") + j.pkg + " " + r.code + " " + r.msg);

        if (r.ok && l != null) {
            try {
                if (j.opts.copyObb && !j.obbFiles.isEmpty()) copyObbs(l, j, p);
                if (j.opts.dexopt.length() > 0 && j.pkg.length() > 0 && PKG.matcher(j.pkg).matches()) {
                    p.on("dexopt", 96, "Optimising");
                    String why = optimise(l, j.pkg, safeMode(j.opts.dexopt), p);
                    if (why == null) {
                        p.on("dexopt", 98, "Optimised");
                    } else {
                        Journal.add("dexopt " + j.pkg + " failed: " + why);
                        String shortWhy = why.replace("\n", " ");
                        if (shortWhy.length() > 90) shortWhy = shortWhy.substring(0, 90) + "…";
                        p.on("dexopt", 98, "Installed, but optimising failed: " + shortWhy);
                    }
                }
            } catch (Throwable t) { Journal.add("post-install step failed: " + t.getMessage()); }
        }
        if (r.ok && j.opts.deleteOriginal) {
            try { for (File f : j.files) { File sl = Pkg.slotOf(c, f); if (sl != null) Originals.deleteFor(c, sl); } } catch (Throwable ignored) { }
        }
        if (r.ok && j.opts.deleteSource) {
            for (File f : j.files) { try { f.delete(); } catch (Throwable ignored) { } }
            if (j.cloneName.length() > 0) Cloner.clean(c, j.cloneName);
        }
        r.clone = j.cloneName;
        r.method = used[0] == null ? "" : used[0];
        return r;
    }

    /**
     * Rewrites the package (base and every split) under a free name, so it installs beside the original.
     * Returns null when the clone is ready to install, or the outcome to report when it is not.
     */
    private static Outcome cloneJob(Context c, Job j, Progress p) {
        String name = null;
        try {
            p.on("clone", 1, "Cloning");
            name = Cloner.freeName(c, j.pkg);
            final Progress pp = p;
            final int[] stage = new int[]{1};
            List<File> out = Cloner.cloneAll(c, j.files, name, new Clone.Steps() {
                public void step(String what) {
                    stage[0] = Math.min(stage[0] + 1, 4);
                    pp.on("clone", stage[0], what);
                }
            });
            String readBack = Clone.packageOf(out.get(0));
            if (!name.equals(readBack)) {
                Cloner.clean(c, name);
                return new Outcome(false, "CLONE_FAILED", "The clone still carries the package name "
                        + readBack + ". This APK cannot be rewritten, so installing it would replace the original.");
            }
            j.files.clear();
            j.files.addAll(out);
            j.pkg = name;
            j.cloneName = name;
            j.opts.replace = false;    // a clone is a fresh package
            j.opts.downgrade = false;
            p.on("clone", 5, "Installing as " + name);
            Journal.add("clone " + name + " from " + out.size() + " file(s)");
            return null;
        } catch (Throwable t) {
            if (name != null) Cloner.clean(c, name);
            Journal.add("clone failed: " + t.getMessage());
            return new Outcome(false, "CLONE_FAILED", String.valueOf(t.getMessage()));
        }
    }

    /** A shell-safe single-quoted path. */
    static String q(String s) {
        return "'" + (s == null ? "" : s.replace("'", "'\\''")) + "'";
    }

    // ------------------------------------------------------------------ root modules (Magisk / KernelSU / APatch)

    /**
     * Compiles a package, trying every form the platform accepts. One command is not enough: `cmd package compile`
     * is missing on some ROMs, `-f` is refused for system apps on others, and a large game needs far longer than
     * the default wait. Returns null on success, or the last error text.
     */
    static String optimiseNow(Shell.Launcher l, String pkg, String mode, Progress p) { return optimise(l, pkg, mode, p); }

    private static String optimise(Shell.Launcher l, String pkg, String mode, Progress p) {
        /* dex2oat on a big game can run for minutes; the panel keeps showing the stage meanwhile */
        String[][] tries = {
            { "cmd package compile -m " + mode + " -f " + pkg, "compile " + mode },
            { "cmd package compile -m " + mode + " " + pkg, "compile without force" },
            { "pm compile -m " + mode + " -f " + pkg, "pm compile" },
            { "cmd package compile --full -m speed -f " + pkg, "full speed" },
            { "cmd package compile -m verify -f " + pkg, "verify only" }
        };
        String last = null;
        for (int i = 0; i < tries.length; i++) {
            try {
                p.on("dexopt", 96, "Optimising · " + tries[i][1]);
                Shell.Result r = Shell.run(l, tries[i][0], null, null);
                String out = r.out == null ? "" : r.out.trim();
                boolean bad = r.code != 0 || out.contains("Failure") || out.contains("Error:") || out.contains("Exception");
                if (!bad) return null;
                last = out.length() > 0 ? out : ("exit " + r.code);
                Journal.add("dexopt try " + tries[i][1] + " -> " + last);
            } catch (Throwable t) { last = String.valueOf(t.getMessage()); }
        }
        return last;
    }

    private static Outcome flashModule(Context c, Shell.Launcher l, Job j, Progress p) throws Exception {
        if (l == null || !"Root".equals(l.name())) return new Outcome(false, "NEEDS_ROOT", "Flashing a module needs root access.");
        File zip = j.files.get(0);
        String path = zip.getAbsolutePath();
        if (!path.matches("[A-Za-z0-9_./-]+")) return new Outcome(false, "BAD_PATH", "Unsafe file path");
        p.on("prepare", 10, "Looking for a module manager");
        String cmd = null, mgr = null;
        /* the manager binaries live in different folders per root solution, so extend PATH first */
        String env = "export PATH=$PATH:/data/adb/ksu/bin:/data/adb/ap/bin:/data/adb/magisk:/debug_ramdisk; ";
        if (Shell.run(l, env + "command -v ksud", null, null).out.contains("ksud")) { cmd = "ksud module install " + q(path); mgr = "KernelSU"; }
        else if (Shell.run(l, env + "command -v apd", null, null).out.contains("apd")) { cmd = "apd module install " + q(path); mgr = "APatch"; }
        else if (Shell.run(l, env + "command -v magisk", null, null).out.contains("magisk")) { cmd = "magisk --install-module " + q(path); mgr = "Magisk"; }
        if (cmd == null) return new Outcome(false, "NO_MANAGER", "No Magisk, KernelSU or APatch command line was found.");
        p.on("commit", 40, "Flashing with " + mgr);
        /* the manager prints what it is doing — the volume-key questions, the extraction, every step. Streamed
           line by line instead of being swallowed, which is what "Flashing Magisk module" with no detail was. */
        Shell.Result r = Shell.runStreaming(l, env + cmd, new Shell.Line() {
            public void line(String text) { p.on("log", -1, text); }
        });
        Journal.add("module " + j.pkg + " via " + mgr + " exit " + r.code);
        if (r.ok()) return new Outcome(true, "OK", "Flashed with " + mgr + ". Reboot to apply.");
        /* managers often exit 0 but print a failure, and the last lines say why */
        String out = r.out == null ? "" : r.out;
        boolean failed = out.contains("! Failed") || out.contains("Installation failed") || out.contains("abort")
                || out.contains("Error") || out.contains("not found");
        if (!failed && out.toLowerCase().contains("done")) return new Outcome(true, "OK", "Flashed with " + mgr + ". Reboot to apply.");
        return new Outcome(false, "MODULE_FAILED", out.length() > 800 ? out.substring(out.length() - 800) : out);
    }

    static Outcome reboot() {
        if (!Shell.rootAvailable(false)) return new Outcome(false, "NEEDS_ROOT", "Root is needed to reboot.");
        try { Shell.run(Shell.root(), "svc power reboot || reboot", null, null); return new Outcome(true, "OK", ""); }
        catch (Throwable t) { return new Outcome(false, "FAILED", String.valueOf(t.getMessage())); }
    }

    private static String safeMode(String m) {
        if ("speed-profile".equals(m) || "speed".equals(m) || "everything".equals(m) || "quicken".equals(m) || "verify".equals(m)) return m;
        return "speed-profile";
    }

    private static Outcome installShell(Context c, Shell.Launcher l, Job j, Progress p) throws Exception {
        Opts o = j.opts;
        long total = 0;
        for (File f : j.files) total += f.length();

        StringBuilder cmd = new StringBuilder("pm install-create");
        if (o.replace) cmd.append(" -r");
        if (o.downgrade) cmd.append(" -d");
        if (o.testOnly) cmd.append(" -t");
        if (o.grantAll) cmd.append(" -g");
        if (o.installer.length() > 0) cmd.append(" -i ").append(o.installer);
        cmd.append(" --user ").append(o.allUsers ? "all" : String.valueOf(Math.max(0, o.userId)));
        if (o.reason > 0) cmd.append(" --install-reason ").append(o.reason);
        if (o.bypassTarget && Build.VERSION.SDK_INT >= 34) cmd.append(" --bypass-low-target-sdk-block");
        /* the verifier reads the whole package again before installing; skipping it is a real saving */
        if (o.skipVerify) cmd.append(" --skip-verification");
        cmd.append(" -S ").append(total);

        p.on("prepare", 4, "Preparing");

        /* With root the file can go straight to pm: root reads our own private path, so the package is never
           copied a second time. Only if that is refused do we stage it in /data/local/tmp. */
        String direct = null;
        if (l != null && "Root".equals(l.name()) && j.files.size() == 1) {
            String path = j.files.get(0).getAbsolutePath();
            if (path.indexOf('\'') < 0) {
                String pathCmd = "pm install"
                        + (o.replace ? " -r" : "") + (o.downgrade ? " -d" : "") + (o.testOnly ? " -t" : "")
                        + (o.grantAll ? " -g" : "")
                        + (o.installer.length() > 0 ? " -i " + o.installer : "")
                        + " --user " + (o.allUsers ? "all" : String.valueOf(Math.max(0, o.userId)))
                        + (o.reason > 0 ? " --install-reason " + o.reason : "")
                        + (o.bypassTarget && Build.VERSION.SDK_INT >= 34 ? " --bypass-low-target-sdk-block" : "")
                        + (o.skipVerify ? " --skip-verification" : "")
                        + " '" + path + "'";
                p.on("write", 55, "Installing");
                Shell.Result r = Shell.run(l, pathCmd, null, null);
                p.on("commit", 94, "Checking the result");
                if (r.ok() && r.out.indexOf("Success") >= 0) return new Outcome(true, "OK", "Installed");
                /* not readable from there: fall through to the staging copy */
                Journal.add("direct install failed: " + r.out.trim());
            }
        }

        Shell.Result cr = Shell.run(l, cmd.toString(), null, null);
        java.util.regex.Matcher m = Pattern.compile("\\[(\\d+)\\]").matcher(cr.out);
        if (!cr.ok() || !m.find()) return new Outcome(false, failCode(cr.out), cr.out);
        String sid = m.group(1);

        try {
            long done = 0; int idx = 0;
            for (File f : j.files) {
                if (j.cancelled) throw new InterruptedException("cancelled");
                String nm = (idx++) + "_" + f.getName().replaceAll("[^A-Za-z0-9._-]", "_");
                final long base = done, tot = total;
                final Progress pp = p;
                InputStream in = new FileInputStream(f);
                Shell.Result wr;
                try {
                    wr = Shell.run(l, "pm install-write -S " + f.length() + " " + sid + " " + nm + " -", in, new Shell.Progress() {
                        public void bytes(long d) { pp.on("write", 5 + (int) (80L * (base + d) / Math.max(1, tot)), "Installing"); }
                    });
                } finally { in.close(); }
                if (!wr.ok() || wr.out.toLowerCase().contains("error")) {
                    Shell.run(l, "pm install-abandon " + sid, null, null);
                    return new Outcome(false, failCode(wr.out), wr.out);
                }
                done += f.length();
            }
            p.on("commit", 90, "Installing");
            Shell.Result cm = Shell.run(l, "pm install-commit " + sid, null, null);
            if (cm.out.contains("Success")) return new Outcome(true, "OK", "Installed");
            return new Outcome(false, failCode(cm.out), cm.out);
        } catch (InterruptedException ie) {
            Shell.run(l, "pm install-abandon " + sid, null, null);
            return new Outcome(false, "CANCELLED", "Cancelled");
        } catch (Throwable t) {
            try { Shell.run(l, "pm install-abandon " + sid, null, null); } catch (Throwable ignored) { }
            throw t instanceof Exception ? (Exception) t : new Exception(t);
        }
    }

    static String failCode(String out) {
        java.util.regex.Matcher m = Pattern.compile("(INSTALL_[A-Z_]+|DELETE_[A-Z_]+)").matcher(out == null ? "" : out);
        if (m.find()) return m.group(1);
        return "FAILED";
    }

    private static void copyObbs(Shell.Launcher l, Job j, Progress p) throws Exception {
        p.on("obb", 94, "Copying OBB data");
        for (int i = 0; i < j.obbFiles.size(); i++) {
            String rel = j.obbRel.get(i);
            String dir = "/sdcard/" + rel.substring(0, rel.lastIndexOf('/'));
            String name = rel.substring(rel.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9._-]", "_");
            Shell.run(l, "mkdir -p " + dir, null, null);
            InputStream in = new FileInputStream(j.obbFiles.get(i));
            try { Shell.run(l, "cat > " + dir + "/" + name, in, null); } finally { in.close(); }
        }
    }

    // ------------------------------------------------------------------ system PackageInstaller
    static final ConcurrentHashMap<Integer, CountDownLatch> WAIT = new ConcurrentHashMap<Integer, CountDownLatch>();
    static final ConcurrentHashMap<Integer, Outcome> DONE = new ConcurrentHashMap<Integer, Outcome>();

    /** True when this app runs as a system app, the only case where we may install by ourselves. */
    static boolean isPrivileged(Context c) {
        try {
            int f = c.getApplicationInfo().flags;
            boolean sys = (f & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                    || (f & android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
            if (sys) return true;
            /* a granted INSTALL_PACKAGES is what actually matters: it is what lets a session skip the dialog */
            return c.checkSelfPermission("android.permission.INSTALL_PACKAGES")
                    == android.content.pm.PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) { return false; }
    }

    /**
     * Hands the package to Android's own installer. The chooser excludes this app: with PackageMe set as the
     * default installer it would otherwise be offered its own file and the install would loop for ever.
     */

    /** Copies one file into the cache so the system installer can be handed a content URI for it. */
    private static String copyForView(Context c, File f) throws Exception {
        File dir = new File(c.getCacheDir(), "apks");
        if (!dir.exists()) dir.mkdirs();
        File dst = new File(dir, "handoff-" + f.getName());
        InputStream in = new FileInputStream(f);
        try {
            OutputStream out = new FileOutputStream(dst);
            try {
                byte[] b = new byte[256 * 1024]; int n;
                while ((n = in.read(b)) > 0) out.write(b, 0, n);
            } finally { out.close(); }
        } finally { in.close(); }
        return dst.getName();
    }

    private static Outcome installSession(Context c, Job j, Progress p) throws Exception {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        if (j.pkg.length() > 0) sp.setAppPackageName(j.pkg);
        long total = 0;
        for (File f : j.files) total += f.length();
        sp.setSize(total);
        /* USER_ACTION_NOT_REQUIRED is only honoured for privileged callers; asking for it as a normal app
           makes some ROMs drop the session without showing anything. */
        if (Build.VERSION.SDK_INT >= 31) {
            boolean privileged = (c.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0;
            sp.setRequireUserAction(privileged
                    ? PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED
                    : PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        }
        p.on("prepare", 4, "Preparing");
        int sid = pi.createSession(sp);
        PackageInstaller.Session s = pi.openSession(sid);
        try {
            long done = 0; int idx = 0;
            for (File f : j.files) {
                if (j.cancelled) { s.abandon(); return new Outcome(false, "CANCELLED", "Cancelled"); }
                String nm = (idx++) + "_" + f.getName().replaceAll("[^A-Za-z0-9._-]", "_");
                InputStream in = new FileInputStream(f);
                OutputStream out = s.openWrite(nm, 0, f.length());
                try {
                    byte[] b = new byte[256 * 1024]; int n;
                    while ((n = in.read(b)) > 0) {
                        out.write(b, 0, n); done += n;
                        p.on("write", 5 + (int) (80L * done / Math.max(1, total)), "Installing");
                    }
                    s.fsync(out);
                } finally { in.close(); out.close(); }
            }
            int rid = IDS.incrementAndGet();
            CountDownLatch latch = new CountDownLatch(1);
            WAIT.put(rid, latch);
            Intent it = new Intent(ACTION_RESULT).setPackage(c.getPackageName());
            it.putExtra("rid", rid); it.putExtra("kind", "install"); it.putExtra("pkg", j.pkg);
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            PendingIntent pend = PendingIntent.getBroadcast(c, rid, it, fl);
            p.on("commit", 90, "Waiting for the system installer");
            s.commit(pend.getIntentSender());
            boolean got = latch.await(180, TimeUnit.SECONDS);
            WAIT.remove(rid);
            Outcome r = DONE.remove(rid);
            if (got && r != null) return r;

            /* no answer came back — ask the package manager whether it happened anyway */
            p.on("commit", 94, "Checking the result");
            long end = System.currentTimeMillis() + 20000;
            while (System.currentTimeMillis() < end) {
                try {
                    android.content.pm.PackageInfo now = c.getPackageManager()
                            .getPackageInfo(j.pkg, 0);
                    if (now != null) return new Outcome(true, "OK", "Installed");
                } catch (Throwable ignored) { }
                try { Thread.sleep(500); } catch (InterruptedException ignored) { }
            }
            return new Outcome(false, "TIMEOUT", "The system installer did not answer. Check the notification it showed.");
        } catch (Throwable t) {
            try { s.abandon(); } catch (Throwable ignored) { }
            throw t instanceof Exception ? (Exception) t : new Exception(t);
        } finally {
            try { s.close(); } catch (Throwable ignored) { }
        }
    }

    // ------------------------------------------------------------------ uninstall & app actions
    static Outcome uninstall(Context c, String pkg, String mode, boolean keepData, int userId, boolean allUsers) {
        if (!PKG.matcher(pkg).matches()) return new Outcome(false, "BAD_PACKAGE", "Invalid package name");
        String[] used = new String[1];
        /* "system" is not an uninstaller: it hands the job to Android's dialog, which is what this app exists
           to avoid. Always look for a real authorizer first. */
        Shell.Launcher l = pick("system".equals(mode) ? "auto" : mode, used);
        if ("none".equals(used[0]) || l == null)
            return new Outcome(false, "NO_AUTHORIZER",
                    "Uninstalling needs Root, Shizuku or wireless debugging. Grant one of them in Settings › Authorizer.");
        Journal.add("uninstall " + pkg + " via " + used[0]);
        try {
            if (l != null) {
                String cmd = "pm uninstall" + (keepData ? " -k" : "") + " --user " + (allUsers ? "all" : String.valueOf(Math.max(0, userId))) + " " + pkg;
                Shell.Result r = Shell.run(l, cmd, null, null);
                if (r.out.contains("Success")) return new Outcome(true, "OK", "Uninstalled");
                return new Outcome(false, failCode(r.out), r.out);
            }
            PackageInstaller pi = c.getPackageManager().getPackageInstaller();
            int rid = IDS.incrementAndGet();
            CountDownLatch latch = new CountDownLatch(1);
            WAIT.put(rid, latch);
            Intent it = new Intent(ACTION_RESULT).setPackage(c.getPackageName());
            it.putExtra("rid", rid); it.putExtra("kind", "uninstall"); it.putExtra("pkg", pkg);
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            PendingIntent pend = PendingIntent.getBroadcast(c, rid, it, fl);
            pi.uninstall(pkg, pend.getIntentSender());
            boolean got = latch.await(5, TimeUnit.MINUTES);
            WAIT.remove(rid);
            Outcome r = DONE.remove(rid);
            if (!got || r == null) return new Outcome(false, "TIMEOUT", "No answer from the system.");
            return r;
        } catch (Throwable t) {
            return new Outcome(false, "EXCEPTION", String.valueOf(t.getMessage()));
        }
    }

    /** Shell output cut down to one readable line (pm prints a Java stack trace on failure). */
    static String tidy(String out) {
        if (out == null) return "";
        String t = out.replace("\r", "").trim();
        int i = t.indexOf("Exception occurred while executing");
        if (i >= 0) {
            String rest = t.substring(i);
            int nl = rest.indexOf('\n');
            if (nl > 0) rest = rest.substring(0, nl);
            rest = rest.replaceAll("^Exception occurred while executing '[^']*':\\s*", "");
            int colon = rest.lastIndexOf(':');
            if (colon > 0 && colon < rest.length() - 1) rest = rest.substring(colon + 1).trim();
            if (rest.length() > 0) return rest;
        }
        if (t.startsWith("Error:")) t = t.substring(6).trim();
        int nl = t.indexOf('\n');
        if (nl > 0) t = t.substring(0, nl).trim();
        return t;
    }

    /** Runs one specific shell command with the best authorizer available. */
    static Outcome appAction(String action, String pkg, String mode, int userId, String cmd) {
        String[] used = new String[1];
        Shell.Launcher l = pick(mode.equals("system") ? "auto" : mode, used);
        if (l == null) return new Outcome(false, "NO_AUTHORIZER", "This needs Root or Shizuku.");
        try {
            Shell.Result r = Shell.run(l, cmd, null, null);
            String out = r.out == null ? "" : r.out;
            boolean bad = out.contains("Error:") || out.contains("Can't use") || out.contains("Exception")
                    || out.contains("Failed") || out.contains("not found") || out.contains("No activities");
            boolean ok = r.ok() && !bad;
            Journal.add(action + " " + pkg + " -> " + (ok ? "ok" : out));
            return new Outcome(ok, ok ? "OK" : "FAILED", tidy(out));
        } catch (Throwable t) { return new Outcome(false, "EXCEPTION", String.valueOf(t.getMessage())); }
    }

    /** freeze | unfreeze | clear | stop - these need Root or Shizuku. */
    static Outcome appAction(String action, String pkg, String mode, int userId) {
        if (!PKG.matcher(pkg).matches()) return new Outcome(false, "BAD_PACKAGE", "Invalid package name");
        String[] used = new String[1];
        Shell.Launcher l = pick(mode.equals("system") ? "auto" : mode, used);
        if (l == null) return new Outcome(false, "NO_AUTHORIZER", "This needs Root or Shizuku.");
        int u = Math.max(0, userId);
        String cmd;
        if ("freeze".equals(action)) cmd = "pm disable-user --user " + u + " " + pkg;
        else if ("unfreeze".equals(action)) cmd = "pm enable --user " + u + " " + pkg;
        else if ("clear".equals(action)) cmd = "pm clear --user " + u + " " + pkg;
        else if ("stop".equals(action)) cmd = "am force-stop --user " + u + " " + pkg;
        /* debloater: remove for this user only, data kept so it can be put back */
        else if ("uninstall-user".equals(action)) cmd = "pm uninstall -k --user " + u + " " + pkg;
        else if ("restore".equals(action)) cmd = "pm install-existing --user " + u + " " + pkg;
        /* opening an app through the shell works even when the launcher intent cannot be resolved */
        else if ("launch".equals(action))
            /* "-p" is rejected by modern am, so only the plain monkey form is used here */
            cmd = "monkey -p " + pkg + " -c android.intent.category.LAUNCHER 1";
        else return new Outcome(false, "BAD_ACTION", action);
        try {
            Shell.Result r = Shell.run(l, cmd, null, null);
            boolean ok = r.ok() && !r.out.toLowerCase().contains("exception") && !r.out.contains("Failed");
            Journal.add(action + " " + pkg + " -> " + (ok ? "ok" : r.out));
            return new Outcome(ok, ok ? "OK" : "FAILED", tidy(r.out));
        } catch (Throwable t) { return new Outcome(false, "EXCEPTION", String.valueOf(t.getMessage())); }
    }
}
