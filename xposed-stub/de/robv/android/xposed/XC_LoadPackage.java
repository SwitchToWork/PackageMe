package de.robv.android.xposed;

public final class XC_LoadPackage {
    public static final class LoadPackageParam {
        public String packageName;
        public ClassLoader classLoader;
        public boolean isFirstApplication;
        public Object appInfo;
    }
}
