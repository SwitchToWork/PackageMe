package com.packageme.installer.hook

import android.os.Build

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_LoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge

import org.json.JSONObject

import java.io.File
import java.io.FileInputStream

/**
 * The bypasses, ported from CorePatch (GPL-3.0) and applied inside the system package manager.
 *
 * Everything is off until it is switched on in PackageMe › Settings › Core Patch, and each hook is applied
 * inside its own try/catch so one missing method on one ROM cannot take the others down with it. The
 * switches are read from /data/adb/packageme/hook.json, which the app writes through root.
 */
class CorePatchHook : IXposedHookLoadPackage {

    override fun handleLoadPackage(lp: XC_LoadPackage.LoadPackageParam) {
        if ("android" != lp.packageName) return
        XposedBridge.log(TAG + "loading in " + lp.packageName + " (API " + Build.VERSION.SDK_INT + ")")
        val cl = lp.classLoader

        hookBoolean(cl, "com.android.server.pm.PackageManagerServiceUtils", "verifySignatures", false,
                "verification")

        hookVoid(cl, "com.android.server.pm.PackageManagerServiceUtils", "checkDowngrade", "downgrade")

        hookBoolean(cl, "com.android.server.pm.InstallPackageHelper", "doesSignatureMatchForPermissions", true,
                "digest")

        hookVoid(cl, "com.android.server.pm.VerifyingSession", "handleStartVerify", "verificationAgent")

        hookBoolean(cl, "com.nothing.server.ex.NtConfigListServiceImpl", "isInstallingAppForbidden", false,
                "blocklist")

        /* exact signature match: split APKs that are signed differently are accepted */
        hookInt(cl, "com.android.server.pm.PackageManagerServiceUtils", "compareSignatures", 0,
                "exactSignature")

        /* min SDK: an APK built for a very old Android is allowed through */
        hookInt(cl, "com.android.server.pm.parsing.ParsingPackageUtils", "computeMinSdkVersion", 26,
                "minSdk")
        hookInt(cl, "android.content.pm.parsing.ParsingPackageUtils", "computeMinSdkVersion", 26,
                "minSdk")

        /* hidden APIs: a system app may use them even without the platform signature */
        try {
            val ai = Class.forName("android.content.pm.ApplicationInfo", false, cl)
            for (m in ai.getDeclaredMethods()) {
                if ("isPackageWhitelistedForHiddenApis" != m.name) continue
                XposedBridge.hookMethod(m, object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: XC_MethodHook.MethodHookParam) {
                        if (!on("hiddenApis")) return
                        try {
                            val self = param.thisObject
                            val f = self!!.javaClass.getField("flags")
                            val flags = f.getInt(self)
                            val sys = (1 shl 0) or (1 shl 7)          // FLAG_SYSTEM | FLAG_UPDATED_SYSTEM_APP
                            if ((flags and sys) != 0) param.setResult(true)
                        } catch (ignored: Throwable) { }
                    }
                })
                XposedBridge.log(TAG + "hooked ApplicationInfo.isPackageWhitelistedForHiddenApis")
            }
        } catch (t: Throwable) { XposedBridge.log(TAG + "no hidden api hook: " + t) }
    }

    /** Hooks every method of that name returning boolean; the hook either returns a fixed value or nothing. */
    private fun hookBoolean(cl: ClassLoader?, cls: String, name: String, value: Boolean, key: String) {
        try {
            val c = Class.forName(cls, false, cl)
            for (m in c.getDeclaredMethods()) {
                if (m.name != name || m.returnType != Boolean::class.javaPrimitiveType) continue
                XposedBridge.hookMethod(m, object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: XC_MethodHook.MethodHookParam) {
                        if (on(key)) param.setResult(value)
                        /* the two signature switches share these two methods, as they do in CorePatch */
                        else if ("verification" == key && (on("previousSignatures") || on("sharedUser"))) param.setResult(value)
                        else if ("digest" == key && on("previousSignatures")) param.setResult(value)
                    }
                })
                XposedBridge.log(TAG + "hooked " + cls + "." + name + m.parameterCount)
            }
        } catch (t: Throwable) {
            XposedBridge.log(TAG + "no " + cls + "." + name + ": " + t)
        }
    }

    /** Hooks every method of that name returning int, and returns the given value instead. */
    private fun hookInt(cl: ClassLoader?, cls: String, name: String, value: Int, key: String) {
        try {
            val c = Class.forName(cls, false, cl)
            for (m in c.getDeclaredMethods()) {
                if (m.name != name || m.returnType != Int::class.javaPrimitiveType) continue
                XposedBridge.hookMethod(m, object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: XC_MethodHook.MethodHookParam) {
                        if (on(key)) param.setResult(value)
                    }
                })
                XposedBridge.log(TAG + "hooked " + cls + "." + name + m.parameterCount)
            }
        } catch (t: Throwable) {
            XposedBridge.log(TAG + "no " + cls + "." + name + ": " + t)
        }
    }

    /** Hooks every void method of that name and skips it. */
    private fun hookVoid(cl: ClassLoader?, cls: String, name: String, key: String) {
        try {
            val c = Class.forName(cls, false, cl)
            for (m in c.getDeclaredMethods()) {
                if (m.name != name || m.returnType.name != "void") continue   // void.class
                XposedBridge.hookMethod(m, object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: XC_MethodHook.MethodHookParam) {
                        if (on(key)) param.setResult(null)
                    }
                })
                XposedBridge.log(TAG + "hooked " + cls + "." + name + m.parameterCount)
            }
        } catch (t: Throwable) {
            XposedBridge.log(TAG + "no " + cls + "." + name + ": " + t)
        }
    }

    companion object {
        private const val CONFIG = "/data/adb/packageme/hook.json"
        private const val TAG = "[PackageMe] "

        private var cfg: JSONObject = JSONObject()
        private var cfgAt: Long = 0

        @Synchronized
        private fun on(key: String): Boolean {
            val now = System.currentTimeMillis()
            if (now - cfgAt > 3000) {
                cfgAt = now
                try {
                    val f = File(CONFIG)
                    if (f.exists()) {
                        val buf = ByteArray(f.length().toInt())
                        val inp = FileInputStream(f)
                        try {
                            val n = inp.read(buf)
                            if (n > 0) cfg = JSONObject(String(buf, 0, n, Charsets.UTF_8))
                        } finally { inp.close() }
                    }
                } catch (ignored: Throwable) { }
            }
            return cfg.optBoolean("master", false) && cfg.optBoolean(key, false)
        }
    }
}
