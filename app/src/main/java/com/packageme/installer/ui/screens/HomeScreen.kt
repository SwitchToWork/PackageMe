package com.packageme.installer.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Security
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.packageme.installer.ui.InstallerFlow
import com.packageme.installer.ui.Profiles
import com.packageme.installer.ui.decodeDataUrl
import com.packageme.installer.ui.iconTint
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
import com.packageme.installer.ui.pebble.PebbleGhostButton
import com.packageme.installer.ui.pebble.PebbleSheet
import com.packageme.installer.ui.pebble.PebbleSwitch
import com.packageme.installer.ui.pebble.PebbleTone
import com.packageme.installer.ui.pebble.PebbleToggleRow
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
    onUpdates: () -> Unit = {},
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
    var update by remember { mutableStateOf<org.json.JSONObject?>(null) }

    // Once at start-up: look for a newer release of the update repository.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (PmPrefs.updAuto) {
            Thread {
                try {
                    val body = com.packageme.installer.Net.getText("https://api.github.com/repos/${PmPrefs.updRepo}/releases?per_page=1")
                    val arr = org.json.JSONArray(body)
                    if (arr.length() > 0) {
                        val r = arr.getJSONObject(0)
                        val tag = r.optString("tag_name").removePrefix("v")
                        if (newer(tag, "1.7.111")) update = r
                    }
                } catch (t: Throwable) {
                }
            }.start()
        }
    }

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
                        .padding(bottom = PebbleDim.navClearance),
                ) {
                update?.let { r ->
                    PebbleCard {
                        Column(Modifier.padding(PebbleDim.cardPad)) {
                            Text("Update available", style = PebbleType.label, color = pebble.accentDeep)
                            Text(r.optString("name", r.optString("tag_name")), style = PebbleType.row, color = pebble.ink)
                            Spacer(Modifier.height(8.dp))
                            PebblePill(text = "What is new", onClick = onUpdates)
                        }
                    }
                    Spacer(Modifier.height(PebbleDim.groupGap))
                }

                PebbleCard {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        Text("Install apps", style = PebbleType.sheetTitle, color = pebble.ink)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Open an APK, APKS, APKM, XAPK or a ZIP of them. You can also open files from any app and choose PackageMe.",
                            style = PebbleType.body,
                            color = pebble.muted,
                        )
                        Spacer(Modifier.height(16.dp))
                        PebblePrimaryButton(
                            text = "Choose files",
                            icon = Icons.Rounded.FolderOpen,
                            onClick = { picker.launch(arrayOf("*/*")) },
                        )
                        Spacer(Modifier.height(10.dp))
                        PebbleGhostButton(
                            text = "Flash modules",
                            icon = Icons.Rounded.Extension,
                            onClick = { modulePicker.launch(arrayOf("*/*")) },
                        )
                        Spacer(Modifier.height(10.dp))
                        PebbleGhostButton(
                            text = "Install from link",
                            icon = Icons.Rounded.Link,
                            onClick = { showLink = true },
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
                        title = "Profile · ${Profiles.active().name}",
                        subtitle = "${PmPrefs.installMode.replaceFirstChar { it.uppercase() }} install" +
                            if (Profiles.active().installer.isNotEmpty()) " · as ${Profiles.active().installer}" else "",
                        icon = Icons.Rounded.Tune,
                        chevron = true,
                        onClick = onSettings,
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

    if (InstallerFlow.dlActive) {
        DownloadSheet()
    }

    InstallerFlow.result?.let { r ->
        ResultSheet(r) { InstallerFlow.result = null }
    }
}

@Composable
fun InstallSheet() {
    val groups = InstallerFlow.groups
    val error = InstallerFlow.error

    val tint = remember(groups) {
        iconTint(groups.firstOrNull()?.let { decodeDataUrl(it.optString("icon")) })
    }

    PebbleSheet(
        onDismiss = { InstallerFlow.dismissSheet() },
        accent = tint,
        title = if (groups.size > 1) "Install · ${groups.size} packages" else "Install",
        subtitle = when {
            error != null -> "Nothing to install"
            groups.size > 1 -> "${groups.size} packages found"
            else -> null
        },
    ) {
        Column(
            Modifier
                .padding(horizontal = PebbleDim.gutter)
                .verticalScroll(rememberScrollState()),
        ) {
            if (error != null) {
                Text(error, style = PebbleType.body, color = pebble.danger)
            }
            groups.forEach { g ->
                GroupCard(g)
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/** One package in the install sheet: icon, name, chips, splits, options and the Install button. */
@Composable
private fun GroupCard(g: JSONObject) {
    val context = LocalContext.current
    val pkg = g.optString("pkg")
    val label = g.optString("label").ifEmpty { pkg }
    val icon = remember(pkg) { decodeDataUrl(g.optString("icon")) }
    val apks = g.optJSONArray("apks") ?: org.json.JSONArray()

    var selected by remember(pkg) {
        val set = mutableSetOf<String>()
        for (i in 0 until apks.length()) {
            val a = apks.getJSONObject(i)
            if (a.optBoolean("sel")) set.add(a.optString("path"))
        }
        mutableStateOf(set)
    }
    var clone by remember(pkg) { mutableStateOf(false) }
    var replace by remember(pkg) { mutableStateOf(Profiles.active().replace) }
    var downgrade by remember(pkg) { mutableStateOf(Profiles.active().downgrade) }
    var grantAll by remember(pkg) { mutableStateOf(Profiles.active().grantAll) }
    var testOnly by remember(pkg) { mutableStateOf(Profiles.active().testOnly) }
    var bypassTarget by remember(pkg) { mutableStateOf(Profiles.active().bypassTarget) }
    var showSplits by remember(pkg) { mutableStateOf(false) }
    var showOptions by remember(pkg) { mutableStateOf(false) }

    val installed = g.optJSONObject("installed")
    val kind = g.optString("kind", "install")
    val perms = g.optJSONArray("perms")?.length() ?: 0

    PebbleCard {
        Column(Modifier.padding(PebbleDim.cardPad)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(pebble.panel),
                    contentAlignment = Alignment.Center,
                ) {
                    if (icon != null) {
                        androidx.compose.foundation.Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(56.dp))
                    } else {
                        Icon(Icons.Rounded.Android, null, tint = pebble.muted, modifier = Modifier.size(28.dp))
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(label, style = PebbleType.row, color = pebble.ink, maxLines = 1)
                    Text(pkg, style = PebbleType.caption, color = pebble.muted, maxLines = 1)
                    val v = buildString {
                        if (g.optString("versionName").isNotEmpty()) append(g.optString("versionName"))
                        if (g.optInt("versionCode") > 0) append(" (${g.optInt("versionCode")})")
                        if (installed != null && installed.optString("versionName").isNotEmpty()) {
                            append(" · installed ").append(installed.optString("versionName"))
                        }
                    }
                    if (v.isNotEmpty()) Text(v, style = PebbleType.caption, color = pebble.muted, maxLines = 1)
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PebbleBadge(
                    text = when (kind) {
                        "update" -> "Update"
                        "downgrade" -> "Downgrade"
                        "reinstall" -> "Reinstall"
                        else -> "Install"
                    },
                    tone = if (kind == "install") PebbleTone.Accent else PebbleTone.Ok,
                )
                PebbleBadge(text = fmtSize(g.optLong("size")), tone = PebbleTone.Quiet)
                if (apks.length() > 1) {
                    PebbleBadge(text = "${selected.size}/${apks.length()} APKs", tone = PebbleTone.Quiet)
                }
                PebbleBadge(text = "via ${PmPrefs.mode.replaceFirstChar { it.uppercase() }}", tone = PebbleTone.Quiet)
            }

            if (g.optInt("minSdk") > 0 || g.optInt("targetSdk") > 0) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "API ${g.optInt("minSdk")}+ · Target ${g.optInt("targetSdk")} · $perms permission(s)",
                    style = PebbleType.caption,
                    color = pebble.muted,
                )
            }

            if (apks.length() > 1) {
                PebbleNavRow(
                    title = "Splits",
                    subtitle = "${selected.size} of ${apks.length()} selected",
                    chevron = true,
                    onClick = { showSplits = !showSplits },
                )
                if (showSplits) {
                    for (i in 0 until apks.length()) {
                        val a = apks.getJSONObject(i)
                        val path = a.optString("path")
                        val on = selected.contains(path)
                        val split = a.optBoolean("split")
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(a.optString("name"), style = PebbleType.body, color = pebble.ink, maxLines = 1)
                                Text(
                                    fmtSize(a.optLong("size")) + if (a.optString("reason").isNotEmpty()) " · " + a.optString("reason") else "",
                                    style = PebbleType.caption,
                                    color = pebble.muted,
                                )
                                if (PmPrefs.showPath) {
                                    Text(path, style = PebbleType.caption, color = pebble.muted, maxLines = 2)
                                }
                            }
                            PebbleSwitch(
                                checked = on,
                                enabled = split,
                                onCheckedChange = { want ->
                                    val next = selected.toMutableSet()
                                    if (want) next.add(path) else next.remove(path)
                                    selected = next
                                },
                            )
                        }
                    }
                }
            }

            PebbleNavRow(
                title = "Install options",
                subtitle = buildString {
                    if (clone) append("clone · ")
                    if (downgrade) append("downgrade · ")
                    if (grantAll) append("grant all · ")
                    append(if (replace) "replace existing" else "keep existing")
                },
                chevron = true,
                onClick = { showOptions = !showOptions },
            )
            if (showOptions) {
            PebbleToggleRow(
                icon = Icons.Rounded.ContentCopy,
                title = "Install as a clone",
                subtitle = "A second copy that runs next to the installed app",
                checked = clone,
                onCheckedChange = { clone = it },
            )
            PebbleToggleRow(
                icon = Icons.Rounded.InstallMobile,
                title = "Replace existing",
                subtitle = "Update the app if it is already installed",
                checked = replace,
                onCheckedChange = { replace = it },
            )
            PebbleToggleRow(
                icon = Icons.Rounded.Info,
                title = "Allow downgrade",
                subtitle = "Install an older version over a newer one",
                checked = downgrade,
                onCheckedChange = { downgrade = it },
            )
            PebbleToggleRow(
                icon = Icons.Rounded.Security,
                title = "Grant all permissions",
                subtitle = "Approve every requested permission",
                checked = grantAll,
                onCheckedChange = { grantAll = it },
            )
            PebbleToggleRow(
                icon = Icons.Rounded.Bolt,
                title = "Allow test-only builds",
                subtitle = "Needed for apps built from an IDE",
                checked = testOnly,
                onCheckedChange = { testOnly = it },
            )
            PebbleToggleRow(
                icon = Icons.Rounded.Info,
                title = "Bypass low target SDK block",
                subtitle = "For apps built for very old Android (14+)",
                checked = bypassTarget,
                onCheckedChange = { bypassTarget = it },
            )

            }
            Spacer(Modifier.height(14.dp))
            PebblePrimaryButton(
                text = "Install",
                icon = Icons.Rounded.InstallMobile,
                enabled = selected.isNotEmpty(),
                onClick = {
                    InstallerFlow.install(
                        context = context,
                        group = g,
                        selectedPaths = selected.toList(),
                        clone = clone,
                        over = JSONObject()
                            .put("replace", replace)
                            .put("downgrade", downgrade)
                            .put("grantAll", grantAll)
                            .put("testOnly", testOnly)
                            .put("bypassTarget", bypassTarget),
                    )
                },
            )
        }
    }
}

