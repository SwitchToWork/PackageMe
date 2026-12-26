package com.packageme.installer.hook;

import android.os.Build;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_LoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * The bypasses, ported from CorePatch (GPL-3.0) and applied inside the system package manager.
 *
 * Everything is off until it is switched on in PackageMe › Settings › Core Patch, and each hook is applied
 * inside its own try/catch so one missing method on one ROM cannot take the others down with it. The
 * switches are read from /data/adb/packageme/hook.json, which the app writes through root.
 */
public final class CorePatchHook implements IXposedHookLoadPackage {

    private static final String CONFIG = "/data/adb/packageme/hook.json";
    private static final String TAG = "[PackageMe] ";

    private static JSONObject cfg = new JSONObject();
    private static long cfgAt = 0;

    private static synchronized boolean on(String key) {
        long now = System.currentTimeMillis();
        if (now - cfgAt > 3000) {
            cfgAt = now;
            try {
                File f = new File(CONFIG);
                if (f.exists()) {
                    byte[] buf = new byte[(int) f.length()];
                    FileInputStream in = new FileInputStream(f);
                    try { int n = in.read(buf); if (n > 0) cfg = new JSONObject(new String(buf, 0, n, "UTF-8")); }
                    finally { in.close(); }
                }
            } catch (Throwable ignored) { }
        }
        return cfg.optBoolean("master", false) && cfg.optBoolean(key, false);
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lp) {
        if (!"android".equals(lp.packageName)) return;
        XposedBridge.log(TAG + "loading in " + lp.packageName + " (API " + Build.VERSION.SDK_INT + ")");
        ClassLoader cl = lp.classLoader;

        hookBoolean(cl, "com.android.server.pm.PackageManagerServiceUtils", "verifySignatures", false,
                "verification");

        hookVoid(cl, "com.android.server.pm.PackageManagerServiceUtils", "checkDowngrade", "downgrade");

        hookBoolean(cl, "com.android.server.pm.InstallPackageHelper", "doesSignatureMatchForPermissions", true,
                "digest");

        hookVoid(cl, "com.android.server.pm.VerifyingSession", "handleStartVerify", "verificationAgent");

        hookBoolean(cl, "com.nothing.server.ex.NtConfigListServiceImpl", "isInstallingAppForbidden", false,
                "blocklist");

        /* exact signature match: split APKs that are signed differently are accepted */
        hookInt(cl, "com.android.server.pm.PackageManagerServiceUtils", "compareSignatures", 0,
                "exactSignature");

        /* min SDK: an APK built for a very old Android is allowed through */
        hookInt(cl, "com.android.server.pm.parsing.ParsingPackageUtils", "computeMinSdkVersion", 26,
                "minSdk");
        hookInt(cl, "android.content.pm.parsing.ParsingPackageUtils", "computeMinSdkVersion", 26,
                "minSdk");

        /* hidden APIs: a system app may use them even without the platform signature */
        try {
            Class<?> ai = Class.forName("android.content.pm.ApplicationInfo", false, cl);
            for (final Method m : ai.getDeclaredMethods()) {
                if (!m.getName().equals("isPackageWhitelistedForHiddenApis")) continue;
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam p) {
                        if (!on("hiddenApis")) return;
                        try {
                            Object self = p.thisObject;
                            java.lang.reflect.Field f = self.getClass().getField("flags");
                            int flags = f.getInt(self);
                            int sys = (1 << 0) | (1 << 7);          // FLAG_SYSTEM | FLAG_UPDATED_SYSTEM_APP
                            if ((flags & sys) != 0) p.setResult(true);
                        } catch (Throwable ignored) { }
                    }
                });
                XposedBridge.log(TAG + "hooked ApplicationInfo.isPackageWhitelistedForHiddenApis");
            }
        } catch (Throwable t) { XposedBridge.log(TAG + "no hidden api hook: " + t); }
    }

    /** Hooks every method of that name returning boolean; the hook either returns a fixed value or nothing. */
    private static void hookBoolean(ClassLoader cl, String cls, String name, final boolean value, final String key) {
        try {
            Class<?> c = Class.forName(cls, false, cl);
            for (final Method m : c.getDeclaredMethods()) {
                if (!m.getName().equals(name) || m.getReturnType() != boolean.class) continue;
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam p) {
                        if (on(key)) p.setResult(value);
                        /* the two signature switches share these two methods, as they do in CorePatch */
                        else if ("verification".equals(key) && (on("previousSignatures") || on("sharedUser"))) p.setResult(value);
                        else if ("digest".equals(key) && on("previousSignatures")) p.setResult(value);
                    }
                });
                XposedBridge.log(TAG + "hooked " + cls + "." + name + m.getParameterCount());
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + "no " + cls + "." + name + ": " + t);
        }
    }

    /** Hooks every method of that name returning int, and returns the given value instead. */
    private static void hookInt(ClassLoader cl, String cls, String name, final int value, final String key) {
        try {
            Class<?> c = Class.forName(cls, false, cl);
            for (final Method m : c.getDeclaredMethods()) {
                if (!m.getName().equals(name) || m.getReturnType() != int.class) continue;
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam p) {
                        if (on(key)) p.setResult(value);
                    }
                });
                XposedBridge.log(TAG + "hooked " + cls + "." + name + m.getParameterCount());
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + "no " + cls + "." + name + ": " + t);
        }
    }

    /** Hooks every void method of that name and skips it. */
    private static void hookVoid(ClassLoader cl, String cls, String name, final String key) {
        try {
            Class<?> c = Class.forName(cls, false, cl);
            for (final Method m : c.getDeclaredMethods()) {
                if (!m.getName().equals(name) || m.getReturnType() != void.class) continue;
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam p) {
                        if (on(key)) p.setResult(null);
                    }
                });
                XposedBridge.log(TAG + "hooked " + cls + "." + name + m.getParameterCount());
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + "no " + cls + "." + name + ": " + t);
        }
    }
}
