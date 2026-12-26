package com.packageme.installer.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.packageme.installer.Journal
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble

@Composable
fun LogsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(Journal.read()) }
    val scroll = rememberScrollState()

    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "Logs", eyebrow = "What the installer did", onBack = onBack)
            Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
                Row {
                    PebblePill(
                        text = "Refresh",
                        onClick = { text = Journal.read() },
                    )
                    Spacer(Modifier.padding(horizontal = 5.dp))
                    PebblePill(
                        text = "Copy",
                        onClick = {
                            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("PackageMe log", Journal.dump(context)))
                            Pm.toast("Log copied")
                        },
                    )
                    Spacer(Modifier.padding(horizontal = 5.dp))
                    PebblePill(
                        text = "Clear",
                        onClick = {
                            Journal.clear()
                            text = ""
                            Pm.toast("Log cleared")
                        },
                    )
                }
                Spacer(Modifier.height(10.dp))
                PebbleCard {
                    Text(
                        text = text.ifEmpty { "Nothing logged yet." },
                        style = PebbleType.caption,
                        color = pebble.muted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scroll)
                            .padding(PebbleDim.cardPad),
                    )
                }
            }
        }
    }
}