/** The progress panel, as the web UI drew it: a 96 ring around the icon, a 6px bar and a live percent. */
@Composable
fun ProgressSheet() {
    val g = InstallerFlow.currentGroup
    val label = g?.optString("label")?.ifEmpty { null } ?: g?.optString("pkg") ?: "Installing"
    val version = g?.optString("versionName") ?: ""
    val icon = remember(label) { decodeDataUrl(g?.optString("icon") ?: "") }
    // The web UI walked the shown value toward the reported one and never let it go back;
    // the same here, so the bar reads as continuous progress instead of jumping.
    var shown by remember { mutableStateOf(0) }
    val target = InstallerFlow.pct.coerceIn(0, 100)
    if (target > shown) shown = target
    val animated by androidx.compose.animation.core.animateFloatAsState(
        shown.toFloat(),
        androidx.compose.animation.core.tween(220),
        label = "pct",
    )
    val pct = animated.toInt()

    PebbleSheet(onDismiss = { }, accent = iconTint(icon)) {
        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator(
                    progress = { (pct.coerceIn(0, 100)) / 100f },
                    modifier = Modifier.size(96.dp),
                    color = pebble.accent,
                    trackColor = pebble.seg,
                    strokeWidth = 4.dp,
                )
                Box(
                    Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(50))
                        .background(pebble.card),
                    contentAlignment = Alignment.Center,
                ) {
                    if (icon != null) {
                        androidx.compose.foundation.Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(52.dp))
                    } else {
                        Icon(Icons.Rounded.Android, null, tint = pebble.muted, modifier = Modifier.size(28.dp))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(label, style = PebbleType.row.copy(fontSize = 17.sp), color = pebble.ink, maxLines = 1)
            if (version.isNotEmpty()) {
                Text("Installing $version", style = PebbleType.caption, color = pebble.muted)
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { (pct.coerceIn(0, 100)) / 100f },
                    modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(50)),
                    color = pebble.accent,
                    trackColor = pebble.seg,
                )
                Spacer(Modifier.width(10.dp))
                Text("$pct%", style = PebbleType.label.copy(fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold), color = pebble.ink)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    InstallerFlow.progressMsg.ifEmpty { InstallerFlow.stage.ifEmpty { "Installing" } },
                    style = PebbleType.caption.copy(fontSize = 12.sp),
                    color = pebble.muted,
                    maxLines = 1,
                )
            }
        }
    }
}

