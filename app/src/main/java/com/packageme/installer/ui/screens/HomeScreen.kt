package com.packageme.installer.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.packageme.installer.ui.InstallerFlow
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.PmPrefs
import com.packageme.installer.ui.fmtSize
import com.packageme.installer.ui.pebble.PebbleBadge
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleDivider
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebblePrimaryButton
import com.packageme.installer.ui.pebble.PebbleRoundButton
import com.packageme.installer.ui.pebble.PebbleSearchField
import com.packageme.installer.ui.pebble.PebbleSheet
import com.packageme.installer.ui.pebble.PebbleTone
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble
import com.packageme.installer.ui.timeAgo
import org.json.JSONObject

@Composable
fun HomeScreen(
    onApps: () -> Unit,
    onAuthorizer: () -> Unit,
    onDebloat: () -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val scroll = rememberScrollState()
    var showLink by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf("") }

    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
            InstallerFlow.analyze(context, uris)
        }

    val modulePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
            InstallerFlow.analyze(context, uris, module = true)
        }

    val auth = Pm.auth
    val hist = Pm.history

    PebblePage {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                PebbleTopBar(
                    title = "Install",
                    eyebrow = "PackageMe 1.7.111",
                    actions = {
                        PebbleRoundButton(Icons.Rounded.Settings, "Settings", onSettings)
                    },
                )
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(scroll)
                        .padding(horizontal = PebbleDim.gutter)
                        .padding(bottom = 230.dp),
                ) {
                PebbleCard {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        Text("Install apps", style = PebbleType.sheetTitle, color = pebble.ink)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Open an APK, APKS, APKM, XAPK or a ZIP of them. You can also open files from any app and choose PackageMe.",
                            style = PebbleType.body,
                            color = pebble.muted,
                        )
                    }
                }

                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleCard {
                    PebbleNavRow(
                        title = "Authorizer · ${PmPrefs.mode.replaceFirstChar { it.uppercase() }}",
                        subtitle = if (auth.privileged) "Installs run with these rights" else "Tap to check or set up",
                        icon = Icons.Rounded.Shield,
                        trailing = {
                            PebbleBadge(
                                text = if (auth.privileged) "Ready" else "Check",
                                tone = if (auth.privileged) PebbleTone.Ok else PebbleTone.Warn,
                            )
                        },
                        onClick = onAuthorizer,
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleNavRow(
                        title = "Debloater",
                        subtitle = "The Universal Android Debloater list",
                        icon = Icons.Rounded.Extension,
                        chevron = true,
                        onClick = onDebloat,
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleNavRow(
                        title = "Default installer",
                        subtitle = if (auth.isDefault) "Package files open here" else "Tap to make package files open here",
                        icon = Icons.Rounded.InstallMobile,
                        trailing = {
                            PebbleBadge(
                                text = if (auth.isDefault) "Set" else "Not set",
                                tone = if (auth.isDefault) PebbleTone.Ok else PebbleTone.Quiet,
                            )
                        },
                        onClick = onSettings,
                    )
                }

                Spacer(Modifier.height(PebbleDim.groupGap))

                Text("Recent", style = PebbleType.section, color = pebble.muted, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
                if (hist.isEmpty()) {
                    PebbleCard {
                        Column(Modifier.padding(PebbleDim.cardPad)) {
                            Text("Nothing installed yet.", style = PebbleType.row, color = pebble.ink)
                            Text("Your last installs will appear here.", style = PebbleType.body, color = pebble.muted)
                        }
                    }
                } else {
                    PebbleCard {
                        hist.take(12).forEachIndexed { i, h ->
                            PebbleNavRow(
                                title = h.label.ifEmpty { h.pkg },
                                subtitle = buildString {
                                    if (h.version.isNotEmpty()) append(h.version).append(" · ")
                                    append(timeAgo(h.ts))
                                    if (!h.ok && h.code.isNotEmpty()) append(" · ").append(h.code)
                                },
                                leading = { AppIcon(h.pkg, size = 40) },
                                trailing = {
                                    PebbleBadge(
                                        text = if (h.ok) "Installed" else "Failed",
                                        tone = if (h.ok) PebbleTone.Ok else PebbleTone.Warn,
                                    )
                                },
                                onClick = onApps,
                            )
                            if (i < hist.take(12).lastIndex) PebbleDivider(startInset = PebbleDim.cardPad)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    PebblePill(text = "Clear history", onClick = { Pm.clearHistory() })
                }
                }
            }

            // Bottom-anchored actions: everything the thumb needs is at the bottom of the screen.
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = PebbleDim.gutter)
                    .padding(bottom = 104.dp),
            ) {
                PebblePrimaryButton(
                    text = "Choose files",
                    icon = Icons.Rounded.FolderOpen,
                    onClick = { picker.launch(arrayOf("*/*")) },
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PebblePill(
                        text = "Install from link",
                        icon = Icons.Rounded.Link,
                        onClick = { showLink = true },
                        modifier = Modifier.weight(1f),
                    )
                    PebblePill(
                        text = "Flash modules",
                        icon = Icons.Rounded.Extension,
                        onClick = { modulePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    if (showLink) {
        PebbleSheet(onDismiss = { showLink = false }, title = "Install from link", subtitle = "Paste an https link to an APK, APKS, APKM, XAPK, ZIP or module file") {
            Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
                PebbleSearchField(value = link, onValueChange = { link = it }, placeholder = "https://")
                Spacer(Modifier.height(12.dp))
                PebblePrimaryButton(
                    text = "Download",
                    enabled = link.startsWith("https://"),
                    onClick = {
                        showLink = false
                        Pm.toast("Downloading ${link.take(40)}…")
                        // The link download path runs through Net.download in the engine; the
                        // web UI's entry point (startLinkDownload) is the same one.
                        com.packageme.installer.ui.LinkInstall.start(context, link)
                    },
                )
            }
        }
    }

    if (InstallerFlow.sheetOpen) {
        InstallSheet()
    }

    if (InstallerFlow.activeId != null) {
        ProgressSheet()
    }

    InstallerFlow.result?.let { r ->
        ResultSheet(r) { InstallerFlow.result = null }
    }
}

@Composable
private fun InstallSheet() {
    val groups = InstallerFlow.groups
    val error = InstallerFlow.error

    PebbleSheet(onDismiss = { InstallerFlow.dismissSheet() }, title = "Install", subtitle = if (error != null) "Nothing to install" else "${groups.size} package(s) found") {
        Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
            if (error != null) {
                Text(error, style = PebbleType.body, color = pebble.danger)
            }
            groups.forEach { g ->
                GroupCard(g)
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun GroupCard(g: JSONObject) {
    val context = LocalContext.current
    var selected by remember(g.optString("pkg")) {
        val set = mutableSetOf<String>()
        val apks = g.optJSONArray("apks") ?: org.json.JSONArray()
        for (i in 0 until apks.length()) {
            val a = apks.getJSONObject(i)
            if (a.optBoolean("sel")) set.add(a.optString("path"))
        }
        mutableStateOf(set)
    }

    PebbleCard {
        Column(Modifier.padding(PebbleDim.cardPad)) {
            Text(g.optString("label", g.optString("pkg")), style = PebbleType.row, color = pebble.ink)
            Text(
                "v${g.optString("versionName")} (${g.optInt("versionCode")}) · ${fmtSize(g.optLong("size"))}",
                style = PebbleType.body,
                color = pebble.muted,
            )
            Spacer(Modifier.height(8.dp))
            val apks = g.optJSONArray("apks") ?: org.json.JSONArray()
            for (i in 0 until apks.length()) {
                val a = apks.getJSONObject(i)
                val path = a.optString("path")
                val on = selected.contains(path)
                PebblePill(
                    text = (if (on) "✓ " else "") + a.optString("name") + " · " + fmtSize(a.optLong("size")),
                    selected = on,
                    onClick = {
                        val next = selected.toMutableSet()
                        if (on) next.remove(path) else next.add(path)
                        selected = next
                    },
                )
                Spacer(Modifier.height(6.dp))
            }
            Spacer(Modifier.height(4.dp))
            PebblePrimaryButton(
                text = "Install",
                enabled = selected.isNotEmpty(),
                onClick = { InstallerFlow.install(context, g, selected.toList()) },
            )
        }
    }
}

@Composable
private fun ProgressSheet() {
    PebbleSheet(onDismiss = { }, title = "Installing", subtitle = InstallerFlow.progressMsg.ifEmpty { InstallerFlow.stage }) {
        Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
            Text("${InstallerFlow.pct}%", style = PebbleType.number, color = pebble.ink)
            Spacer(Modifier.height(6.dp))
            com.packageme.installer.ui.pebble.PebbleSkeleton(
                modifier = Modifier.fillMaxWidth(),
                height = 10.dp,
                radius = 10.dp,
            )
            Spacer(Modifier.height(6.dp))
            Text(InstallerFlow.progressMsg, style = PebbleType.body, color = pebble.muted)
        }
    }
}

@Composable
private fun ResultSheet(r: JSONObject, onDismiss: () -> Unit) {
    val ok = r.optBoolean("ok")
    PebbleSheet(onDismiss = onDismiss, title = if (ok) "Installed" else "Not installed") {
        Column(Modifier.padding(horizontal = PebbleDim.gutter), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                null,
                tint = if (ok) pebble.ok else pebble.danger,
                modifier = Modifier.padding(10.dp),
            )
            Text(r.optString("label", r.optString("pkg")), style = PebbleType.row, color = pebble.ink)
            Text(
                if (ok) "Installed with ${r.optString("method").ifEmpty { "PackageMe" }}" else (r.optString("msg").ifEmpty { r.optString("code") }),
                style = PebbleType.body,
                color = pebble.muted,
            )
            Spacer(Modifier.height(14.dp))
            PebblePrimaryButton(text = "Done", onClick = onDismiss)
        }
    }
}
