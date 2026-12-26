package de.robv.android.xposed

/** Compile-time stub of the Xposed API. The real classes come from LSPosed at runtime. */
abstract class XC_MethodHook {

    @Throws(Throwable::class)
    protected open fun beforeHookedMethod(param: MethodHookParam) { }

    @Throws(Throwable::class)
    protected open fun afterHookedMethod(param: MethodHookParam) { }

    /** Returned by the hook helpers; the real class lives in the framework. */
    inner class Unhook {
        fun unhook() { }
    }

    class MethodHookParam {
        @JvmField
        var method: java.lang.reflect.Member? = null
        @JvmField
        var thisObject: Any? = null
        @JvmField
        var args: Array<Any?>? = null

        /* the Java fields are called result / throwable; the backing names are kept apart from the
           accessors so Kotlin does not generate clashing getResult/setResult methods of its own */
        private var res: Any? = null
        private var thr: Throwable? = null

        fun getResult(): Any? { return res }
        fun setResult(r: Any?) { this.res = r }
        fun getThrowable(): Throwable? { return thr }
        fun setThrowable(t: Throwable?) { this.thr = t }
        @Throws(Throwable::class)
        fun getResultOrThrowable(): Any? {
            if (thr != null) throw thr!!
            return res
        }
    }
}
