package com.packageme.installer;

/**
 * The floating window PackageMe shows when a package is shared with it or opened from another app.
 *
 * <p>It is the same activity as the main screen, only translucent and pointed at the web UI in
 * "overlay" mode: no splash, no app chrome, just the install sheet over a dim. When the sheet is
 * closed the window finishes, so the user lands back in the app they came from instead of being
 * dropped into PackageMe.
 */
public class OverlayActivity extends MainActivity {

    @Override
    protected boolean isOverlay() {
        return true;
    }
}
