package com.packageme.installer.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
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
import com.packageme.installer.ui.pebble.PebbleSegmented
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble
import com.packageme.installer.ui.timeAgo

@Composable
fun HistoryScreen() {
    val hist = Pm.history
    var open by remember { mutableStateOf<HistRow?>(null) }
    var filter by remember { mutableStateOf("all") }
    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "History", eyebrow = "Every install this app performed")
            Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
                val segs = listOf("all" to "All", "ok" to "Installed", "fail" to "Failed")
                PebbleSegmented(
                    options = segs.map { it.second },
                    selected = segs.indexOfFirst { it.first == filter }.coerceAtLeast(0),
                    onSelect = { filter = segs[it].first },
                )
            }
            Spacer(Modifier.height(8.dp))
            val rows = hist.filter { filter == "all" || (if (filter == "ok") it.ok else !it.ok) }
            if (rows.isEmpty()) {
                PebbleEmpty(
                    title = if (hist.isEmpty()) "Installs appear here once you install something" else "Nothing matches this filter",
                    message = null,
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
                    items(rows.chunked(15), key = { it.first().ts.toString() + it.first().pkg }) { chunk ->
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
                    if (hist.isNotEmpty()) {
                        item {
                            PebblePill(text = "Clear install history · ${hist.size}", onClick = { Pm.clearHistory() })
                        }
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
