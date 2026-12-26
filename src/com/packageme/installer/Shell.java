package com.packageme.installer;

import android.content.Context;

import android.content.pm.PackageManager;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;

/**
 * Runs shell commands with elevated rights. Two launchers exist:
 *   root    - "su -c"
 *   shizuku - Shizuku's newProcess, used through reflection so the app builds and runs
 *             without the Shizuku libraries (they are picked up automatically if present in libs/).
 */
final class Shell {
    interface Launcher {
        Process start(String cmd) throws Exception;
        String name();
    }

    interface Progress { void bytes(long done); }

    static final class Result {
        int code; String out = "";
        boolean ok() { return code == 0; }
    }

    private static volatile Boolean rootCache;

    /** Runs commands through the app's own adb connection (wireless or USB debugging). */
    static Launcher adb() {
        return new Launcher() {
            public Process start(String cmd) throws Exception {
                throw new UnsupportedOperationException("adb runs through Shell.adbRun");
            }
            public String name() { return "ADB"; }
        };
    }

    static boolean isAdb(Launcher l) {
        return l != null && "ADB".equals(l.name());
    }

    static Launcher root() {
        return new Launcher() {
            public Process start(String cmd) throws Exception {
                return new ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start();
            }
            public String name() { return "Root"; }
        };
    }

    /** Blocking: asks the su manager once, then remembers the answer for this process. */
    static synchronized boolean rootAvailable(boolean force) {
        if (rootCache != null && !force) return rootCache;
        boolean ok = false;
        try {
            Result r = run(root(), "id", null, null);
            ok = r.out.contains("uid=0");
        } catch (Throwable ignored) { }
        rootCache = ok;
        return ok;
    }

    static Boolean rootCached() { return rootCache; }

    // ---------------------------------------------------------------- Shizuku (reflection)
    private static Class<?> szClass() {
        try { return Class.forName("rikka.shizuku.Shizuku"); } catch (Throwable t) { return null; }
    }

    static boolean shizukuLibPresent() { return szClass() != null; }

    static boolean shizukuRunning() {
        try {
            Class<?> c = szClass(); if (c == null) return false;
            return (Boolean) c.getMethod("pingBinder").invoke(null);
        } catch (Throwable t) { return false; }
    }

    static boolean shizukuGranted() {
        try {
            Class<?> c = szClass(); if (c == null) return false;
            Object r = c.getMethod("checkSelfPermission").invoke(null);
            return ((Integer) r) == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) { return false; }
    }

    /** Tells the page when the user answers the Shizuku dialog. */
    interface SzResult { void on(boolean granted); }
    private static SzResult szCb;
    private static boolean szListening;

    static void onShizukuResult(SzResult cb) {
        szCb = cb;
        if (szListening) return;
        try {
            Class<?> c = szClass(); if (c == null) return;
            Class<?> iface = Class.forName("rikka.shizuku.Shizuku$OnRequestPermissionResultListener");
            Object proxy = java.lang.reflect.Proxy.newProxyInstance(iface.getClassLoader(),
                    new Class<?>[]{iface}, new java.lang.reflect.InvocationHandler() {
                        public Object invoke(Object o, java.lang.reflect.Method m, Object[] a) {
                            if (m.getName().equals("onRequestPermissionResult")) {
                                int grant = a != null && a.length > 1 && a[1] instanceof Integer ? (Integer) a[1] : -1;
                                if (szCb != null) szCb.on(grant == PackageManager.PERMISSION_GRANTED);
                            }
                            return null;
                        }
                    });
            c.getMethod("addRequestPermissionResultListener", iface).invoke(null, proxy);
            szListening = true;
        } catch (Throwable ignored) { }
    }

    static void shizukuRequest() {
        try {
            Class<?> c = szClass(); if (c == null) return;
            c.getMethod("requestPermission", int.class).invoke(null, 4211);
        } catch (Throwable ignored) { }
    }

    static Launcher shizuku() {
        try {
            final Class<?> c = szClass();
            if (c == null || !shizukuRunning() || !shizukuGranted()) return null;
            final Method np = c.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
            np.setAccessible(true);
            return new Launcher() {
                public Process start(String cmd) throws Exception {
                    return (Process) np.invoke(null, new String[]{"sh", "-c", cmd}, null, null);
                }
                public String name() { return "Shizuku"; }
            };
        } catch (Throwable t) { return null; }
    }

    // ---------------------------------------------------------------- execution
    /** Runs one command. stdin (optional) is streamed in; output (stdout+stderr) is returned. */
    interface Line { void line(String text); }

    /** Runs a command and hands every complete line to the caller as it arrives, so a long script can be watched. */
    static Result runStreaming(Launcher l, String cmd, Line sink) throws Exception {
        final Process p = l.start(cmd + " 2>&1");
        final InputStream in = p.getInputStream();
        final StringBuilder all = new StringBuilder();
        Thread reader = new Thread(new Runnable() {
            public void run() {
                try {
                    java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(in, "UTF-8"));
                    String line;
                    while ((line = br.readLine()) != null) {
                        all.append(line).append('\n');
                        try { sink.line(line); } catch (Throwable ignored) { }
                    }
                } catch (Throwable ignored) { }
            }
        });
        reader.start();
        try { p.getOutputStream().close(); } catch (Throwable ignored) { }
        Result r = new Result();
        r.code = p.waitFor();
        reader.join(2000);
        r.out = all.toString().trim();
        return r;
    }

    static Result run(Launcher l, String cmd, InputStream stdin, Progress prog) throws Exception {
        if (isAdb(l)) {
            /* the adb daemon runs the command and hands back the text */
            Result r = new Result();
            String out = Adb.get().shell(cmd);
            r.out = out == null ? "" : out.trim();
            r.code = (r.out.contains("Failure") || r.out.contains("Error") || r.out.contains("Exception")) ? 1 : 0;
            return r;
        }
        final Process p = l.start(cmd + " 2>&1");
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        final InputStream pin = p.getInputStream();
        Thread reader = new Thread(new Runnable() {
            public void run() {
                try {
                    byte[] b = new byte[64 * 1024]; int n;
                    while ((n = pin.read(b)) > 0) out.write(b, 0, n);
                } catch (Throwable ignored) { }
            }
        });
        reader.start();
        try {
            OutputStream os = p.getOutputStream();
            if (stdin != null) {
                byte[] buf = new byte[512 * 1024]; int n; long done = 0;
                while ((n = stdin.read(buf)) > 0) {
                    os.write(buf, 0, n); os.flush(); done += n;
                    if (prog != null) prog.bytes(done);
                }
            }
            os.flush(); os.close();
        } catch (Throwable ignored) { }
        Result r = new Result();
        r.code = p.waitFor();
        reader.join(3000);
        r.out = out.toString("UTF-8").trim();
        return r;
    }
}
