package com.packageme.installer.ui.pebble

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble

/**
 * The one bottom sheet the app opens: a Pebble card that rises from the bottom.
 *
 * The surface is [PebblePal.card] with the card radius on its top corners and a
 * quiet handle — the same shape a card has, so a sheet reads as a card that came
 * up to ask a question rather than a second kind of surface.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PebbleSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    onClose: (() -> Unit)? = null,
    accent: androidx.compose.ui.graphics.Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (accent != null) {
        val base = pebble
        com.packageme.installer.ui.theme.ProvidePebblePal(
            com.packageme.installer.ui.theme.PebblePalette.tinted(base.dark, false, accent),
        ) {
            PebbleSheetBody(onDismiss, modifier, title, subtitle, onClose, content)
        }
        return
    }
    PebbleSheetBody(onDismiss, modifier, title, subtitle, onClose, content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PebbleSheetBody(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    onClose: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val pal = pebble
    if (com.packageme.installer.ui.PmPrefs.centreCard) {
        androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
            androidx.compose.material3.Surface(
                shape = RoundedCornerShape(PebbleDim.card),
                color = pal.card,
                tonalElevation = 0.dp,
            ) {
                Column(Modifier.fillMaxWidth().padding(bottom = 18.dp)) {
                    if (title != null) {
                        PebbleSheetHeader(title = title, subtitle = subtitle, onClose = onClose ?: onDismiss, handle = false)
                    }
                    content()
                }
            }
        }
        return
    }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = pal.card,
        contentColor = pal.ink,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = PebbleDim.card, topEnd = PebbleDim.card),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(pal.hair),
            )
        },
        modifier = modifier,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 22.dp),
        ) {
            if (title != null) {
                PebbleSheetHeader(title = title, subtitle = subtitle, onClose = onClose ?: onDismiss, handle = false)
            }
            content()
        }
    }
}

/** A confirmation, in Pebble's colours: a card, a sheet title, two pills. */
@Composable
fun PebbleConfirm(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "Cancel",
    danger: Boolean = false,
) {
    val pal = pebble
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = pal.card,
        shape = RoundedCornerShape(PebbleDim.card),
        title = { Text(title, style = PebbleType.sheetTitle, color = pal.ink) },
        text = { Text(message, style = PebbleType.body, color = pal.muted) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    confirmLabel,
                    style = PebbleType.pill,
                    color = if (danger) pal.danger else pal.accent,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(dismissLabel, style = PebbleType.pill, color = pal.muted)
            }
        },
    )
}

/** A single-line prompt, Pebble style. */
@Composable
fun PebblePrompt(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    placeholder: String = "",
) {
    val pal = pebble
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = pal.card,
        shape = RoundedCornerShape(PebbleDim.card),
        title = { Text(title, style = PebbleType.sheetTitle, color = pal.ink) },
        text = {
            PebbleSearchField(
                value = value,
                onValueChange = onValueChange,
                placeholder = placeholder,
                onSubmit = onConfirm,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, style = PebbleType.pill, color = pal.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", style = PebbleType.pill, color = pal.muted)
            }
        },
    )
}
