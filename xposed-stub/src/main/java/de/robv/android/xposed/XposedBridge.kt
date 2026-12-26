package de.robv.android.xposed

object XposedBridge {

    @JvmStatic
    fun log(text: String) { }

    @JvmStatic
    fun log(t: Throwable) { }

    @JvmStatic
    fun hookMethod(method: java.lang.reflect.Member, callback: XC_MethodHook): java.lang.reflect.Member {
        return method
    }

    @JvmStatic
    fun hookAllMethods(hookClass: Class<*>, methodName: String, callback: XC_MethodHook): Set<XC_MethodHook.Unhook>? {
        return null
    }

    @JvmStatic
    fun hookAllConstructors(hookClass: Class<*>, callback: XC_MethodHook): Set<XC_MethodHook.Unhook>? {
        return null
    }
}
