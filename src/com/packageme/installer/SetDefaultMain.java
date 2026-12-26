package com.packageme.installer;

import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.IBinder;

/**
 * Runs as root through app_process, so it can call the hidden package-manager methods that a normal app may not.
 *
 *   app_process -Djava.class.path=<apk> /system/bin com.packageme.installer.SetDefaultMain <package> <activity>
 *
 * Same two calls InstallerX Revived makes: clear every other handler, then register ours.
 */
public final class SetDefaultMain {

    private static final String MIME = "application/vnd.android.package-archive";

    public static void main(String[] args) {
        try {
            String pkg = args.length > 0 ? args[0] : "com.packageme.installer";
            String cls = args.length > 1 ? args[1] : "com.packageme.installer.MainActivity";
            ComponentName self = new ComponentName(pkg, cls);

            Object pm = Preferred.rootPackageManager();
            if (pm == null) { System.out.println("failed: no package service"); return; }

            int userId = 0;
            for (String action : new String[]{Intent.ACTION_VIEW, Intent.ACTION_INSTALL_PACKAGE}) {
                IntentFilter filter = new IntentFilter();
                filter.addAction(action);
                filter.addCategory(Intent.CATEGORY_DEFAULT);
                try { filter.addDataType(MIME); } catch (Throwable ignored) { }
                int match = IntentFilter.MATCH_CATEGORY_TYPE | IntentFilter.MATCH_ADJUSTMENT_MASK;

                /* clear whatever is set now, for our own package and for the usual suspects */
                String[] others = {"com.google.android.packageinstaller", "com.android.packageinstaller",
                        "com.samsung.android.packageinstaller", pkg};
                for (String o : others) {
                    try {
                        pm.getClass().getMethod("clearPackagePreferredActivities", String.class, int.class)
                                .invoke(pm, o, userId);
                        System.out.println("cleared " + o);
                    } catch (Throwable t) { System.out.println("clear failed " + o + ": " + t); }
                }
                try {
                    pm.getClass().getMethod("addPreferredActivity", IntentFilter.class, int.class,
                            ComponentName[].class, ComponentName.class, int.class)
                            .invoke(pm, filter, match, new ComponentName[]{self}, self, userId);
                    System.out.println("added " + action);
                } catch (Throwable t) { System.out.println("add failed " + action + ": " + t); }
            }
            System.out.println("done");
        } catch (Throwable t) {
            System.out.println("failed: " + t);
        }
    }
}
