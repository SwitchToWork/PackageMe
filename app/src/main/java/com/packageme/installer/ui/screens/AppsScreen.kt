package com.packageme.installer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.packageme.installer.ui.AppRow
import com.packageme.installer.ui.InstallerFlow
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.PmPrefs
import com.packageme.installer.ui.loadAppIcon
import com.packageme.installer.ui.pebble.PebbleBadge
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleConfirm
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleDivider
import com.packageme.installer.ui.pebble.PebbleEmpty
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebbleSearchField
import com.packageme.installer.ui.pebble.PebbleSegmented
import com.packageme.installer.ui.pebble.PebbleSheet
import com.packageme.installer.ui.pebble.PebbleTone
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble

/** The app icon, drawn as a rounded tile. */
@Composable
fun AppIcon(pkg: String, modifier: Modifier = Modifier, size: Int = 44) {
    val context = LocalContext.current
    val icon: ImageBitmap? = remember(pkg) { loadAppIcon(context, pkg) }
    Box(
        modifier
            .size(size.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(pebble.panel),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            androidx.compose.foundation.Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(size.dp))
        } else {
            Icon(Icons.Rounded.Android, null, tint = pebble.muted, modifier = Modifier.size((size * 0.55).dp))
        }
    }
}

private enum class AppFilter(val label: String) { User("User"), System("System"), All("All") }

