package com.packageme.installer

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * The share / open-with entry point.
 *
 * In the web build this was a floating transparent WebView window. The native
 * build hands the intent straight to [MainActivity], which already knows how to
 * analyse a shared package, and closes itself.
 */
class OverlayActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val i = Intent(this, MainActivity::class.java).setAction(intent.action)
        i.data = intent.data
        i.putExtras(intent)
        try {
            startActivity(i)
        } catch (t: Throwable) {
        }
        finish()
    }
}
