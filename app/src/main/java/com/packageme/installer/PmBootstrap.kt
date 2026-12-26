package com.packageme.installer

import android.content.Intent
import android.os.Build
import android.net.Uri
import androidx.activity.ComponentActivity
import com.packageme.installer.ui.InstallerFlow
import com.packageme.installer.ui.Pm
import org.json.JSONObject

/**
 * What both activities need before they can draw: the engine's one-time set-up
 * and the bus that carries its events into the UI.
 */
object PmBootstrap {
    fun start(activity: ComponentActivity): Bus.Sink {
        Journal.init(activity)
        Adb.init(activity)
        try {
            rikka.shizuku.ShizukuProvider.enableMultiProcessSupport(false)
        } catch (t: Throwable) {
        }
        Shell.onShizukuResult { Pm.refreshAuth() }
        Pkg.sweep(activity)
        InstallService.ensureChannels(activity)
        Pm.init(activity.application)
        Pm.refreshApps()

        // Android 13+ will not show the install notification — and the foreground service
        // cannot start — until the user allows notifications. The web build asked here too.
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                if (activity.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    activity.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
                }
            } catch (t: Throwable) {
            }
        }

        val sink =
            Bus.Sink { json ->
                activity.runOnUiThread {
                    try {
                        val e = JSONObject(json)
                        InstallerFlow.onEvent(e)
                        when (e.optString("t")) {
                            "root" -> Pm.refreshAuth()
                            "shizukuState" -> Pm.refreshAuth()
                            "toast" -> Pm.toast(e.optString("msg"))
                            "result" -> {
                                Pm.refreshApps()
                                Pm.refreshAuth()
                            }
                        }
                    } catch (t: Throwable) {
                    }
                }
            }
        Bus.attach(sink)
        return sink
    }

    /** A package shared with, or opened by, PackageMe: the same URIs the picker would have handed over. */
    fun handleIntent(activity: ComponentActivity, i: Intent?) {
        if (i == null) return
        val uris = ArrayList<Uri>()
        when (i.action) {
            Intent.ACTION_VIEW, "android.intent.action.INSTALL_PACKAGE" -> i.data?.let { uris.add(it) }
            Intent.ACTION_SEND -> (i.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri)?.let { uris.add(it) }
            Intent.ACTION_SEND_MULTIPLE -> {
                val l = i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                if (l != null) uris.addAll(l)
            }
        }
        if (uris.isEmpty() && i.clipData != null && i.action != Intent.ACTION_MAIN) {
            val cd = i.clipData
            if (cd != null) {
                for (k in 0 until cd.itemCount) cd.getItemAt(k).uri?.let { uris.add(it) }
            }
        }
        if (uris.isNotEmpty()) InstallerFlow.analyze(activity, uris)
    }
}
