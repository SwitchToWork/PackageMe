package com.packageme.installer.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleDivider
import com.packageme.installer.ui.pebble.PebbleGroup
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scroll = rememberScrollState()
    var taps by remember { mutableStateOf(0) }
    var lastTap by remember { mutableStateOf(0L) }
    var showLogin by remember { mutableStateOf(false) }
    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "About", eyebrow = "PackageMe 1.7.111", onBack = onBack)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(horizontal = PebbleDim.gutter)
                    .padding(bottom = 40.dp),
            ) {
                PebbleCard {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        Text("PackageMe", style = PebbleType.title, color = pebble.ink)
                        Text(
                            "A lightweight package installer for Android — small, fast, and free of the usual clutter.",
                            style = PebbleType.body,
                            color = pebble.muted,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Version 1.7.111",
                            style = PebbleType.label,
                            color = pebble.muted,
                            modifier = Modifier.clickable {
                                // Seven taps in a row open the Hall of Fame admin login (the web UI did the same).
                                val now = System.currentTimeMillis()
                                if (now - lastTap > 2500) taps = 0
                                lastTap = now
                                taps++
                                if (taps >= 7) {
                                    taps = 0
                                    showLogin = true
                                }
                            },
                        )
                    }
                }

                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleGroup(header = "Built by") {
                    PebbleNavRow(
                        title = "BonkerUnkil",
                        subtitle = "Prompt Engineering, Android Debugging, UI/UX Design",
                        icon = Icons.Rounded.Favorite,
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleNavRow(
                        title = "WorkFluently",
                        subtitle = "Owned by WorkFluently · @WorkFluentAgency",
                        icon = Icons.Rounded.Info,
                    )
                }

                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleGroup(header = "Built on the shoulders of") {
                    PebbleNavRow(
                        title = "InstallerX Revived and InstallerX",
                        subtitle = "by Rosan (GPL-3.0)",
                        icon = Icons.Rounded.Policy,
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleNavRow(
                        title = "Universal Android Debloater list",
                        subtitle = "by the Universal-Debloater-Alliance",
                        icon = Icons.Rounded.Policy,
                    )
                }

                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleCard {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        Text("Licence", style = PebbleType.row, color = pebble.ink)
                        Text("GPL-3.0. See LICENSE in the repository.", style = PebbleType.body, color = pebble.muted)
                    }
                }
            }
        }
    }

    if (showLogin) {
        FameAdminLogin(
            onDone = { ok ->
                showLogin = false
                if (ok) {
                    FameStore.setAdmin(context, true)
                    Pm.toast("Admin access unlocked")
                } else {
                    Pm.toast("Wrong name or password")
                }
            },
            onDismiss = { showLogin = false },
        )
    }
}
