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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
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
import com.packageme.installer.ui.Profiles
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleDivider
import com.packageme.installer.ui.pebble.PebbleGroup
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebblePrimaryButton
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
        "" to "Blue",
        "#8B5CF6" to "Purple",
        "#12B76A" to "Green",
        "#EC4899" to "Pink",
        "#F59E0B" to "Amber",
        "#4C6B2F" to "Sage",
    )

@Composable
fun SettingsScreen(
    onAuthorizer: () -> Unit,
    onDebloat: () -> Unit,
    onAbout: () -> Unit,
    onLogs: () -> Unit,
    onProfiles: () -> Unit,
    onUninstall: () -> Unit,
    onUpdates: () -> Unit,
    onBlacklist: () -> Unit,
    onSystem: () -> Unit,
    onDownloads: () -> Unit = {},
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
                        title = "Profiles",
                        subtitle = "How packages are installed · ${Profiles.active().name} active",
                        icon = Icons.Rounded.Tune,
                        chevron = true,
                        onClick = onProfiles,
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleNavRow(
                        title = "Blacklist",
                        subtitle = "Packages that are never installed",
                        icon = Icons.Rounded.Block,
                        chevron = true,
                        onClick = onBlacklist,
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleNavRow(
                        title = "Uninstall apps",
                        subtitle = "Through your authorizer, no Android dialog",
                        icon = Icons.Rounded.DeleteOutline,
                        chevron = true,
                        onClick = onUninstall,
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

                PebbleGroup(header = "Install mode", footer = "Dialog reviews the app first; Automatic installs with the progress sheet; Notification installs in the background; Silent installs with no panel at all.") {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        val modes = listOf("dialog" to "Dialog", "automatic" to "Automatic", "notification" to "Notification", "silent" to "Silent")
                        PebbleSegmented(
                            options = modes.map { it.second },
                            selected = modes.indexOfFirst { it.first == PmPrefs.installMode }.coerceAtLeast(0),
                            onSelect = { PmPrefs.updateInstallMode(modes[it].first) },
                        )
                    }
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleToggleRow(
                        icon = Icons.Rounded.Lock,
                        title = "Ask for device unlock",
                        subtitle = "Confirm with the screen lock before installing",
                        checked = PmPrefs.gate,
                        onCheckedChange = { PmPrefs.updateGate(it) },
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleToggleRow(
                        icon = Icons.Rounded.Info,
                        title = "Show file path in the dialog",
                        subtitle = "The full path of the package being installed",
                        checked = PmPrefs.showPath,
                        onCheckedChange = { PmPrefs.updateShowPath(it) },
                    )
                }

                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleGroup(header = "Appearance", footer = "Pebble's sage palette is the app's own; an accent re-tints the page without changing the system.") {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        Text("Theme", style = PebbleType.label, color = pebble.muted)
                        Spacer(Modifier.height(8.dp))
                        val themes = listOf("material" to "Material", "system" to "System", "light" to "Light", "dark" to "Dark", "pitch" to "Pitch black")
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
                    PebbleToggleRow(
                        icon = Icons.Rounded.Tune,
                        title = "Centre card",
                        subtitle = "Show sheets as a floating card in the middle instead of a bottom panel",
                        checked = PmPrefs.centreCard,
                        onCheckedChange = { PmPrefs.updateCentreCard(it) },
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleToggleRow(
                        icon = Icons.Rounded.Tune,
                        title = "Smooth animations",
                        subtitle = "Page transitions and loading shimmer",
                        checked = PmPrefs.fancyMotion,
                        onCheckedChange = { PmPrefs.updateFancyMotion(it) },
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

                PebbleGroup(header = "Uninstalling") {
                    PebbleToggleRow(
                        icon = Icons.Rounded.DeleteOutline,
                        title = "Ask before uninstalling",
                        subtitle = "Show a confirmation first",
                        checked = PmPrefs.uninstallAsk,
                        onCheckedChange = { PmPrefs.updateUninstallAsk(it) },
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleToggleRow(
                        icon = Icons.Rounded.DeleteOutline,
                        title = "Keep data by default",
                        subtitle = "Uninstall keeps the app’s data (Root or Shizuku)",
                        checked = PmPrefs.uninstallKeep,
                        onCheckedChange = { PmPrefs.updateUninstallKeep(it) },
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
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleNavRow(
                        title = "VirusTotal key",
                        subtitle = if (PmPrefs.vtKey.isEmpty()) "Optional — the scan works without one" else "Saved on this device",
                        icon = Icons.Rounded.Shield,
                        chevron = true,
                        onClick = { sheet = "vt" },
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleNavRow(
                        title = "Updates",
                        subtitle = "Check ${PmPrefs.updRepo} for a new release",
                        icon = Icons.Rounded.Info,
                        chevron = true,
                        onClick = onUpdates,
                    )
                }

                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleGroup(header = "More") {
                    PebbleNavRow(
                        title = "Downloads",
                        subtitle = "How the releases did (developer)",
                        icon = Icons.Rounded.Info,
                        chevron = true,
                        onClick = onDownloads,
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleNavRow(
                        title = "Backup and restore",
                        subtitle = "Copy your settings, profiles and blacklist to the clipboard",
                        icon = Icons.Rounded.Save,
                        chevron = true,
                        onClick = { sheet = "backup" },
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleNavRow(
                        title = "System integration",
                        subtitle = "Silent installs as a system app",
                        icon = Icons.Rounded.Extension,
                        chevron = true,
                        onClick = onSystem,
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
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
        "backup" -> {
            val context = androidx.compose.ui.platform.LocalContext.current
            PebbleSheet(onDismiss = { sheet = null }, title = "Backup and restore", subtitle = "Settings, profiles and blacklist as JSON") {
                Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
                    PebblePrimaryButton(
                        text = "Copy the backup",
                        onClick = {
                            val json = buildString {
                                append("{\"theme\":\"").append(PmPrefs.theme).append("\",")
                                append("\"accent\":\"").append(PmPrefs.accent).append("\",")
                                append("\"font\":\"").append(PmPrefs.font.storageId).append("\",")
                                append("\"mode\":\"").append(PmPrefs.mode).append("\",")
                                append("\"installMode\":\"").append(PmPrefs.installMode).append("\",")
                                append("\"profiles\":").append(PmPrefs.profilesJson.ifEmpty { "[]" }).append(",")
                                append("\"blacklist\":").append(PmPrefs.blacklistJson.ifEmpty { "{}" })
                                append("}")
                            }
                            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("PackageMe backup", json))
                            Pm.toast("Backup copied")
                        },
                    )
                    Spacer(Modifier.height(10.dp))
                    PebblePill(
                        text = "Restore from the clipboard",
                        onClick = {
                            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                            val text = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() ?: ""
                            try {
                                val o = org.json.JSONObject(text)
                                if (o.has("theme")) PmPrefs.updateTheme(o.optString("theme"))
                                if (o.has("accent")) PmPrefs.updateAccent(o.optString("accent"))
                                if (o.has("font")) PmPrefs.updateFont(com.packageme.installer.ui.theme.AppFont.fromStorage(o.optString("font")))
                                if (o.has("mode")) PmPrefs.updateMode(o.optString("mode"))
                                if (o.has("installMode")) PmPrefs.updateInstallMode(o.optString("installMode"))
                                if (o.has("profiles")) PmPrefs.updateProfiles(o.optJSONArray("profiles")?.toString() ?: "")
                                if (o.has("blacklist")) PmPrefs.updateBlacklist(o.optJSONObject("blacklist")?.toString() ?: "{}")
                                Pm.toast("Settings restored")
                            } catch (t: Throwable) {
                                Pm.toast("That clipboard does not hold a backup")
                            }
                            sheet = null
                        },
                    )
                }
            }
        }
        "vt" -> {
            var key by remember { mutableStateOf(PmPrefs.vtKey) }
            com.packageme.installer.ui.pebble.PebblePrompt(
                title = "VirusTotal key",
                value = key,
                onValueChange = { key = it },
                confirmLabel = "Save",
                placeholder = "Paste your API key",
                onConfirm = {
                    PmPrefs.updateVtKey(key.trim())
                    sheet = null
                },
                onDismiss = { sheet = null },
            )
        }
        "lang" ->
            PebbleSheet(onDismiss = { sheet = null }, title = "Language") {
                Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
                    PebbleCard {
                        val langs = listOf("auto" to "Device language") + com.packageme.installer.ui.Strings.names().toList()
                        langs.forEach { (code, label) ->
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
