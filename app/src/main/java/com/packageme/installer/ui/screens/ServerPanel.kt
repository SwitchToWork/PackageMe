package com.packageme.installer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.packageme.installer.ui.PmPrefs
import com.packageme.installer.ui.SyncServers
import com.packageme.installer.ui.pebble.PebbleBadge
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebbleSheet
import com.packageme.installer.ui.pebble.PebbleTone
import com.packageme.installer.ui.pebble.pebblePress
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble

/**
 * The server panel.
 *
 * All the servers sit in one horizontal row the thumb can flick through — the
 * row is bottom-anchored like every other control in the app. Tapping a card
 * makes it the server the sync uses; "Customise position" adds the left/right
 * arrows so the order in the row is the user's own, and that order is kept.
 */
@Composable
fun ServerPanel(onDismiss: () -> Unit) {
    val order = PmPrefs.serverOrder
    val selected = PmPrefs.serverSelected
    var customise by remember { mutableStateOf(false) }

    PebbleSheet(
        onDismiss = onDismiss,
        title = "Servers",
        subtitle = "The Hall of Fame sync travels over one of these public brokers",
    ) {
        Column(Modifier.fillMaxWidth()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = PebbleDim.gutter),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(order, key = { it }) { id ->
                    val s = SyncServers.byId(id)
                    ServerCard(
                        name = s.name,
                        url = s.url,
                        note = s.note,
                        selected = id == selected,
                        customise = customise,
                        canLeft = order.indexOf(id) > 0,
                        canRight = order.indexOf(id) < order.lastIndex,
                        onSelect = { PmPrefs.setServerSelected(id) },
                        onLeft = { PmPrefs.moveServer(id, -1) },
                        onRight = { PmPrefs.moveServer(id, 1) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.padding(horizontal = PebbleDim.gutter),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PebblePill(
                    text = if (customise) "Done" else "Customise position",
                    selected = customise,
                    icon = Icons.Rounded.Tune,
                    onClick = { customise = !customise },
                )
                Spacer(Modifier.width(10.dp))
                if (customise) {
                    PebblePill(
                        text = "Reset order",
                        onClick = { PmPrefs.resetServerOrder() },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "The selected server is the one the app connects to first; the rest are fallbacks in the order you set.",
                style = PebbleType.caption,
                color = pebble.muted,
                modifier = Modifier.padding(horizontal = PebbleDim.gutter),
            )
        }
    }
}

@Composable
private fun ServerCard(
    name: String,
    url: String,
    note: String,
    selected: Boolean,
    customise: Boolean,
    canLeft: Boolean,
    canRight: Boolean,
    onSelect: () -> Unit,
    onLeft: () -> Unit,
    onRight: () -> Unit,
) {
    val pal = pebble
    val interaction = remember { MutableInteractionSource() }
    PebbleCard(
        modifier = Modifier
            .width(190.dp)
            .pebblePress(interaction)
            .clip(RoundedCornerShape(PebbleDim.card))
            .clickable(interactionSource = interaction, indication = null) { onSelect() },
        radius = PebbleDim.card,
        color = if (selected) pal.soft else pal.card,
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.Dns,
                    contentDescription = null,
                    tint = if (selected) pal.accentDeep else pal.muted,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(name, style = PebbleType.row, color = pal.ink)
            }
            Spacer(Modifier.height(6.dp))
            Text(url.removePrefix("wss://"), style = PebbleType.caption, color = pal.muted, maxLines = 1)
            Spacer(Modifier.height(8.dp))
            PebbleBadge(
                text = if (selected) "Selected" else note,
                tone = if (selected) PebbleTone.Accent else PebbleTone.Quiet,
            )
            if (customise) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ArrowButton(Icons.Rounded.ChevronLeft, "Move left", canLeft, onLeft)
                    Spacer(Modifier.width(10.dp))
                    ArrowButton(Icons.Rounded.ChevronRight, "Move right", canRight, onRight)
                }
            }
        }
    }
}

@Composable
private fun ArrowButton(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, enabled: Boolean, onClick: () -> Unit) {
    val pal = pebble
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(PebbleDim.pill))
            .background(if (enabled) pal.chip else pal.hair.copy(alpha = 0.4f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, tint = if (enabled) pal.ink else pal.muted, modifier = Modifier.size(22.dp))
    }
}
