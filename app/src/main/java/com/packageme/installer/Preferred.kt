package com.packageme.installer

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.IBinder
import java.lang.reflect.Method

/**
 * Makes this app the handler for package files, the way InstallerX Revived does it.
 *
 * There is no public API. The system's own package manager interface is reachable through Shizuku's binder, and
 * two hidden calls do the work: clear every other app's preferred activities for the package-file intent, then
 * register ours. Shizuku runs as the shell user, which is allowed to do this.
 */
object Preferred {

    private const val MIME = "application/vnd.android.package-archive"

    /** Returns "" on success, or the reason it failed. */
    fun setDefault(ctx: android.content.Context, self: ComponentName): String {
        try {
            val system = Class.forName("rikka.shizuku.Shizuku")
                .getMethod("getBinder").invoke(null) as IBinder?
                ?: return "Shizuku is not running"

            /* Shizuku hands over the system-server binder, not a service: ask it for "package" the way
               ServiceManager would, then wrap the answer so the call runs as the shell user. */
            val data = android.os.Parcel.obtain()
            val reply = android.os.Parcel.obtain()
            var service: IBinder? = null
            try {
                data.writeInterfaceToken("android.os.IServiceManager")
                data.writeString("package")
                system.transact(1 /* GET_SERVICE_TRANSACTION */, data, reply, 0)
                service = reply.readStrongBinder()
            } finally {
                reply.recycle()
                data.recycle()
            }
            if (service == null) return "The package manager is not reachable"

            val wrapped = Class.forName("rikka.shizuku.ShizukuBinderWrapper")
                .getConstructor(IBinder::class.java).newInstance(service) as IBinder
            val pm = Class.forName("android.content.pm.IPackageManager\$Stub")
                .getMethod("asInterface", IBinder::class.java).invoke(null, wrapped)
                ?: return "The package manager is not reachable"

            val userId = android.os.Process.myUid() / 100000

            val actions = arrayOf(Intent.ACTION_VIEW, Intent.ACTION_INSTALL_PACKAGE)
            for (action in actions) {
                val probe = Intent(action)
                probe.addCategory(Intent.CATEGORY_DEFAULT)
                probe.setDataAndType(android.net.Uri.parse("content://x/y.apk"), MIME)
                /* the app's own package manager can answer this without privileges */
                val list = appResolve(ctx, action)
                val names = java.util.ArrayList<ComponentName>()
                if (list != null) {
                    for (ri in list) {
                        if (ri.activityInfo == null) continue
                        val pkg = ri.activityInfo.packageName
                        if (pkg != self.packageName && "android" != pkg) clear(pm, pkg, userId)
                        names.add(ComponentName(pkg, ri.activityInfo.name))
                    }
                }
                val filter = IntentFilter()
                filter.addAction(action)
                filter.addCategory(Intent.CATEGORY_DEFAULT)
                try {
                    filter.addDataType(MIME)
                } catch (ignored: Throwable) {
                }
                val match = IntentFilter.MATCH_CATEGORY_TYPE or IntentFilter.MATCH_ADJUSTMENT_MASK

                val added = add(pm, filter, match, names.toTypedArray(), self, userId)
                if (!added) return "The system refused to register $action"
            }
            return ""
        } catch (t: Throwable) {
            return t.message.toString()
        }
    }

    private fun appResolve(c: android.content.Context, action: String): List<android.content.pm.ResolveInfo>? {
        try {
            val i = Intent(action)
            i.addCategory(Intent.CATEGORY_DEFAULT)
            i.setDataAndType(android.net.Uri.parse("content://x/y.apk"), MIME)
            return c.packageManager.queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY)
        } catch (t: Throwable) {
            return null
        }
    }

    /** Used by the root helper: the service comes straight from ServiceManager, no Shizuku involved. */
    fun rootPackageManager(): Any? {
        val binder = Class.forName("android.os.ServiceManager")
            .getMethod("getService", String::class.java).invoke(null, "package") as IBinder?
            ?: return null
        return Class.forName("android.content.pm.IPackageManager\$Stub")
            .getMethod("asInterface", IBinder::class.java).invoke(null, binder)
    }

    private fun clear(pm: Any, pkg: String, userId: Int) {
        try {
            val m = pm.javaClass.getMethod("clearPackagePreferredActivities", String::class.java, Int::class.java)
            m.invoke(pm, pkg, userId)
            Journal.add("cleared preferred activities of $pkg")
        } catch (t: Throwable) {
            try {
                val m2 = pm.javaClass.getMethod("clearPackagePreferredActivities", String::class.java)
                m2.invoke(pm, pkg)
            } catch (ignored: Throwable) {
            }
        }
    }

    private fun add(
        pm: Any,
        filter: IntentFilter,
        match: Int,
        set: Array<ComponentName>,
        self: ComponentName,
        userId: Int
    ): Boolean {
        try {
            val m = pm.javaClass.getMethod(
                "addPreferredActivity", IntentFilter::class.java, Int::class.java,
                Array<ComponentName>::class.java, ComponentName::class.java, Int::class.java
            )
            m.invoke(pm, filter, match, set, self, userId)
            Journal.add("registered " + self.flattenToShortString() + " as the package-file handler")
            return true
        } catch (t: Throwable) {
            Journal.add("addPreferredActivity failed: $t")
            return false
        }
    }
}
