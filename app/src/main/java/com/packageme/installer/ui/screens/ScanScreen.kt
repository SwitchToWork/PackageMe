package com.packageme.installer.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.packageme.installer.Security
import com.packageme.installer.ui.AppRow
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.fmtSize
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleDivider
import com.packageme.installer.ui.pebble.PebbleEmpty
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebbleSearchField
import com.packageme.installer.ui.pebble.PebbleSheet
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble
import org.json.JSONObject
import java.io.File

@Composable
fun ScanScreen() {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<AppRow?>(null) }

    val apps = Pm.apps ?: emptyList()
    val list =
        remember(apps, query) {
            val q = query.trim().lowercase()
            if (q.isEmpty()) emptyList()
            else apps.filter { it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q) }.take(40)
        }

    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "Scan", eyebrow = "Hashes every file inside the package")
            Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
                PebbleSearchField(value = query, onValueChange = { query = it }, placeholder = "Search an app to scan")
                Spacer(Modifier.height(8.dp))
                Text(
                    "Offline hashing needs no key and no network. Add a VirusTotal key in Settings for the online report.",
                    style = PebbleType.caption,
                    color = pebble.muted,
                )
            }
            Spacer(Modifier.height(10.dp))
            if (query.isBlank()) {
                PebbleEmpty(
                    title = "Scan an app",
                    message = "Type a name above to hash the APK and every file inside it.",
                    icon = Icons.Rounded.Shield,
                )
            } else if (list.isEmpty()) {
                PebbleEmpty(title = "No apps match", message = "Try another name.", icon = Icons.Rounded.Shield)
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = PebbleDim.gutter,
                        end = PebbleDim.gutter,
                        bottom = PebbleDim.navClearance,
                    ),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(PebbleDim.groupGap),
                ) {
                    items(list.chunked(15), key = { it.first().pkg }) { chunk ->
                        PebbleCard {
                            chunk.forEachIndexed { i, app ->
                                PebbleNavRow(
                                    title = app.label,
                                    subtitle = app.pkg,
                                    leading = { AppIcon(app.pkg, size = 40) },
                                    onClick = { open = app },
                                )
                                if (i < chunk.lastIndex) PebbleDivider(startInset = PebbleDim.cardPad)
                            }
                        }
                    }
                }
            }
        }
    }

    open?.let { app ->
        ScanSheet(app) { open = null }
    }
}

@Composable
private fun ScanSheet(app: AppRow, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var hashes by remember(app.pkg) { mutableStateOf<JSONObject?>(null) }
    var error by remember(app.pkg) { mutableStateOf<String?>(null) }
    var vt by remember(app.pkg) { mutableStateOf<JSONObject?>(null) }
    var busy by remember(app.pkg) { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(app.pkg) {
        busy = true
        try {
            val src = context.packageManager.getApplicationInfo(app.pkg, 0).sourceDir
            val f = File(src)
            val h = Security.hashes(f)
            hashes = h
            val key = context.getSharedPreferences("packageme_prefs", android.content.Context.MODE_PRIVATE).getString("vtKey", "") ?: ""
            if (key.length >= 20) {
                vt = Security.virustotal(h.optString("sha256"), key)
            }
        } catch (t: Throwable) {
            error = t.message ?: "Could not read the package"
        }
        busy = false
    }

    PebbleSheet(onDismiss = onDismiss, title = app.label, subtitle = app.pkg) {
        Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
            if (busy) {
                Text("Hashing…", style = PebbleType.body, color = pebble.muted)
            }
            error?.let { Text(it, style = PebbleType.body, color = pebble.danger) }
            hashes?.let { h ->
                PebbleCard {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        Text("SHA-256", style = PebbleType.label, color = pebble.muted)
                        Text(h.optString("sha256"), style = PebbleType.caption, color = pebble.ink)
                        Spacer(Modifier.height(8.dp))
                        Text("MD5", style = PebbleType.label, color = pebble.muted)
                        Text(h.optString("md5"), style = PebbleType.caption, color = pebble.ink)
                        Spacer(Modifier.height(8.dp))
                        Text("Size · ${fmtSize(h.optLong("size"))}", style = PebbleType.body, color = pebble.muted)
                    }
                }
            }
            vt?.let { v ->
                Spacer(Modifier.height(10.dp))
                PebbleCard {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        Text("VirusTotal", style = PebbleType.row, color = pebble.ink)
                        Text(v.toString(), style = PebbleType.caption, color = pebble.muted)
                    }
                }
            }
            if (!busy && hashes == null && error == null) {
                Text("No hashes", style = PebbleType.body, color = pebble.muted)
            }
        }
    }
}
