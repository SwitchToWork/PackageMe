package com.packageme.installer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.packageme.installer.ui.InstallerFlow
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.PmApp
import org.json.JSONObject

/**
 * The app's one activity.
 *
 * The web build loaded a WebView and talked to the engine through a JavaScript
 * bridge. The native build draws the same pages in Compose and calls the same
 * engine directly; [Bus] still carries the engine's events, and they arrive here
 * as JSON just as they did in the page.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        Journal.init(this)
        Adb.init(this)
        try {
            rikka.shizuku.ShizukuProvider.enableMultiProcessSupport(false)
        } catch (t: Throwable) {
        }
        Shell.onShizukuResult { granted ->
            Pm.refreshAuth()
        }
        Pkg.sweep(this)
        InstallService.ensureChannels(this)
        Pm.init(application)
        Pm.refreshApps()

        Bus.attach(
            Bus.Sink { json ->
                runOnUiThread {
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
            },
        )

        setContent { PmApp() }

        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** A package shared with, or opened by, PackageMe: the same URIs the picker would have handed over. */
    private fun handleIntent(i: Intent?) {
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
        if (uris.isNotEmpty()) InstallerFlow.analyze(this, uris)
    }
}
