package com.packageme.installer;

import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.IBinder;

import java.lang.reflect.Method;

/**
 * Makes this app the handler for package files, the way InstallerX Revived does it.
 *
 * There is no public API. The system's own package manager interface is reachable through Shizuku's binder, and
 * two hidden calls do the work: clear every other app's preferred activities for the package-file intent, then
 * register ours. Shizuku runs as the shell user, which is allowed to do this.
 */
final class Preferred {

    private static final String MIME = "application/vnd.android.package-archive";

    /** Returns "" on success, or the reason it failed. */
    static String setDefault(android.content.Context ctx, ComponentName self) {
        try {
            IBinder system = (IBinder) Class.forName("rikka.shizuku.Shizuku")
                    .getMethod("getBinder").invoke(null);
            if (system == null) return "Shizuku is not running";

            /* Shizuku hands over the system-server binder, not a service: ask it for "package" the way
               ServiceManager would, then wrap the answer so the call runs as the shell user. */
            android.os.Parcel data = android.os.Parcel.obtain();
            android.os.Parcel reply = android.os.Parcel.obtain();
            IBinder service = null;
            try {
                data.writeInterfaceToken("android.os.IServiceManager");
                data.writeString("package");
                system.transact(1 /* GET_SERVICE_TRANSACTION */, data, reply, 0);
                service = reply.readStrongBinder();
            } finally { reply.recycle(); data.recycle(); }
            if (service == null) return "The package manager is not reachable";

            IBinder wrapped = (IBinder) Class.forName("rikka.shizuku.ShizukuBinderWrapper")
                    .getConstructor(IBinder.class).newInstance(service);
            Object pm = Class.forName("android.content.pm.IPackageManager$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, wrapped);
            if (pm == null) return "The package manager is not reachable";

            int userId = android.os.Process.myUid() / 100000;

            String[] actions = {Intent.ACTION_VIEW, Intent.ACTION_INSTALL_PACKAGE};
            for (String action : actions) {
                Intent probe = new Intent(action);
                probe.addCategory(Intent.CATEGORY_DEFAULT);
                probe.setDataAndType(android.net.Uri.parse("content://x/y.apk"), MIME);
                /* the app's own package manager can answer this without privileges */
                java.util.List<android.content.pm.ResolveInfo> list = appResolve(ctx, action);
                java.util.ArrayList<ComponentName> names = new java.util.ArrayList<ComponentName>();
                if (list != null) {
                    for (android.content.pm.ResolveInfo ri : list) {
                        if (ri.activityInfo == null) continue;
                        String pkg = ri.activityInfo.packageName;
                        if (!pkg.equals(self.getPackageName()) && !"android".equals(pkg)) clear(pm, pkg, userId);
                        names.add(new ComponentName(pkg, ri.activityInfo.name));
                    }
                }
                IntentFilter filter = new IntentFilter();
                filter.addAction(action);
                filter.addCategory(Intent.CATEGORY_DEFAULT);
                try { filter.addDataType(MIME); } catch (Throwable ignored) { }
                int match = IntentFilter.MATCH_CATEGORY_TYPE | IntentFilter.MATCH_ADJUSTMENT_MASK;

                boolean added = add(pm, filter, match, names.toArray(new ComponentName[0]), self, userId);
                if (!added) return "The system refused to register " + action;
            }
            return "";
        } catch (Throwable t) {
            return String.valueOf(t.getMessage());
        }
    }

    private static java.util.List<android.content.pm.ResolveInfo> appResolve(android.content.Context c, String action) {
        try {
            Intent i = new Intent(action);
            i.addCategory(Intent.CATEGORY_DEFAULT);
            i.setDataAndType(android.net.Uri.parse("content://x/y.apk"), MIME);
            return c.getPackageManager().queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY);
        } catch (Throwable t) { return null; }
    }

    /** Used by the root helper: the service comes straight from ServiceManager, no Shizuku involved. */
    static Object rootPackageManager() throws Exception {
        IBinder binder = (IBinder) Class.forName("android.os.ServiceManager")
                .getMethod("getService", String.class).invoke(null, "package");
        if (binder == null) return null;
        return Class.forName("android.content.pm.IPackageManager$Stub")
                .getMethod("asInterface", IBinder.class).invoke(null, binder);
    }

    private static void clear(Object pm, String pkg, int userId) {
        try {
            Method m = pm.getClass().getMethod("clearPackagePreferredActivities", String.class, int.class);
            m.invoke(pm, pkg, userId);
            Journal.add("cleared preferred activities of " + pkg);
        } catch (Throwable t) {
            try {
                Method m2 = pm.getClass().getMethod("clearPackagePreferredActivities", String.class);
                m2.invoke(pm, pkg);
            } catch (Throwable ignored) { }
        }
    }

    private static boolean add(Object pm, IntentFilter filter, int match, ComponentName[] set,
                               ComponentName self, int userId) {
        try {
            Method m = pm.getClass().getMethod("addPreferredActivity", IntentFilter.class, int.class,
                    ComponentName[].class, ComponentName.class, int.class);
            m.invoke(pm, filter, match, set, self, userId);
            Journal.add("registered " + self.flattenToShortString() + " as the package-file handler");
            return true;
        } catch (Throwable t) {
            Journal.add("addPreferredActivity failed: " + t);
            return false;
        }
    }
}
