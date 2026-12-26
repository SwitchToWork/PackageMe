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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.packageme.installer.Net
import com.packageme.installer.ui.PmPrefs
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble
import org.json.JSONArray
import org.json.JSONObject

/**
 * Developer view: GitHub counts every download of every asset, so the releases
 * of the update repository show how they actually did.
 */
@Composable
fun DownloadsScreen(onBack: () -> Unit) {
    var releases by remember { mutableStateOf<List<JSONObject>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        Thread {
            try {
                val body = Net.getText("https://api.github.com/repos/${PmPrefs.updRepo}/releases?per_page=100")
                val arr = JSONArray(body)
                releases = (0 until arr.length()).map { arr.getJSONObject(it) }
            } catch (t: Throwable) {
                error = t.message ?: "Could not reach GitHub"
            }
        }.start()
    }

    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "Downloads", eyebrow = "How the releases did", onBack = onBack)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = PebbleDim.gutter)
                    .padding(bottom = 40.dp),
            ) {
                error?.let { Text("Could not load: $it", style = PebbleType.body, color = pebble.danger) }
                if (releases == null && error == null) {
                    Text("Reading the releases…", style = PebbleType.body, color = pebble.muted)
                }
                releases?.forEach { r ->
                    val assets = r.optJSONArray("assets") ?: JSONArray()
                    var total = 0
                    for (i in 0 until assets.length()) total += assets.getJSONObject(i).optInt("download_count")
                    Spacer(Modifier.height(10.dp))
                    PebbleCard {
                        Column(Modifier.padding(PebbleDim.cardPad)) {
                            Text(r.optString("name", r.optString("tag_name")), style = PebbleType.row, color = pebble.ink)
                            Text("${r.optString("tag_name")} · $total downloads", style = PebbleType.caption, color = pebble.muted)
                            for (i in 0 until assets.length()) {
                                val a = assets.getJSONObject(i)
                                Text(
                                    "${a.optString("name")} · ${a.optInt("download_count")}",
                                    style = PebbleType.caption,
                                    color = pebble.muted,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
