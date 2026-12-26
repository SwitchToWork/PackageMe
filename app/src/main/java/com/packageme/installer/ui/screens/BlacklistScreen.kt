package com.packageme.installer.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.packageme.installer.ui.PmPrefs
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleEmpty
import com.packageme.installer.ui.pebble.PebbleGroup
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebbleSearchField
import com.packageme.installer.ui.pebble.PebbleToggleRow
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble
import org.json.JSONArray
import org.json.JSONObject

/** The blacklist: packages that are never installed. Stored as the web UI stored it. */
@Composable
fun BlacklistScreen(onBack: () -> Unit) {
    var on by remember { mutableStateOf(true) }
    var pkgs by remember { mutableStateOf<List<String>>(emptyList()) }
    var query by remember { mutableStateOf("") }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        try {
            val o = JSONObject(PmPrefs.blacklistJson.ifEmpty { "{}" })
            on = o.optBoolean("on", true)
            val arr: JSONArray = o.optJSONArray("pkgs") ?: JSONArray()
            pkgs = (0 until arr.length()).map { arr.getString(it) }
        } catch (t: Throwable) {
        }
    }

    fun save(newOn: Boolean, list: List<String>) {
        on = newOn
        pkgs = list
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        PmPrefs.updateBlacklist(JSONObject().put("on", newOn).put("pkgs", arr).put("uids", JSONArray()).toString())
    }

    val all = com.packageme.installer.ui.Pm.apps ?: emptyList()
    val q = query.trim().lowercase()
    val candidates =
        if (q.isEmpty()) emptyList()
        else all.filter { (it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q)) && it.pkg !in pkgs }.take(20)

    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "Blacklist", eyebrow = "Packages that are never installed", onBack = onBack)
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = PebbleDim.gutter,
                    end = PebbleDim.gutter,
                    bottom = 40.dp,
                ),
            ) {
                item {
                    PebbleGroup {
                        PebbleToggleRow(
                            icon = Icons.Rounded.Block,
                            title = "Blacklist on",
                            subtitle = "${pkgs.size} package(s) blocked",
                            checked = on,
                            onCheckedChange = { save(it, pkgs) },
                        )
                    }
                    Spacer(Modifier.height(PebbleDim.groupGap))
                    PebbleSearchField(value = query, onValueChange = { query = it }, placeholder = "Search an app to block")
                    Spacer(Modifier.height(8.dp))
                }
                items(candidates, key = { it.pkg }) { app ->
                    Column(Modifier.padding(vertical = 3.dp)) {
                        PebbleCard(radius = PebbleDim.panel) {
                            PebbleNavRow(
                                title = app.label,
                                subtitle = app.pkg,
                                leading = { AppIcon(app.pkg, size = 40) },
                                trailing = { PebblePill(text = "Block", selected = false, onClick = { save(on, pkgs + app.pkg); query = "" }) },
                            )
                        }
                    }
                }
                if (pkgs.isEmpty()) {
                    item {
                        PebbleEmpty(title = "Nothing blocked", message = "Search for an app above to add it.", icon = Icons.Rounded.Block)
                    }
                } else {
                    items(pkgs, key = { it }) { pkg ->
                        Column(Modifier.padding(vertical = 3.dp)) {
                            PebbleCard(radius = PebbleDim.panel) {
                                PebbleNavRow(
                                    title = pkg,
                                    leading = { AppIcon(pkg, size = 40) },
                                    trailing = { PebblePill(text = "Remove", onClick = { save(on, pkgs - pkg) }) },
                                )
                            }
                        }
                    }
                }
                item {
                    Text(
                        "A blocked package is refused before it is analysed; the install sheet says so instead of installing it.",
                        style = PebbleType.caption,
                        color = pebble.muted,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        }
    }
}
