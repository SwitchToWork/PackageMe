package com.packageme.installer.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.packageme.installer.Security
import com.packageme.installer.ui.AppRow
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.fmtSize
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleBadge
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleTone
import com.packageme.installer.ui.pebble.PebbleDivider
import com.packageme.installer.ui.pebble.PebbleEmpty
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebbleSearchField
import com.packageme.installer.ui.pebble.PebbleSheet
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.pebble.PebblePill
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
            val key = com.packageme.installer.ui.PmPrefs.vtKey
            if (key.length >= 20) {
                vt = Security.virustotal(h.optString("sha256"), key)
            }
        } catch (t: Throwable) {
            error = t.message ?: "Could not read the package"
        }
        busy = false
    }

    var showEngines by remember(app.pkg) { mutableStateOf(false) }
    val v = verdict(vt)

    PebbleSheet(onDismiss = onDismiss, title = app.label, subtitle = app.pkg) {
        Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
            if (busy) {
                Text("Scanning…", style = PebbleType.body, color = pebble.muted)
            }
            error?.let { Text(it, style = PebbleType.body, color = pebble.danger) }
            hashes?.let { h ->
                PebbleCard {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (v.tone == PebbleTone.Ok) Icons.Rounded.CheckCircle else if (v.tone == PebbleTone.Danger) Icons.Rounded.Error else Icons.Rounded.Info,
                                null,
                                tint = if (v.tone == PebbleTone.Ok) pebble.ok else if (v.tone == PebbleTone.Danger) pebble.danger else pebble.warn,
                                modifier = Modifier.size(26.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(v.text, style = PebbleType.row, color = pebble.ink)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(app.pkg, style = PebbleType.caption, color = pebble.muted)
                    }
                }
                Spacer(Modifier.height(10.dp))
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
                vt?.let { vv ->
                    Spacer(Modifier.height(10.dp))
                    val engines = vv.optJSONArray("engines")
                    PebbleCard {
                        Column(Modifier.padding(PebbleDim.cardPad)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("VirusTotal", style = PebbleType.row, color = pebble.ink, modifier = Modifier.weight(1f))
                                Text(
                                    when {
                                        vv.optBoolean("skipped") -> "no key"
                                        vv.optString("error").isNotEmpty() -> vv.optString("error")
                                        vv.optBoolean("unknown") -> "not seen yet"
                                        vv.optInt("total") > 0 -> "${vv.optInt("malicious")} / ${vv.optInt("total")} engines"
                                        else -> "—"
                                    },
                                    style = PebbleType.body,
                                    color = pebble.muted,
                                )
                            }
                            if (engines != null && engines.length() > 0) {
                                Spacer(Modifier.height(8.dp))
                                PebblePill(text = "Engine details", onClick = { showEngines = true })
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                PebblePill(
                    text = "Open on VirusTotal",
                    icon = Icons.Rounded.OpenInNew,
                    onClick = {
                        try {
                            context.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://www.virustotal.com/gui/file/" + h.optString("sha256")),
                                ),
                            )
                        } catch (t: Throwable) {
                        }
                    },
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "This finds malware that is already known by its hash. It cannot judge a new or modified app, so “no match” is not a promise that an app is safe.",
                    style = PebbleType.caption,
                    color = pebble.muted,
                )
            }
            if (!busy && hashes == null && error == null) {
                Text("No hashes", style = PebbleType.body, color = pebble.muted)
            }
        }
    }

    if (showEngines) {
        val engines = vt?.optJSONArray("engines")
        PebbleSheet(onDismiss = { showEngines = false }, title = "VirusTotal", subtitle = app.label) {
            Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
                if (engines != null) {
                    for (i in 0 until engines.length()) {
                        val e = engines.getJSONObject(i)
                        val cat = e.optString("category")
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(e.optString("engine"), style = PebbleType.body, color = pebble.ink, modifier = Modifier.weight(1f))
                            PebbleBadge(
                                text = if (cat == "malicious" || cat == "suspicious") e.optString("result", cat) else cat,
                                tone = if (cat == "malicious") PebbleTone.Danger else if (cat == "suspicious") PebbleTone.Warn else PebbleTone.Quiet,
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class Verdict(val text: String, val tone: PebbleTone)

private fun verdict(vt: JSONObject?): Verdict {
    if (vt == null) return Verdict("No answer yet", PebbleTone.Warn)
    if (vt.optBoolean("skipped")) return Verdict("VirusTotal did not answer — a free key makes it reliable", PebbleTone.Warn)
    if (vt.optString("error").isNotEmpty()) return Verdict(vt.optString("error"), PebbleTone.Warn)
    if (vt.optBoolean("unknown")) return Verdict("VirusTotal has not seen this file", PebbleTone.Warn)
    if (vt.optInt("total") > 0) {
        return if (vt.optInt("malicious") > 0) Verdict("Flagged by ${vt.optInt("malicious")} engines", PebbleTone.Danger)
        else Verdict("Clean on VirusTotal", PebbleTone.Ok)
    }
    return Verdict("No answer yet", PebbleTone.Warn)
}
