package com.packageme.installer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.PmPrefs
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleDivider
import com.packageme.installer.ui.pebble.PebbleGroup
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebbleSegmented
import com.packageme.installer.ui.pebble.PebbleSheet
import com.packageme.installer.ui.pebble.PebbleToggleRow
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.AppFont
import com.packageme.installer.ui.theme.PebblePalette
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble

private val ACCENTS =
    listOf(
        "" to "Sage",
        "#1B6EF3" to "Blue",
        "#8B5CF6" to "Purple",
        "#12B76A" to "Green",
        "#EC4899" to "Pink",
        "#F59E0B" to "Amber",
    )

@Composable
fun SettingsScreen(
    onAuthorizer: () -> Unit,
    onDebloat: () -> Unit,
    onAbout: () -> Unit,
    onLogs: () -> Unit,
) {
    var sheet by remember { mutableStateOf<String?>(null) }
    var showServers by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()

    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "Settings", eyebrow = "Installing · Appearance · Network · Advanced")
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(horizontal = PebbleDim.gutter)
                    .padding(bottom = PebbleDim.navClearance),
            ) {
                PebbleGroup(header = "Installing") {
                    PebbleNavRow(
                        title = "Authorizer",
                        subtitle = "Who installs the package",
                        icon = Icons.Rounded.Security,
                        trailing = { PebblePill(text = PmPrefs.mode.replaceFirstChar { it.uppercase() }, selected = false, onClick = onAuthorizer) },
                        onClick = onAuthorizer,
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleNavRow(
                        title = "Debloater",
                        subtitle = "The Universal Android Debloater list",
                        icon = Icons.Rounded.DeleteSweep,
                        chevron = true,
                        onClick = onDebloat,
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleNavRow(
                        title = "Logs",
                        subtitle = "What the installer did",
                        icon = Icons.Rounded.Bolt,
                        chevron = true,
                        onClick = onLogs,
                    )
                }

                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleGroup(header = "Appearance", footer = "Pebble's sage palette is the app's own; an accent re-tints the page without changing the system.") {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        Text("Theme", style = PebbleType.label, color = pebble.muted)
                        Spacer(Modifier.height(8.dp))
                        val themes = listOf("system" to "System", "light" to "Light", "dark" to "Dark", "pitch" to "Pitch black")
                        PebbleSegmented(
                            options = themes.map { it.second },
                            selected = themes.indexOfFirst { it.first == PmPrefs.theme }.coerceAtLeast(0),
                            onSelect = { PmPrefs.updateTheme(themes[it].first) },
                        )
                    }
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        Text("Accent", style = PebbleType.label, color = pebble.muted)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ACCENTS.forEach { (hex, name) ->
                                val c = PebblePalette.hex(hex) ?: PebblePalette.sage(pebble.dark).accent
                                val on = PmPrefs.accent == hex
                                Box(
                                    Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .clickable { PmPrefs.updateAccent(hex) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (on) {
                                        Box(Modifier.size(14.dp).clip(CircleShape).background(Color.White))
                                    }
                                }
                            }
                        }
                    }
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleNavRow(
                        title = "Font",
                        subtitle = PmPrefs.font.label,
                        icon = Icons.Rounded.FontDownload,
                        chevron = true,
                        onClick = { sheet = "font" },
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleNavRow(
                        title = "Language",
                        subtitle = if (PmPrefs.lang == "auto") "Device language" else PmPrefs.lang,
                        icon = Icons.Rounded.Language,
                        chevron = true,
                        onClick = { sheet = "lang" },
                    )
                }

                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleGroup(header = "Network and notifications") {
                    PebbleToggleRow(
                        icon = Icons.Rounded.Wifi,
                        title = "Allow network access",
                        subtitle = "Needed to install from a link",
                        checked = PmPrefs.netAllowed,
                        onCheckedChange = { PmPrefs.updateNetAllowed(it) },
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleNavRow(
                        title = "Servers",
                        subtitle = "Pick the sync server · ${com.packageme.installer.ui.SyncServers.byId(PmPrefs.serverSelected).name}",
                        icon = Icons.Rounded.Dns,
                        chevron = true,
                        onClick = { showServers = true },
                    )
                }

                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleGroup(header = "More") {
                    PebbleNavRow(
                        title = "About",
                        subtitle = "PackageMe 1.7.111",
                        icon = Icons.Rounded.Info,
                        chevron = true,
                        onClick = onAbout,
                    )
                }
            }
        }
    }

    if (showServers) {
        ServerPanel { showServers = false }
    }

    when (sheet) {
        "font" ->
            PebbleSheet(onDismiss = { sheet = null }, title = "Font", subtitle = "The face the whole app is set in") {
                Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
                    PebbleCard {
                        AppFont.entries.forEachIndexed { i, f ->
                            PebbleNavRow(
                                title = f.label,
                                subtitle = if (f == AppFont.ONEGIT) "Pebble's own face — the default" else null,
                                icon = Icons.Rounded.ColorLens,
                                trailing = if (PmPrefs.font == f) ({ PebblePill(text = "On", selected = true, onClick = { PmPrefs.updateFont(f) }) }) else null,
                                onClick = {
                                    PmPrefs.updateFont(f)
                                    sheet = null
                                },
                            )
                            if (i < AppFont.entries.lastIndex) PebbleDivider(startInset = PebbleDim.cardPad)
                        }
                    }
                }
            }
        "lang" ->
            PebbleSheet(onDismiss = { sheet = null }, title = "Language") {
                Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
                    PebbleCard {
                        listOf(
                            "auto" to "Device language",
                            "en" to "English",
                            "hi" to "हिन्दी",
                            "es" to "Español",
                            "de" to "Deutsch",
                            "ja" to "日本語",
                            "zh" to "简体中文",
                            "tr" to "Türkçe",
                            "ko" to "한국어",
                        ).forEach { (code, label) ->
                            PebbleNavRow(
                                title = label,
                                trailing = if (PmPrefs.lang == code) ({ PebblePill(text = "On", selected = true, onClick = { PmPrefs.updateLang(code) }) }) else null,
                                onClick = {
                                    PmPrefs.updateLang(code)
                                    sheet = null
                                },
                            )
                        }
                    }
                }
            }
    }
}
