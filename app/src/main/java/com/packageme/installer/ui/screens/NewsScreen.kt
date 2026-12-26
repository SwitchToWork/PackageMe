package com.packageme.installer.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import com.packageme.installer.ui.pebble.PebbleBadge
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebbleSegmented
import com.packageme.installer.ui.pebble.PebbleTone
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble

/** One announcement: the in-app news list the web UI shipped with. */
data class Announcement(
    val id: String,
    val tag: String,
    val date: String,
    val title: String,
    val body: String,
)

val ANNOUNCEMENTS =
    listOf(
        Announcement("166", "FASTER", "2026-11-14", "Root installs skip the pipe", "With root the package goes straight to pm from /data/local/tmp instead of streaming through the app. That removes the second copy of every byte, which is most of the wait on a big APK."),
        Announcement("165", "NEW", "2026-11-14", "Hall of Fame", "A tab beside Announcements: the people who helped, with their picture, their about and their handles. Tapping someone opens a card; tapping their picture opens the full page, every handle on its own line with its own mark."),
        Announcement("164", "FASTER", "2026-11-14", "Installs are quicker", "The package is streamed in 512 KB chunks instead of 64 KB, the session copy uses 256 KB buffers, and the integrity scan is skipped where it only repeated work."),
        Announcement("163", "NEW", "2026-11-14", "It asks for its own permission", "Root and Shizuku are requested at start-up, so the prompt appears by itself instead of sending you into the root manager."),
        Announcement("162", "NEW", "2026-11-13", "Settings is four tabs", "Installing · Appearance · Network · Advanced. A feature is one tap away instead of a long scroll, and the rows no longer clip their labels."),
        Announcement("161", "NEW", "2026-11-13", "System font", "Settings › Appearance › System font uses the phone’s own font instead of the bundled one. Code stays monospace."),
        Announcement("160", "NEW", "2026-11-13", "Automatic with progress", "A fourth install mode: it installs by itself and keeps the progress sheet on screen, so you watch and tap nothing."),
        Announcement("159", "NEW", "2026-11-12", "Uninstall from inside PackageMe", "The Apps tab has an Uninstall apps screen: search, then remove through Root, Shizuku or wireless debugging with PackageMe’s own confirmation."),
        Announcement("158", "FIX", "2026-11-12", "Default installer, the honest way", "The button now uses the same two hidden calls InstallerX Revived uses — clear the other handlers, register this app — through root or Shizuku. No chooser, no “Always”."),
        Announcement("157", "NEW", "2026-11-11", "Updates from GitHub", "The app checks SwitchToWork/PackageMe at start-up and offers a newer release on the Install page, with its notes shown in full."),
    )

private fun readSeen(context: Context): Set<String> {
    val raw = context.getSharedPreferences("pm_ui", Context.MODE_PRIVATE).getString("annSeen", null) ?: return emptySet()
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { arr.getString(it) }.toSet()
    } catch (t: Throwable) {
        emptySet()
    }
}

private fun writeSeen(context: Context, ids: Set<String>) {
    val arr = JSONArray()
    ids.forEach { arr.put(it) }
    context.getSharedPreferences("pm_ui", Context.MODE_PRIVATE).edit().putString("annSeen", arr.toString()).apply()
}

@Composable
fun NewsScreen(onFame: () -> Unit) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    var seen by remember { mutableStateOf(readSeen(context)) }
    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "News", eyebrow = "What is new in PackageMe")
            Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
                PebbleSegmented(
                    options = listOf("Announcements", "Hall of Fame"),
                    selected = tab,
                    onSelect = {
                        tab = it
                        if (it == 1) onFame()
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.padding(horizontal = PebbleDim.gutter)) {
                val unread = ANNOUNCEMENTS.count { it.id !in seen }
                PebblePill(
                    text = if (unread == 0) "All read" else "Mark all as read ($unread)",
                    onClick = {
                        seen = ANNOUNCEMENTS.map { it.id }.toSet()
                        writeSeen(context, seen)
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = PebbleDim.gutter,
                    end = PebbleDim.gutter,
                    bottom = PebbleDim.navClearance,
                ),
            ) {
                items(ANNOUNCEMENTS, key = { it.id }) { a ->
                    Column(Modifier.padding(vertical = 6.dp)) {
                        PebbleCard {
                            Column(Modifier.padding(PebbleDim.cardPad)) {
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    PebbleBadge(
                                        text = a.tag,
                                        tone = when (a.tag) {
                                            "FIX" -> PebbleTone.Warn
                                            "FASTER" -> PebbleTone.Accent
                                            else -> PebbleTone.Ok
                                        },
                                    )
                                    if (a.id !in seen) {
                                        Spacer(Modifier.width(6.dp))
                                        PebbleBadge(text = "New", tone = PebbleTone.Accent)
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(a.title, style = PebbleType.row, color = pebble.ink)
                                Text(a.date, style = PebbleType.caption, color = pebble.muted)
                                Spacer(Modifier.height(6.dp))
                                Text(a.body, style = PebbleType.body, color = pebble.muted)
                            }
                        }
                    }
                }
            }
        }
    }
}
