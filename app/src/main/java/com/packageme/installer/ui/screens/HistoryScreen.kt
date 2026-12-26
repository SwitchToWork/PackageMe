package com.packageme.installer.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.pebble.PebbleBadge
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleEmpty
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebbleTone
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble
import com.packageme.installer.ui.timeAgo

@Composable
fun HistoryScreen() {
    val hist = Pm.history
    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "History", eyebrow = "Everything the installer did")
            if (hist.isEmpty()) {
                PebbleEmpty(
                    title = "Nothing installed yet",
                    message = "Your last installs will appear here.",
                    icon = Icons.Rounded.History,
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
                    item {
                        PebblePill(text = "Clear history", selected = false, onClick = { Pm.clearHistory() })
                    }
                    items(hist, key = { it.ts.toString() + it.pkg }) { row ->
                        Column(Modifier.padding(top = 8.dp)) {
                            PebbleCard(radius = PebbleDim.panel) {
                                PebbleNavRow(
                                    title = row.label.ifEmpty { row.pkg },
                                    subtitle = buildString {
                                        if (row.version.isNotEmpty()) append(row.version).append(" · ")
                                        append(timeAgo(row.ts))
                                        if (!row.ok && row.code.isNotEmpty()) append(" · ").append(row.code)
                                    },
                                    leading = { AppIcon(row.pkg, size = 40) },
                                    trailing = {
                                        PebbleBadge(
                                            text = if (row.ok) "Installed" else "Failed",
                                            tone = if (row.ok) PebbleTone.Ok else PebbleTone.Warn,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
