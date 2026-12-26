package com.packageme.installer

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.packageme.installer.ui.PmApp

/**
 * The app's one activity.
 *
 * The web build loaded a WebView and talked to the engine through a JavaScript
 * bridge. The native build draws the same pages in Compose and calls the same
 * engine directly; [Bus] still carries the engine's events, and they arrive here
 * as JSON just as they did in the page.
 */
class MainActivity : ComponentActivity() {
    private var sink: Bus.Sink? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        sink = PmBootstrap.start(this)
        setContent { PmApp() }
        PmBootstrap.handleIntent(this, intent)
    }

    override fun onResume() {
        super.onResume()
        // the overlay attaches its own sink while it is up; take the events back on return
        sink?.let { Bus.attach(it) }
    }

    override fun onDestroy() {
        Bus.detach(sink)
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        PmBootstrap.handleIntent(this, intent)
    }
}
