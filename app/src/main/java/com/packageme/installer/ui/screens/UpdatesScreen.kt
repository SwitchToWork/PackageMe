package com.packageme.installer.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.packageme.installer.Net
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.PmPrefs
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebblePrimaryButton
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble
import org.json.JSONArray
import org.json.JSONObject

/** What is new: the releases of the update repository, read from GitHub. */
@Composable
fun UpdatesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var releases by remember { mutableStateOf<List<JSONObject>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        Thread {
            try {
                val body = Net.getText("https://api.github.com/repos/${PmPrefs.updRepo}/releases?per_page=5")
                val arr = JSONArray(body)
                releases = (0 until arr.length()).map { arr.getJSONObject(it) }
            } catch (t: Throwable) {
                error = t.message ?: "Could not reach GitHub"
            }
        }.start()
    }

    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "Updates", eyebrow = "What is new in this release", onBack = onBack)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = PebbleDim.gutter)
                    .padding(bottom = 40.dp),
            ) {
                PebbleCard {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        Text("Installed", style = PebbleType.label, color = pebble.muted)
                        Text("PackageMe 1.7.111", style = PebbleType.row, color = pebble.ink)
                        Text("Checks ${PmPrefs.updRepo}", style = PebbleType.caption, color = pebble.muted)
                    }
                }
                Spacer(Modifier.height(PebbleDim.groupGap))

                if (error != null) {
                    Text("Could not load releases: $error", style = PebbleType.body, color = pebble.danger)
                }
                if (releases == null && error == null) {
                    Text("Checking GitHub…", style = PebbleType.body, color = pebble.muted)
                }
                releases?.forEach { r ->
                    Spacer(Modifier.height(10.dp))
                    PebbleCard {
                        Column(Modifier.padding(PebbleDim.cardPad)) {
                            Text(r.optString("name", r.optString("tag_name")), style = PebbleType.row, color = pebble.ink)
                            Text(r.optString("tag_name"), style = PebbleType.caption, color = pebble.muted)
                            if (r.optBoolean("prerelease")) {
                                PebblePill(text = "Pre-release", onClick = {})
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(r.optString("body", ""), style = PebbleType.body, color = pebble.muted)
                            val assets = r.optJSONArray("assets") ?: JSONArray()
                            if (assets.length() > 0) {
                                Spacer(Modifier.height(10.dp))
                                val a = assets.getJSONObject(0)
                                Text("${a.optString("name")} · ${a.optLong("size") / 1024 / 1024} MB", style = PebbleType.caption, color = pebble.muted)
                                Spacer(Modifier.height(8.dp))
                                PebblePill(
                                    text = "Download",
                                    onClick = {
                                        val url = a.optString("browser_download_url").ifEmpty { r.optString("html_url") }
                                        try {
                                            context.startActivity(
                                                android.content.Intent(
                                                    android.content.Intent.ACTION_VIEW,
                                                    android.net.Uri.parse(url),
                                                ),
                                            )
                                        } catch (t: Throwable) {
                                            Pm.toast("Could not open the download")
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(PebbleDim.groupGap))
                PebblePrimaryButton(
                    text = "Check again",
                    onClick = {
                        releases = null
                        error = null
                    },
                )
            }
        }
    }
}
