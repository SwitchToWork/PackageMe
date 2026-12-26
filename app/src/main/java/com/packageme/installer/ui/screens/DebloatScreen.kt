package com.packageme.installer.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.packageme.installer.Debloat
import com.packageme.installer.Installer
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.PmPrefs
import com.packageme.installer.ui.pebble.PebbleBadge
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleDivider
import com.packageme.installer.ui.pebble.PebbleEmpty
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebblePrimaryButton
import com.packageme.installer.ui.pebble.PebbleSearchField
import com.packageme.installer.ui.pebble.PebbleSheet
import com.packageme.installer.ui.pebble.PebbleTone
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble
import org.json.JSONArray
import org.json.JSONObject

private val CATEGORIES = listOf("R" to "Recommended", "A" to "Advanced", "E" to "Expert", "U" to "Unsafe", "saved" to "Saved", "removed" to "Removed")

private fun readSaved(context: android.content.Context): List<String> {
    val raw = context.getSharedPreferences("pm_ui", android.content.Context.MODE_PRIVATE).getString("dlSaved", null) ?: return emptyList()
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { arr.getString(it) }
    } catch (t: Throwable) {
        emptyList()
    }
}

private fun writeSaved(context: android.content.Context, list: List<String>) {
    val arr = JSONArray()
    list.forEach { arr.put(it) }
    context.getSharedPreferences("pm_ui", android.content.Context.MODE_PRIVATE).edit().putString("dlSaved", arr.toString()).apply()
}

private fun readPresets(context: android.content.Context): List<JSONObject> {
    val raw = context.getSharedPreferences("pm_ui", android.content.Context.MODE_PRIVATE).getString("dlPresets", null) ?: return emptyList()
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { arr.getJSONObject(it) }
    } catch (t: Throwable) {
        emptyList()
    }
}

private fun writePresets(context: android.content.Context, list: List<JSONObject>) {
    val arr = JSONArray()
    list.forEach { arr.put(it) }
    context.getSharedPreferences("pm_ui", android.content.Context.MODE_PRIVATE).edit().putString("dlPresets", arr.toString()).apply()
}

