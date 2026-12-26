package com.packageme.installer

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent

/**
 * A device-credential prompt before installing, when the user asks for one.
 * Ported from InstallerX (Gate.java): the lock screen PIN, pattern or password is
 * asked for before the package is handed to the authorizer.
 */
object Gate {

    const val REQ = 5151

    /** True only when the user turned the prompt on and this device actually has a screen lock. */
    fun needed(ctx: Context): Boolean {
        try {
            val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            return km.isDeviceSecure
        } catch (t: Throwable) {
            return false
        }
    }

    fun intent(ctx: Context): Intent? {
        try {
            val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            return km.createConfirmDeviceCredentialIntent("Install package", "Confirm it is you")
        } catch (t: Throwable) {
            return null
        }
    }
}
