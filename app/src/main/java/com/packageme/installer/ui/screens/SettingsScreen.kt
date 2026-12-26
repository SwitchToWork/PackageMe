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
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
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
import androidx.compose.ui.platform.LocalContext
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
import com.packageme.installer.ui.pebble.PebblePrompt
import com.packageme.installer.ui.pebble.PebbleSearchField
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

private val SET_TABS = listOf("install" to "Installing", "look" to "Appearance", "net" to "Network", "more" to "Advanced")

/**
 * Settings, in the web UI's own four tabs: Installing · Appearance · Network · Advanced,
 * with the same rows in the same order.
 */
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
    val context = LocalContext.current
    var tab by remember { mutableStateOf("install") }
    var sheet by remember { mutableStateOf<String?>(null) }
    var showServers by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()

    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "Settings", eyebrow = "Installing · Appearance · Network · Advanced")
            Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
                PebbleSegmented(
                    options = SET_TABS.map { it.second },
                    selected = SET_TABS.indexOfFirst { it.first == tab }.coerceAtLeast(0),
                    onSelect = { tab = SET_TABS[it].first },
                )
            }
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(horizontal = PebbleDim.gutter)
                    .padding(bottom = PebbleDim.navClearance),
            ) {
                when (tab) {
                    "install" -> InstallTab(onAuthorizer, onProfiles, onBlacklist)
                    "look" -> LookTab(onFont = { sheet = "font" }, onLang = { sheet = "lang" })
                    "net" -> NetTab(onUpdates = onUpdates, onVt = { sheet = "vt" })
                    else -> MoreTab(
                        onDebloat = onDebloat,
                        onLogs = onLogs,
                        onAbout = onAbout,
                        onUninstall = onUninstall,
                        onSystem = onSystem,
                        onDownloads = onDownloads,
                        onLang = { sheet = "lang" },
                        onBackup = { sheet = "backup" },
                    )
                }
            }
        }
    }

    if (showServers) ServerPanel { showServers = false }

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
        "vt" -> {
            var key by remember { mutableStateOf(PmPrefs.vtKey) }
            PebblePrompt(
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
        "backup" -> {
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
                                if (o.has("font")) PmPrefs.updateFont(AppFont.fromStorage(o.optString("font")))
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
    }
}

@Composable
private fun InstallTab(onAuthorizer: () -> Unit, onProfiles: () -> Unit, onBlacklist: () -> Unit) {
    PebbleGroup(header = "Installing") {
        PebbleNavRow(
            title = "Authorizer",
            subtitle = PmPrefs.mode.replaceFirstChar { it.uppercase() },
            icon = Icons.Rounded.Security,
            chevron = true,
            onClick = onAuthorizer,
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleNavRow(
            title = "Profiles",
            subtitle = "${Profiles.active().name} is active",
            icon = Icons.Rounded.Tune,
            chevron = true,
            onClick = onProfiles,
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleNavRow(
            title = "Blacklist",
            subtitle = if (com.packageme.installer.ui.Pm.apps == null) "Off" else "Packages that are never installed",
            icon = Icons.Rounded.Block,
            chevron = true,
            onClick = onBlacklist,
        )
    }
    Spacer(Modifier.height(PebbleDim.groupGap))
    PebbleCard {
        Column(Modifier.padding(PebbleDim.cardPad)) {
            Text("Install mode", style = PebbleType.label, color = pebble.muted)
            Spacer(Modifier.height(8.dp))
            val modes = listOf("dialog" to "Dialog", "automatic" to "Automatic", "notification" to "Notification", "silent" to "Silent")
            PebbleSegmented(
                options = modes.map { it.second },
                selected = modes.indexOfFirst { it.first == PmPrefs.installMode }.coerceAtLeast(0),
                onSelect = { PmPrefs.updateInstallMode(modes[it].first) },
            )
        }
    }
    Spacer(Modifier.height(PebbleDim.groupGap))
    PebbleCard {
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
}

@Composable
private fun LookTab(onFont: () -> Unit, onLang: () -> Unit) {
    PebbleGroup(header = "Appearance") {
        Column(Modifier.padding(PebbleDim.cardPad)) {
            Text("Theme", style = PebbleType.label, color = pebble.muted)
            Spacer(Modifier.height(8.dp))
            val themes = listOf("material" to "Material", "system" to "System", "light" to "Light", "dark" to "Dark", "pitch" to "Pitch black")
            PebbleSegmented(
                options = themes.map { it.second },
                selected = themes.indexOfFirst { it.first == PmPrefs.theme }.coerceAtLeast(0),
                onSelect = { PmPrefs.updateTheme(themes[it].first) },
            )
            Spacer(Modifier.height(14.dp))
            Text("Accent", style = PebbleType.label, color = pebble.muted)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ACCENTS.forEach { (hex, _) ->
                    val c = PebblePalette.hex(hex) ?: Color(0xFF1B6EF3)
                    val on = PmPrefs.accent == hex
                    Box(
                        Modifier
                            .size(44.dp)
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
        PebbleToggleRow(
            icon = Icons.Rounded.Tune,
            title = "Glow",
            subtitle = "Soft light around buttons and cards",
            checked = PmPrefs.glow,
            onCheckedChange = { PmPrefs.updateGlow(it) },
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleToggleRow(
            icon = Icons.Rounded.Tune,
            title = "Smooth animations",
            subtitle = "Page slides, sliding nav pill and loading shimmer",
            checked = PmPrefs.fancyMotion,
            onCheckedChange = { PmPrefs.updateFancyMotion(it) },
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        Column(Modifier.padding(PebbleDim.cardPad)) {
            Text("Opening animation", style = PebbleType.label, color = pebble.muted)
            Spacer(Modifier.height(8.dp))
            val opts = listOf("bloom" to "Bloom", "classic" to "Classic")
            PebbleSegmented(
                options = opts.map { it.second },
                selected = opts.indexOfFirst { it.first == PmPrefs.splashAnim }.coerceAtLeast(0),
                onSelect = { PmPrefs.updateSplashAnim(opts[it].first) },
            )
        }
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleToggleRow(
            icon = Icons.Rounded.Tune,
            title = "Navigation glow",
            subtitle = "Light around the bottom bar",
            checked = PmPrefs.navGlow,
            onCheckedChange = { PmPrefs.updateNavGlow(it) },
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
            title = "Colour from app icon",
            subtitle = "Install sheet takes its colour from the app",
            checked = PmPrefs.iconColor,
            onCheckedChange = { PmPrefs.updateIconColor(it) },
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleToggleRow(
            icon = Icons.Rounded.FontDownload,
            title = "System font",
            subtitle = "Use the phone’s own font instead of the bundled one",
            checked = PmPrefs.font == AppFont.SYSTEM,
            onCheckedChange = { on -> PmPrefs.updateFont(if (on) AppFont.SYSTEM else AppFont.ONEGIT) },
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleNavRow(
            title = "Font",
            subtitle = PmPrefs.font.label,
            icon = Icons.Rounded.FontDownload,
            chevron = true,
            onClick = onFont,
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleNavRow(
            title = "Language",
            subtitle = if (PmPrefs.lang == "auto") "Device language" else PmPrefs.lang,
            icon = Icons.Rounded.Language,
            chevron = true,
            onClick = onLang,
        )
    }
}

@Composable
private fun NetTab(onUpdates: () -> Unit, onVt: () -> Unit) {
    val context = LocalContext.current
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
            title = "Notifications",
            subtitle = "Install progress and results — open the system settings",
            icon = Icons.Rounded.Info,
            chevron = true,
            onClick = {
                try {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                } catch (t: Throwable) {
                    Pm.toast("Could not open the notification settings")
                }
            },
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleNavRow(
            title = "VirusTotal key",
            subtitle = if (PmPrefs.vtKey.isEmpty()) "Optional — the scan works without one" else "Saved on this device",
            icon = Icons.Rounded.Shield,
            chevron = true,
            onClick = onVt,
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleNavRow(
            title = "Servers",
            subtitle = "Pick the sync server · ${com.packageme.installer.ui.SyncServers.byId(PmPrefs.serverSelected).name}",
            icon = Icons.Rounded.Dns,
            chevron = true,
            onClick = { },
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleNavRow(
            title = "Updates",
            subtitle = "Check ${PmPrefs.updRepo} for a new release",
            icon = Icons.Rounded.Info,
            chevron = true,
            onClick = onUpdates,
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleToggleRow(
            icon = Icons.Rounded.Info,
            title = "Check automatically",
            subtitle = "Look for a new release at start-up, at most every six hours",
            checked = PmPrefs.updAuto,
            onCheckedChange = { PmPrefs.updateUpdAuto(it) },
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleToggleRow(
            icon = Icons.Rounded.Info,
            title = "Download automatically",
            subtitle = "Fetch and open the installer when a release appears",
            checked = PmPrefs.updAutoDownload,
            onCheckedChange = { PmPrefs.updateUpdAutoDownload(it) },
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        Column(Modifier.padding(PebbleDim.cardPad)) {
            Text("Clear success notification", style = PebbleType.label, color = pebble.muted)
            Spacer(Modifier.height(8.dp))
            val opts = listOf(0 to "Never", 5 to "5 s", 15 to "15 s", 60 to "1 min")
            PebbleSegmented(
                options = opts.map { it.second },
                selected = opts.indexOfFirst { it.first == PmPrefs.clearSec }.coerceAtLeast(0),
                onSelect = { PmPrefs.updateClearSec(opts[it].first) },
            )
        }
    }
}

@Composable
private fun MoreTab(
    onDebloat: () -> Unit,
    onLogs: () -> Unit,
    onAbout: () -> Unit,
    onUninstall: () -> Unit,
    onSystem: () -> Unit,
    onDownloads: () -> Unit,
    onLang: () -> Unit,
    onBackup: () -> Unit,
) {
    PebbleGroup(header = "Installer module") {
        PebbleNavRow(
            title = "Module status",
            subtitle = "Silent installs as a system app",
            icon = Icons.Rounded.Extension,
            chevron = true,
            onClick = onSystem,
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleNavRow(
            title = "Core Patch",
            subtitle = "Bypass the system checks — runs inside the package manager",
            icon = Icons.Rounded.Bolt,
            chevron = true,
            onClick = onSystem,
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleNavRow(
            title = "Root bypass",
            subtitle = "The same goals without LSPosed, done with root",
            icon = Icons.Rounded.Bolt,
            chevron = true,
            onClick = onSystem,
        )
    }
    Spacer(Modifier.height(PebbleDim.groupGap))
    PebbleGroup(header = "Data") {
        PebbleNavRow(
            title = "Refresh and sync",
            subtitle = "Reload apps and pull the newest debloat data",
            icon = Icons.Rounded.Tune,
            chevron = true,
            onClick = onDebloat,
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleNavRow(
            title = "Uninstall apps",
            subtitle = "Through your authorizer, no Android dialog",
            icon = Icons.Rounded.DeleteOutline,
            chevron = true,
            onClick = onUninstall,
        )
    }
    Spacer(Modifier.height(PebbleDim.groupGap))
    PebbleGroup(header = "More") {
        PebbleNavRow(
            title = "Language",
            subtitle = if (PmPrefs.lang == "auto") "Device language" else PmPrefs.lang,
            icon = Icons.Rounded.Language,
            chevron = true,
            onClick = onLang,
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
            title = "Backup and restore",
            subtitle = "Profiles, blacklist and settings",
            icon = Icons.Rounded.Save,
            chevron = true,
            onClick = onBackup,
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleNavRow(
            title = "Logs",
            subtitle = "What the installer did",
            icon = Icons.Rounded.Bolt,
            chevron = true,
            onClick = onLogs,
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleNavRow(
            title = "About",
            subtitle = "PackageMe 1.7.111",
            icon = Icons.Rounded.Info,
            chevron = true,
            onClick = onAbout,
        )
        PebbleDivider(startInset = PebbleDim.cardPad)
        PebbleNavRow(
            title = "Downloads",
            subtitle = "How the releases did (developer)",
            icon = Icons.Rounded.Info,
            chevron = true,
            onClick = onDownloads,
        )
    }
    Spacer(Modifier.height(PebbleDim.groupGap))
    PebbleGroup(header = "Clone") {
        PebbleNavRow(
            title = "Debloater",
            subtitle = "The Universal Android Debloater list",
            icon = Icons.Rounded.DeleteSweep,
            chevron = true,
            onClick = onDebloat,
        )
    }
    Spacer(Modifier.height(PebbleDim.groupGap))
    Text(
        "Installing an app as a clone gives it a new package name, so Android keeps it beside the original instead of replacing it. Turn it on in the install sheet with “Install as a clone”.",
        style = PebbleType.caption,
        color = pebble.muted,
    )
}
