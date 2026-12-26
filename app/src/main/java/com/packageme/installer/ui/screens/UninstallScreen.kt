package com.packageme.installer.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.packageme.installer.Installer
import com.packageme.installer.ui.AppRow
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.PmPrefs
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleConfirm
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleDivider
import com.packageme.installer.ui.pebble.PebbleEmpty
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebbleSearchField
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.pebble

/**
 * Uninstall through the authorizer — the same call the web UI made, so the
 * Android dialog never appears when Root or Shizuku is in force.
 */
@Composable
fun UninstallScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<AppRow?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }

    val all = Pm.apps ?: emptyList()
    val list =
        remember(all, query) {
            val q = query.trim().lowercase()
            if (q.isEmpty()) all.take(40)
            else all.filter { it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q) }.take(60)
        }

    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "Uninstall apps", eyebrow = "Through your authorizer, no Android dialog", onBack = onBack)
            Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
                PebbleSearchField(value = query, onValueChange = { query = it }, placeholder = "Search apps")
            }
            Spacer(Modifier.height(10.dp))
            if (list.isEmpty()) {
                PebbleEmpty(title = "No apps match", message = "Try another name.", icon = Icons.Rounded.DeleteOutline)
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = PebbleDim.gutter,
                        end = PebbleDim.gutter,
                        bottom = 40.dp,
                    ),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(PebbleDim.groupGap),
                ) {
                    items(list.chunked(15), key = { it.first().pkg }) { chunk ->
                        PebbleCard {
                            chunk.forEachIndexed { i, app ->
                                PebbleNavRow(
                                    title = app.label,
                                    subtitle = app.pkg + if (app.system) " · system" else "",
                                    leading = { AppIcon(app.pkg, size = 40) },
                                    trailing = {
                                        Text(
                                            if (busy == app.pkg) "…" else "Uninstall",
                                            style = com.packageme.installer.ui.theme.PebbleType.label,
                                            color = pebble.danger,
                                        )
                                    },
                                    onClick = { pending = app },
                                )
                                if (i < chunk.lastIndex) PebbleDivider(startInset = PebbleDim.cardPad)
                            }
                        }
                    }
                }
            }
        }
    }

    pending?.let { app ->
        if (PmPrefs.uninstallAsk) {
            PebbleConfirm(
                title = "Uninstall ${app.label}?",
                message = "This removes the app through ${PmPrefs.mode.replaceFirstChar { it.uppercase() }}." +
                    if (PmPrefs.uninstallKeep) " Its data is kept." else "",
                confirmLabel = "Uninstall",
                danger = true,
                onConfirm = {
                    pending = null
                    busy = app.pkg
                    Thread {
                        val r = Installer.uninstall(context, app.pkg, PmPrefs.mode, PmPrefs.uninstallKeep, 0, false)
                        busy = null
                        Pm.toast(if (r.ok) "Uninstalled" else "Failed: ${r.msg.ifEmpty { r.code }}")
                        Pm.refreshApps()
                    }.start()
                },
                onDismiss = { pending = null },
            )
        } else {
            pending = null
            busy = app.pkg
            Thread {
                val r = Installer.uninstall(context, app.pkg, PmPrefs.mode, PmPrefs.uninstallKeep, 0, false)
                busy = null
                Pm.toast(if (r.ok) "Uninstalled" else "Failed: ${r.msg.ifEmpty { r.code }}")
                Pm.refreshApps()
            }.start()
        }
    }
}
