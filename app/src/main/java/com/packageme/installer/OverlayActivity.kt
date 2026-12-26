package com.packageme.installer

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.packageme.installer.ui.PmOverlay

/**
 * The floating window PackageMe shows when a package is shared with it or opened
 * from another app — the web build's OverlayActivity.
 *
 * It is translucent: only the install sheet sits over a dim, on top of the app
 * the user came from. When the sheet is closed the window finishes, so they land
 * back in that app instead of being dropped into PackageMe.
 */
class OverlayActivity : ComponentActivity() {
    private var sink: Bus.Sink? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        try {
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        } catch (t: Throwable) {
        }

        sink = PmBootstrap.start(this)
        setContent { PmOverlay(onClose = { finish() }) }
        PmBootstrap.handleIntent(this, intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        PmBootstrap.handleIntent(this, intent)
    }

    override fun onDestroy() {
        Bus.detach(sink)
        super.onDestroy()
    }
}