@Composable
fun DebloatScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var rows by remember { mutableStateOf<List<JSONObject>?>(null) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("R") }
    var open by remember { mutableStateOf<JSONObject?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    var saved by remember { mutableStateOf(readSaved(context)) }
    var presets by remember { mutableStateOf(readPresets(context)) }
    var naming by remember { mutableStateOf(false) }

    LaunchedEffect(reload) {
        rows =
            try {
                val j = JSONObject(Debloat.json(context))
                val arr: JSONArray = j.optJSONArray("list") ?: JSONArray()
                (0 until arr.length()).map { arr.getJSONObject(it) }
            } catch (t: Throwable) {
                emptyList()
            }
    }

    val all = rows
    val list =
        remember(all, query, category, saved) {
            (all ?: emptyList()).filter { o ->
                val q = query.trim().lowercase()
                val pkg = o.optString("pkg")
                val catOk =
                    when (category) {
                        "saved" -> pkg in saved
                        "removed" -> !o.optBoolean("on")
                        else -> o.optString("r") == category
                    }
                (q.isEmpty() || o.optString("label").lowercase().contains(q) || pkg.lowercase().contains(q)) && catOk
            }
        }

    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "Debloater", eyebrow = "The Universal Android Debloater list", onBack = onBack)
            Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
                PebbleSearchField(value = query, onValueChange = { query = it }, placeholder = "Search system apps")
                Spacer(Modifier.height(8.dp))
                Row {
                    CATEGORIES.forEach { (key, label) ->
                        PebblePill(
                            text = label,
                            selected = category == key,
                            onClick = { category = key },
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                PebblePill(
                    text = if (refreshing) "Refreshing…" else "Refresh the list",
                    onClick = {
                        if (!refreshing) {
                            refreshing = true
                            Thread {
                                try {
                                    val n = Debloat.refresh(context)
                                    Pm.toast("Debloat list refreshed: $n entries")
                                } catch (t: Throwable) {
                                    Pm.toast("Could not refresh: ${t.message}")
                                }
                                refreshing = false
                                reload++
                            }.start()
                        }
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
            if (all == null) {
                Text("Loading…", style = PebbleType.body, color = pebble.muted, modifier = Modifier.padding(PebbleDim.gutter))
            } else if (list.isEmpty()) {
                PebbleEmpty(title = "Nothing in this list", message = "Try another category or search.", icon = Icons.Rounded.DeleteSweep)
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
                    if (presets.isNotEmpty() || saved.isNotEmpty()) {
                        item {
                            PebbleCard {
                                presets.forEachIndexed { i, p ->
                                    val pkgs = p.optJSONArray("pkgs") ?: JSONArray()
                                    PebbleNavRow(
                                        title = p.optString("name"),
                                        subtitle = "${pkgs.length()} apps",
                                        icon = Icons.Rounded.DeleteSweep,
                                        trailing = {
                                            PebblePill(
                                                text = "Apply",
                                                onClick = {
                                                    Thread {
                                                        for (k in 0 until pkgs.length()) {
                                                            val pkg = pkgs.optString(k)
                                                            Installer.appAction("uninstall-user", pkg, PmPrefs.mode, 0)
                                                        }
                                                        Pm.toast("Preset applied")
                                                        reload++
                                                    }.start()
                                                },
                                            )
                                        },
                                        onLongClick = {
                                            val next = presets.toMutableList().also { it.removeAt(i) }
                                            presets = next
                                            writePresets(context, next)
                                        },
                                    )
                                    PebbleDivider(startInset = PebbleDim.cardPad)
                                }
                                if (saved.isNotEmpty()) {
                                    PebbleNavRow(
                                        title = "Save the ${saved.size} saved apps as a preset",
                                        icon = Icons.Rounded.DeleteSweep,
                                        onClick = { naming = true },
                                    )
                                }
                            }
                        }
                    }
                    items(list.chunked(15), key = { it.first().optString("pkg") }) { chunk ->
                        PebbleCard {
                            chunk.forEachIndexed { i, o ->
                                PebbleNavRow(
                                    title = o.optString("label").ifEmpty { o.optString("pkg") },
                                    subtitle = o.optString("pkg") + (if (o.optString("l").isNotEmpty()) " · " + o.optString("l") else ""),
                                    leading = { AppIcon(o.optString("pkg"), size = 40) },
                                    trailing = {
                                        PebbleBadge(
                                            text = if (o.optBoolean("on")) "On" else "Removed",
                                            tone = if (o.optBoolean("on")) PebbleTone.Quiet else PebbleTone.Warn,
                                        )
                                    },
                                    onClick = { open = o },
                                )
                                if (i < chunk.lastIndex) PebbleDivider(startInset = PebbleDim.cardPad)
                            }
                        }
                    }
                }
            }
        }
    }

    if (naming) {
        var name by remember { mutableStateOf("My preset") }
        com.packageme.installer.ui.pebble.PebblePrompt(
            title = "Save preset",
            value = name,
            onValueChange = { name = it },
            confirmLabel = "Save",
            placeholder = "Preset name",
            onConfirm = {
                val pkgs = JSONArray()
                saved.forEach { pkgs.put(it) }
                val next = presets + JSONObject().put("name", name).put("pkgs", pkgs)
                presets = next
                writePresets(context, next)
                naming = false
                Pm.toast("Preset saved")
            },
            onDismiss = { naming = false },
        )
    }

    open?.let { o ->
        val pkg = o.optString("pkg")
        DebloatSheet(
            o = o,
            saved = pkg in saved,
            onToggleSave = {
                val next = if (pkg in saved) saved - pkg else saved + pkg
                saved = next
                writeSaved(context, next)
            },
            onDismiss = { open = null },
        )
    }
}

@Composable
private fun DebloatSheet(o: JSONObject, saved: Boolean, onToggleSave: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val pkg = o.optString("pkg")
    val installed = o.optBoolean("on")
    var busy by remember { mutableStateOf(false) }
    val desc = o.optString("d")

    PebbleSheet(onDismiss = onDismiss, title = o.optString("label").ifEmpty { pkg }, subtitle = pkg) {
        Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
            if (desc.isNotEmpty()) {
                PebbleCard {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        Text(desc, style = PebbleType.body, color = pebble.muted)
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            PebblePill(
                text = if (saved) "Saved" else "Save for later",
                selected = saved,
                onClick = onToggleSave,
            )
            Spacer(Modifier.height(10.dp))
            PebblePrimaryButton(
                text = if (busy) "Working…" else if (installed) "Remove for this user" else "Restore",
                enabled = !busy,
                onClick = {
                    busy = true
                    val action = if (installed) "uninstall-user" else "restore"
                    Thread {
                        val r = Installer.appAction(action, pkg, PmPrefs.mode, 0)
                        busy = false
                        Pm.toast(if (r.ok) "Done" else "Failed: ${r.msg.ifEmpty { r.code }}")
                        onDismiss()
                    }.start()
                },
            )
        }
    }
}
