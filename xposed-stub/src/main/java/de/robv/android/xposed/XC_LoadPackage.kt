package de.robv.android.xposed

class XC_LoadPackage {
    class LoadPackageParam {
        @JvmField
        var packageName: String? = null
        @JvmField
        var classLoader: ClassLoader? = null
        @JvmField
        var isFirstApplication: Boolean = false
        @JvmField
        var appInfo: Any? = null
    }
}
