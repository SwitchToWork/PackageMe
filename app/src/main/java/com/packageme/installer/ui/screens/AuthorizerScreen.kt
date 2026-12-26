package com.packageme.installer.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.packageme.installer.Shell
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.PmPrefs
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleDivider
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebblePrimaryButton
import com.packageme.installer.ui.pebble.PebbleTone
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.pebble.PebbleBadge
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble

private data class Mode(val id: String, val name: String, val sub: String)

private val MODES =
    listOf(
        Mode("auto", "Automatic", "Shizuku first, then Root"),
        Mode("root", "Root", "Runs su — silent installs, system apps, downgrades"),
        Mode("shizuku", "Shizuku", "Shizuku's shell — silent installs without root"),
        Mode("adb", "Wireless debugging", "The app's own adb connection over Wi-Fi"),
        Mode("system", "System installer", "The Android package installer, with its dialog"),
        Mode("dhizuku", "Dhizuku", "Device-owner delegation — not in this build"),
    )

@Composable
fun AuthorizerScreen(onBack: () -> Unit, onAdb: () -> Unit = {}) {
    val context = LocalContext.current
    val auth = Pm.auth
    var busy by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()

    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "Authorizer", eyebrow = "Who installs the package", onBack = onBack)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(horizontal = PebbleDim.gutter)
                    .padding(bottom = 40.dp),
            ) {
                PebbleCard {
                    MODES.forEachIndexed { i, m ->
                        val on = PmPrefs.mode == m.id
                        val ready =
                            when (m.id) {
                                "auto" -> auth.root == "yes" || auth.shizukuGranted
                                "root" -> auth.root == "yes"
                                "shizuku" -> auth.shizukuGranted
                                "system" -> auth.canInstall
                                else -> true
                            }
                        PebbleNavRow(
                            title = m.name,
                            subtitle = m.sub,
                            icon =
                                when (m.id) {
                                    "auto" -> Icons.Rounded.Bolt
                                    "root" -> Icons.Rounded.AdminPanelSettings
                                    "shizuku" -> Icons.Rounded.Bolt
                                    "adb" -> Icons.Rounded.Terminal
                                    "dhizuku" -> Icons.Rounded.PhoneAndroid
                                    else -> Icons.Rounded.PhoneAndroid
                                },
                            trailing = {
                                PebbleBadge(
                                    text = if (on) "Selected" else if (ready) "Ready" else "Set up",
                                    tone = if (on) PebbleTone.Accent else if (ready) PebbleTone.Ok else PebbleTone.Quiet,
                                )
                            },
                            onClick = { PmPrefs.updateMode(m.id) },
                        )
                        if (i < MODES.lastIndex) PebbleDivider(startInset = PebbleDim.cardPad)
                    }
                }

                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleCard {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        Text("Silent install check", style = PebbleType.row, color = pebble.ink)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "System app: ${if (auth.privileged) "yes" else "no"} · INSTALL_PACKAGES: ${if (auth.installGranted) "granted" else "not granted"}",
                            style = PebbleType.body,
                            color = pebble.muted,
                        )
                        Text(
                            if (auth.privileged) "This build holds INSTALL_PACKAGES, so installs need no dialog."
                            else "Flash the PackageMe module once to give this app INSTALL_PACKAGES.",
                            style = PebbleType.body,
                            color = pebble.muted,
                        )
                    }
                }

                Spacer(Modifier.height(PebbleDim.groupGap))

                PebblePrimaryButton(
                    text = if (busy) "Checking…" else "Check root access",
                    enabled = !busy,
                    onClick = {
                        busy = true
                        Thread {
                            Shell.rootAvailable(true)
                            busy = false
                            Pm.refreshAuth()
                        }.start()
                    },
                )

                Spacer(Modifier.height(10.dp))

                if (!auth.canInstall) {
                    PebblePrimaryButton(
                        text = "Allow installing apps",
                        onClick = {
                            try {
                                context.startActivity(
                                    android.content.Intent(
                                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        android.net.Uri.parse("package:" + context.packageName),
                                    ),
                                )
                            } catch (t: Throwable) {
                                Pm.toast("Could not open the setting")
                            }
                        },
                    )
                    Spacer(Modifier.height(10.dp))
                }

                PebblePrimaryButton(
                    text = "Wireless debugging setup",
                    onClick = onAdb,
                )

                Spacer(Modifier.height(10.dp))

                if (auth.shizukuLib && auth.shizukuRunning && !auth.shizukuGranted) {
                    PebblePrimaryButton(
                        text = "Allow Shizuku access",
                        onClick = {
                            Shell.shizukuRequest()
                            Pm.refreshAuth()
                        },
                    )
                } else if (!auth.shizukuLib) {
                    Text(
                        "Shizuku libraries are not bundled in this build.",
                        style = PebbleType.caption,
                        color = pebble.muted,
                        modifier = Modifier.padding(4.dp),
                    )
                } else if (!auth.shizukuRunning) {
                    Text(
                        "Start the Shizuku service first, then return here.",
                        style = PebbleType.caption,
                        color = pebble.muted,
                        modifier = Modifier.padding(4.dp),
                    )
                }
            }
        }
    }
}