@Composable
fun AppsScreen(onDebloat: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(AppFilter.User) }
    var open by remember { mutableStateOf<AppRow?>(null) }

    val all = Pm.apps
    val list =
        remember(all, query, filter) {
            (all ?: emptyList()).filter { a ->
                val f = when (filter) {
                    AppFilter.User -> !a.system
                    AppFilter.System -> a.system
                    AppFilter.All -> true
                }
                val q = query.trim().lowercase()
                f && (q.isEmpty() || a.label.lowercase().contains(q) || a.pkg.lowercase().contains(q))
            }
        }

    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "Apps", eyebrow = "${all?.size ?: 0} installed")
            Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
                PebbleSearchField(value = query, onValueChange = { query = it }, placeholder = "Search apps")
                Spacer(Modifier.height(10.dp))
                PebbleSegmented(
                    options = AppFilter.entries.map { it.label },
                    selected = filter.ordinal,
                    onSelect = { filter = AppFilter.entries[it] },
                )
            }
            Spacer(Modifier.height(12.dp))
            if (all == null) {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                    com.packageme.installer.ui.pebble.PebbleSpinner()
                }
            } else if (list.isEmpty()) {
                PebbleEmpty(
                    title = "No apps match",
                    message = "Try another name, or switch the filter.",
                    icon = Icons.Rounded.Android,
                )
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = PebbleDim.gutter,
                        end = PebbleDim.gutter,
                        bottom = PebbleDim.navClearance,
                    ),
                    verticalArrangement = Arrangement.spacedBy(PebbleDim.groupGap),
                ) {
                    // One card per run of rows, hairlines between them — the way PebbleTube lists a collection.
                    items(list.chunked(18), key = { it.first().pkg }) { chunk ->
                        PebbleCard {
                            chunk.forEachIndexed { i, app ->
                                PebbleNavRow(
                                    title = app.label,
                                    subtitle = app.pkg + if (app.version.isNotEmpty()) " · ${app.version}" else "",
                                    leading = { AppIcon(app.pkg, size = 40) },
                                    trailing = if (!app.enabled) ({ PebbleBadge("Frozen", tone = PebbleTone.Warn) }) else null,
                                    onClick = { open = app },
                                )
                                if (i < chunk.lastIndex) PebbleDivider(startInset = PebbleDim.cardPad)
                            }
                        }
                    }
                    item {
                        PebblePill(
                            text = "Debloater · remove system apps safely",
                            icon = Icons.Rounded.DeleteOutline,
                            onClick = onDebloat,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    open?.let { app ->
        AppSheet(app = app, onDismiss = { open = null })
    }
}

@Composable
private fun AppSheet(app: AppRow, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var sub by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<String?>(null) }
    fun act(action: String) {
        Thread {
            val r = com.packageme.installer.Installer.appAction(action, app.pkg, PmPrefs.mode, 0)
            Pm.toast(if (r.ok) "Done" else "Failed: ${r.msg.ifEmpty { r.code }}")
            Pm.refreshApps()
        }.start()
    }

    PebbleSheet(onDismiss = onDismiss, title = app.label, subtitle = app.pkg) {
        Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app.pkg, size = 56)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(app.label, style = PebbleType.row, color = pebble.ink)
                    Text(
                        "Version ${app.version.ifEmpty { "—" }} · ${if (app.system) "System app" else "User app"}",
                        style = PebbleType.body,
                        color = pebble.muted,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 460.dp)) {
                item {
                    PebbleCard {
                        PebbleNavRow(
                            title = "Open",
                            icon = Icons.Rounded.OpenInNew,
                            chevron = true,
                            onClick = {
                                context.packageManager.getLaunchIntentForPackage(app.pkg)?.let { context.startActivity(it) }
                                onDismiss()
                            },
                        )
                        PebbleDivider(startInset = PebbleDim.cardPad)
                        PebbleNavRow(
                            title = "Signature",
                            subtitle = "SHA-256 of the signing certificate",
                            icon = Icons.Rounded.Shield,
                            chevron = true,
                            onClick = { sub = "sig" },
                        )
                        PebbleDivider(startInset = PebbleDim.cardPad)
                        PebbleNavRow(
                            title = "Permissions",
                            subtitle = "What this app asks for, and what it has",
                            icon = Icons.Rounded.Security,
                            chevron = true,
                            onClick = { sub = "perms" },
                        )
                        PebbleDivider(startInset = PebbleDim.cardPad)
                        PebbleNavRow(
                            title = "Share APK",
                            subtitle = "Send the installed APK to another app",
                            icon = Icons.Rounded.Share,
                            onClick = {
                                try {
                                    context.startActivity(com.packageme.installer.Extras.shareIntent(context, app.pkg, app.label))
                                } catch (t: Throwable) {
                                    Pm.toast("Could not share this APK")
                                }
                                onDismiss()
                            },
                        )
                        PebbleDivider(startInset = PebbleDim.cardPad)
                        PebbleNavRow(
                            title = "Backup APKs",
                            subtitle = "Copy the base and split APKs into the app folder",
                            icon = Icons.Rounded.Save,
                            onClick = {
                                Thread {
                                    val path = com.packageme.installer.Extras.backup(context, app.pkg)
                                    Pm.toast("Backed up to $path")
                                }.start()
                                onDismiss()
                            },
                        )
                        PebbleDivider(startInset = PebbleDim.cardPad)
                        PebbleNavRow(
                            title = "Optimise now",
                            subtitle = "Run dex2oat for this app",
                            icon = Icons.Rounded.Bolt,
                            onClick = {
                                Thread {
                                    val mode = PmPrefs.mode
                                    val l = com.packageme.installer.Installer.pick(if (mode == "system") "auto" else mode, arrayOfNulls(1))
                                    val msg = com.packageme.installer.Installer.optimiseNow(l, app.pkg, "speed", null)
                                    Pm.toast(msg ?: "Optimised")
                                }.start()
                                onDismiss()
                            },
                        )
                        PebbleDivider(startInset = PebbleDim.cardPad)
                        PebbleNavRow(
                            title = "Create dual",
                            subtitle = "A second copy that runs beside this one",
                            icon = Icons.Rounded.ContentCopy,
                            chevron = true,
                            onClick = { confirm = "dual" },
                        )
                        PebbleDivider(startInset = PebbleDim.cardPad)
                        PebbleNavRow(
                            title = "App info",
                            icon = Icons.Rounded.Info,
                            chevron = true,
                            onClick = {
                                context.startActivity(
                                    android.content.Intent(
                                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        android.net.Uri.fromParts("package", app.pkg, null),
                                    ),
                                )
                                onDismiss()
                            },
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    PebbleCard {
                        PebbleNavRow(
                            title = if (app.enabled) "Freeze" else "Unfreeze",
                            subtitle = "Needs Root or Shizuku",
                            icon = Icons.Rounded.Block,
                            onClick = { act(if (app.enabled) "freeze" else "unfreeze"); onDismiss() },
                        )
                        PebbleDivider(startInset = PebbleDim.cardPad)
                        PebbleNavRow(
                            title = "Force stop",
                            subtitle = "Needs Root or Shizuku",
                            icon = Icons.Rounded.Bolt,
                            onClick = { act("stop"); onDismiss() },
                        )
                        PebbleDivider(startInset = PebbleDim.cardPad)
                        PebbleNavRow(
                            title = "Clear data",
                            subtitle = "All of ${app.label}’s data is deleted",
                            icon = Icons.Rounded.DeleteOutline,
                            onClick = { confirm = "clear" },
                        )
                        PebbleDivider(startInset = PebbleDim.cardPad)
                        PebbleNavRow(
                            title = "Uninstall",
                            subtitle = "Removed with the authorizer, no Android dialog",
                            icon = Icons.Rounded.DeleteOutline,
                            onClick = { confirm = "uninstall" },
                        )
                        PebbleDivider(startInset = PebbleDim.cardPad)
                        PebbleNavRow(
                            title = "Uninstall, keep data",
                            subtitle = "Needs Root or Shizuku",
                            icon = Icons.Rounded.DeleteOutline,
                            onClick = { confirm = "keep" },
                        )
                        PebbleDivider(startInset = PebbleDim.cardPad)
                        PebbleNavRow(
                            title = "Copy package name",
                            icon = Icons.Rounded.ContentCopy,
                            onClick = {
                                val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                                cm?.setPrimaryClip(android.content.ClipData.newPlainText("package", app.pkg))
                                Pm.toast("Copied")
                                onDismiss()
                            },
                        )
                        PebbleDivider(startInset = PebbleDim.cardPad)
                        PebbleNavRow(
                            title = "Uninstall for all users",
                            subtitle = "Removes it from every user on this device",
                            icon = Icons.Rounded.DeleteOutline,
                            onClick = { confirm = "uninstallall" },
                        )
                    }
                }
            }
        }
    }

    when (sub) {
        "sig" -> {
            val sigs = remember(app.pkg) {
                try {
                    com.packageme.installer.Pkg.sigs(context.packageManager.getPackageInfo(app.pkg, 0))
                } catch (t: Throwable) {
                    emptyList()
                }
            }
            PebbleSheet(onDismiss = { sub = null }, title = "Signature", subtitle = app.pkg) {
                Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
                    if (sigs.isEmpty()) {
                        Text("No signing certificate found.", style = PebbleType.body, color = pebble.muted)
                    } else {
                        PebbleCard {
                            Column(Modifier.padding(PebbleDim.cardPad)) {
                                sigs.forEach { s ->
                                    Text("SHA-256", style = PebbleType.label, color = pebble.muted)
                                    Text(s, style = PebbleType.caption, color = pebble.ink)
                                    Spacer(Modifier.height(8.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        "perms" -> {
            val perms = remember(app.pkg) {
                try {
                    com.packageme.installer.Extras.permissions(context, app.pkg)
                } catch (t: Throwable) {
                    "[]"
                }
            }
            PebbleSheet(onDismiss = { sub = null }, title = "Permissions", subtitle = app.pkg) {
                Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
                    Text(perms, style = PebbleType.caption, color = pebble.muted)
                }
            }
        }
    }

    confirm?.let { what ->
        val title =
            when (what) {
                "clear" -> "Clear data?"
                "dual" -> "Create a dual app?"
                "uninstallall" -> "Uninstall for all users?"
                "keep" -> "Uninstall, keep data?"
                else -> "Uninstall ${app.label}?"
            }
        val message =
            when (what) {
                "clear" -> "All of ${app.label}’s data is deleted and cannot be restored."
                "dual" -> "A copy of ${app.label} is rewritten, signed and installed beside the original as a separate app. The original keeps its data."
                "uninstallall" -> "The app is removed from every user on this device."
                "keep" -> "The app is removed but its data is kept, so reinstalling restores it."
                else -> "The app and its data will be removed."
            }
        PebbleConfirm(
            title = title,
            message = message,
            confirmLabel = if (what == "clear") "Clear data" else if (what == "dual") "Create dual" else "Uninstall",
            danger = what != "dual",
            onConfirm = {
                confirm = null
                when (what) {
                    "clear" -> act("clear")
                    "dual" -> {
                        onDismiss()
                        Thread {
                            try {
                                val files = com.packageme.installer.Extras.apkFiles(context, app.pkg)
                                val name = com.packageme.installer.Cloner.freeName(context, app.pkg)
                                val out = com.packageme.installer.Cloner.cloneAll(context, files, name)
                                Pm.toast("Dual app ready: $name")
                                if (out.isNotEmpty()) {
                                    InstallerFlow.installClone(context, app.pkg, app.label, out.map { it.absolutePath })
                                }
                            } catch (t: Throwable) {
                                Pm.toast("Could not create the dual: ${t.message}")
                            }
                        }.start()
                    }
                    else -> {
                        val keep = what == "keep" || PmPrefs.uninstallKeep
                        val all = what == "uninstallall"
                        onDismiss()
                        Thread {
                            val r = com.packageme.installer.Installer.uninstall(context, app.pkg, PmPrefs.mode, keep, 0, all)
                            Pm.toast(if (r.ok) "Uninstalled" else "Failed: ${r.msg.ifEmpty { r.code }}")
                            Pm.refreshApps()
                        }.start()
                    }
                }
            },
            onDismiss = { confirm = null },
        )
    }
}
