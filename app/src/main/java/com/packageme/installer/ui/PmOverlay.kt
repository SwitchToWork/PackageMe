package com.packageme.installer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.packageme.installer.ui.screens.DownloadSheet
import com.packageme.installer.ui.screens.InstallSheet
import com.packageme.installer.ui.screens.ProgressSheet
import com.packageme.installer.ui.screens.ResultSheet
import com.packageme.installer.ui.theme.PackageMeTheme
import com.packageme.installer.ui.theme.PebblePalette

/**
 * The floating window: just the install sheet over a dim, the way the web build's
 * `?overlay=1` page worked. When there is nothing left to show the window closes
 * and the user lands back in the app they came from.
 */
@Composable
fun PmOverlay(onClose: () -> Unit) {
    val context = LocalContext.current
    val dark =
        when (PmPrefs.theme) {
            "light" -> false
            "dark" -> true
            "pitch" -> true
            else -> PmPrefs.isNight(context)
        }
    val pitch = PmPrefs.theme == "pitch"
    val accent = PebblePalette.hex(PmPrefs.accent)

    PackageMeTheme(dark = dark, pitchBlack = pitch, accent = accent, font = PmPrefs.font) {
        var appeared by remember { mutableStateOf(false) }
        val showing = InstallerFlow.sheetOpen || InstallerFlow.activeId != null || InstallerFlow.result != null || InstallerFlow.dlActive
        if (showing) appeared = true

        LaunchedEffect(showing, appeared) {
            if (appeared && !showing && !InstallerFlow.analyzing) onClose()
        }

        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))) {
            if (InstallerFlow.sheetOpen) {
                InstallSheet()
            }
            if (InstallerFlow.activeId != null) {
                ProgressSheet()
            }
            if (InstallerFlow.dlActive) {
                DownloadSheet()
            }
            InstallerFlow.result?.let { r ->
                ResultSheet(r) { InstallerFlow.result = null }
            }
        }
    }
}
