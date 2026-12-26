package com.packageme.installer.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Text
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleDivider
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble

/** One person on the Hall of Fame. */
data class FameMember(val login: String = "", val telegram: String = "", val name: String = "", val helped: String = "")

/** The list the app ships with — the same two the web UI carried. */
val FAME_DEFAULT =
    listOf(
        FameMember(login = "SwitchToMonk", helped = "Built PackageMe and the Gitly design language it uses."),
        FameMember(telegram = "WorkFluentAgency", helped = "Owned by WorkFluently — design and support."),
    )

@Composable
fun FameScreen(onBack: () -> Unit) {
    var showServers by remember { mutableStateOf(false) }
    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(
                title = "Hall of Fame",
                eyebrow = "The people who helped",
                onBack = onBack,
                actions = {
                    com.packageme.installer.ui.pebble.PebbleRoundButton(
                        icon = Icons.Rounded.Sync,
                        description = "Sync",
                        onClick = { com.packageme.installer.ui.SyncClient.start() },
                    )
                    com.packageme.installer.ui.pebble.PebbleRoundButton(
                        icon = Icons.Rounded.Dns,
                        description = "Servers",
                        onClick = { showServers = true },
                    )
                },
            )
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = PebbleDim.gutter,
                    end = PebbleDim.gutter,
                    bottom = 40.dp,
                ),
            ) {
                item {
                    PebbleCard {
                        FAME_DEFAULT.forEachIndexed { i, m ->
                            PebbleNavRow(
                                title = m.name.ifEmpty { m.login.ifEmpty { m.telegram } },
                                subtitle = m.helped,
                                icon = if (m.login.isNotEmpty()) Icons.Rounded.Code else Icons.Rounded.Favorite,
                                trailing = {
                                    Text(
                                        if (m.login.isNotEmpty()) "@${m.login}" else "@${m.telegram}",
                                        style = PebbleType.caption,
                                        color = pebble.muted,
                                    )
                                },
                            )
                            if (i < FAME_DEFAULT.lastIndex) PebbleDivider(startInset = PebbleDim.cardPad)
                        }
                    }
                }
            }
        }
    }
    if (showServers) ServerPanel { showServers = false }
}