/** The old "Downloading…" sheet: a bar, done / total, and a Cancel button. */
@Composable
fun DownloadSheet() {
    PebbleSheet(onDismiss = { }) {
        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Downloading…", style = PebbleType.row.copy(fontSize = 17.sp), color = pebble.ink)
            Spacer(Modifier.height(14.dp))
            androidx.compose.material3.LinearProgressIndicator(
                progress = { (InstallerFlow.dlPct.coerceIn(0, 100)) / 100f },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                color = pebble.accent,
                trackColor = pebble.seg,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (InstallerFlow.dlTotal > 0) {
                    "${fmtSize(InstallerFlow.dlDone)} / ${fmtSize(InstallerFlow.dlTotal)}"
                } else {
                    fmtSize(InstallerFlow.dlDone)
                },
                style = PebbleType.caption,
                color = pebble.muted,
            )
            Spacer(Modifier.height(14.dp))
            PebbleGhostButton(text = "Cancel", onClick = { InstallerFlow.cancelDownload() })
        }
    }
}

/** The result panel: a big tick or cross, the app, and what to do next. */
@Composable
fun ResultSheet(r: JSONObject, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val ok = r.optBoolean("ok")
    val label = r.optString("label").ifEmpty { r.optString("pkg") }
    val icon = remember(label) { decodeDataUrl(r.optString("icon")) }
    val clone = r.optString("clone")
    val g = InstallerFlow.currentGroup

    PebbleSheet(onDismiss = onDismiss, accent = iconTint(icon), title = if (ok) "$label installed" else "Installation failed", subtitle = if (ok) r.optString("versionName") else null) {
        Column(
            Modifier
                .padding(horizontal = PebbleDim.gutter)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (ok) pebble.soft else pebble.danger.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                if (ok && icon != null) {
                    androidx.compose.foundation.Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(48.dp))
                } else {
                    Icon(
                        if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                        null,
                        tint = if (ok) pebble.ok else pebble.danger,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                if (ok) "Installed with ${r.optString("method").ifEmpty { "PackageMe" }}" else (r.optString("msg").ifEmpty { r.optString("code") }),
                style = PebbleType.body,
                color = pebble.muted,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (clone.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                PebbleBadge(text = clone, tone = PebbleTone.Accent)
                Text("Installed beside ${g?.optString("pkg") ?: ""} as a separate app.", style = PebbleType.caption, color = pebble.muted)
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (ok) {
                    PebblePill(
                        text = "Open",
                        icon = Icons.Rounded.OpenInNew,
                        onClick = {
                            val ctx = context
                            ctx.packageManager.getLaunchIntentForPackage(r.optString("pkg"))?.let { ctx.startActivity(it) }
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                PebblePill(text = "Done", onClick = onDismiss, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** True when [a] is a newer version than [b] (dot-separated numbers). */
private fun newer(a: String, b: String): Boolean {
    val x = a.split(".").mapNotNull { it.toIntOrNull() }
    val y = b.split(".").mapNotNull { it.toIntOrNull() }
    for (i in 0 until maxOf(x.size, y.size)) {
        val p = x.getOrElse(i) { 0 }
        val q = y.getOrElse(i) { 0 }
        if (p != q) return p > q
    }
    return false
}
