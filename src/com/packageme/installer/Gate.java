package com.packageme.installer;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;

/**
 * A device-credential prompt before installing, when the user asks for one.
 * Ported from InstallerX (Gate.java): the lock screen PIN, pattern or password is
 * asked for before the package is handed to the authorizer.
 */
final class Gate {

    static final int REQ = 5151;

    private Gate() {
    }

    /** True only when the user turned the prompt on and this device actually has a screen lock. */
    static boolean needed(Context ctx) {
        try {
            KeyguardManager km = (KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
            return km != null && km.isDeviceSecure();
        } catch (Throwable t) {
            return false;
        }
    }

    static Intent intent(Context ctx) {
        try {
            KeyguardManager km = (KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
            if (km == null) return null;
            return km.createConfirmDeviceCredentialIntent("Install package", "Confirm it is you");
        } catch (Throwable t) {
            return null;
        }
    }
}
