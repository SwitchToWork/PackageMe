package com.packageme.installer

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter

/**
 * Runs as root through app_process, so it can call the hidden package-manager methods that a normal app may not.
 *
 *   app_process -Djava.class.path=<apk> /system/bin com.packageme.installer.SetDefaultMain <package> <activity>
 *
 * Same two calls InstallerX Revived makes: clear every other handler, then register ours.
 */
object SetDefaultMain {

    private const val MIME = "application/vnd.android.package-archive"

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            val pkg = if (args.isNotEmpty()) args[0] else "com.packageme.installer"
            val cls = if (args.size > 1) args[1] else "com.packageme.installer.MainActivity"
            val self = ComponentName(pkg, cls)

            val pm = Preferred.rootPackageManager()
            if (pm == null) {
                println("failed: no package service")
                return
            }

            val userId = 0
            for (action in arrayOf(Intent.ACTION_VIEW, Intent.ACTION_INSTALL_PACKAGE)) {
                val filter = IntentFilter()
                filter.addAction(action)
                filter.addCategory(Intent.CATEGORY_DEFAULT)
                try {
                    filter.addDataType(MIME)
                } catch (ignored: Throwable) {
                }
                val match = IntentFilter.MATCH_CATEGORY_TYPE or IntentFilter.MATCH_ADJUSTMENT_MASK

                /* clear whatever is set now, for our own package and for the usual suspects */
                val others = arrayOf(
                    "com.google.android.packageinstaller", "com.android.packageinstaller",
                    "com.samsung.android.packageinstaller", pkg
                )
                for (o in others) {
                    try {
                        pm.javaClass.getMethod("clearPackagePreferredActivities", String::class.java, Int::class.java)
                            .invoke(pm, o, userId)
                        println("cleared $o")
                    } catch (t: Throwable) {
                        println("clear failed $o: $t")
                    }
                }
                try {
                    pm.javaClass.getMethod(
                        "addPreferredActivity", IntentFilter::class.java, Int::class.java,
                        Array<ComponentName>::class.java, ComponentName::class.java, Int::class.java
                    ).invoke(pm, filter, match, arrayOf(self), self, userId)
                    println("added $action")
                } catch (t: Throwable) {
                    println("add failed $action: $t")
                }
            }
            println("done")
        } catch (t: Throwable) {
            println("failed: $t")
        }
    }
}
