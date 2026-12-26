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
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.loadAppIcon
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleDivider
import com.packageme.installer.ui.pebble.PebbleEmpty
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebbleSearchField
import com.packageme.installer.ui.pebble.PebbleSegmented
import com.packageme.installer.ui.pebble.PebbleSheet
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
                Spacer(Modifier.height(10.dp))
                PebblePill(text = "Debloater · remove system apps safely", selected = false, onClick = onDebloat, icon = Icons.Rounded.DeleteOutline)
            }
            Spacer(Modifier.height(10.dp))
            if (all == null) {
                Column(Modifier.padding(PebbleDim.gutter)) {
                    repeat(6) {
                        com.packageme.installer.ui.pebble.PebbleSkeleton(Modifier.fillMaxWidth().padding(vertical = 6.dp), height = 44.dp, radius = 14.dp)
                    }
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
                ) {
                    items(list, key = { it.pkg }) { app ->
                        Box(Modifier.padding(vertical = 3.dp)) {
                            PebbleCard(radius = PebbleDim.panel) {
                                PebbleNavRow(
                                    title = app.label,
                                    subtitle = app.pkg + if (app.version.isNotEmpty()) " · ${app.version}" else "",
                                    leading = { AppIcon(app.pkg, size = 40) },
                                    trailing = if (!app.enabled) ({ com.packageme.installer.ui.pebble.PebbleBadge("Frozen", tone = com.packageme.installer.ui.pebble.PebbleTone.Warn) }) else null,
                                    onClick = { open = app },
                                )
                            }
                        }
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
                PebbleDivider(startInset = PebbleDim.cardPad)
                PebbleNavRow(
                    title = "Uninstall",
                    icon = Icons.Rounded.DeleteOutline,
                    chevron = true,
                    onClick = {
                        context.startActivity(
                            android.content.Intent(android.content.Intent.ACTION_DELETE, android.net.Uri.fromParts("package", app.pkg, null)),
                        )
                        onDismiss()
                    },
                )
            }
        }
    }
}
