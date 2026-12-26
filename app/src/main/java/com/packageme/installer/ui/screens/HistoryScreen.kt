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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.packageme.installer.ui.HistRow
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.pebble.PebbleBadge
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleDivider
import com.packageme.installer.ui.pebble.PebbleEmpty
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebbleTone
import com.packageme.installer.ui.pebble.PebbleSheet
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble
import com.packageme.installer.ui.timeAgo

@Composable
fun HistoryScreen() {
    val hist = Pm.history
    var open by remember { mutableStateOf<HistRow?>(null) }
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
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(PebbleDim.groupGap),
                ) {
                    items(hist.chunked(15), key = { it.first().ts.toString() + it.first().pkg }) { chunk ->
                        PebbleCard {
                            chunk.forEachIndexed { i, row ->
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
                                    onClick = { open = row },
                                )
                                if (i < chunk.lastIndex) PebbleDivider(startInset = PebbleDim.cardPad)
                            }
                        }
                    }
                    item {
                        PebblePill(text = "Clear history", onClick = { Pm.clearHistory() })
                    }
                }
            }
        }
    }

    open?.let { row ->
        PebbleSheet(onDismiss = { open = null }, title = row.label.ifEmpty { row.pkg }, subtitle = row.pkg) {
            Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
                PebbleCard {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        Text("Result", style = PebbleType.label, color = pebble.muted)
                        Text(if (row.ok) "Installed" else "Failed", style = PebbleType.row, color = pebble.ink)
                        if (row.version.isNotEmpty()) {
                            Text("Version ${row.version}", style = PebbleType.body, color = pebble.muted)
                        }
                        if (row.method.isNotEmpty()) {
                            Text("Method: ${row.method}", style = PebbleType.body, color = pebble.muted)
                        }
                        if (row.code.isNotEmpty()) {
                            Text("Code: ${row.code}", style = PebbleType.body, color = pebble.muted)
                        }
                        if (row.message.isNotEmpty()) {
                            Text(row.message, style = PebbleType.caption, color = pebble.muted)
                        }
                        Text(timeAgo(row.ts), style = PebbleType.caption, color = pebble.muted)
                    }
                }
            }
        }
    }
}
