package com.packageme.installer.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import com.packageme.installer.Adb
import com.packageme.installer.AdbFind
import com.packageme.installer.AdbService
import com.packageme.installer.PairNotifier
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.pebble.PebbleBadge
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleGroup
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebblePrimaryButton
import com.packageme.installer.ui.pebble.PebbleSearchField
import com.packageme.installer.ui.pebble.PebbleTone
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble

/** Wireless debugging: find the port, connect over TLS, or hand the pairing command over. */
@Composable
fun AdbScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var host by remember { mutableStateOf("127.0.0.1") }
    var connectPort by remember { mutableStateOf(0) }
    var pairingPort by remember { mutableStateOf(0) }
    var stateMsg by remember { mutableStateOf("Not connected") }
    var connected by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }

    fun refresh() {
        connected = Adb.get().isConnected()
        if (connected) stateMsg = Adb.get().where()
    }

    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "Wireless debugging", eyebrow = "Talk to this phone’s own adb daemon — no root needed", onBack = onBack)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = PebbleDim.gutter)
                    .padding(bottom = 40.dp),
            ) {
                PebbleCard {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        Row {
                            Text("adb connection", style = PebbleType.row, color = pebble.ink, modifier = Modifier.weight(1f))
                            PebbleBadge(
                                text = if (connected) "On" else "Off",
                                tone = if (connected) PebbleTone.Ok else PebbleTone.Quiet,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(stateMsg, style = PebbleType.body, color = pebble.muted)
                        if (connectPort > 0 || pairingPort > 0) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Advertised — connect port $connectPort" +
                                    if (pairingPort > 0) ", pairing port $pairingPort" else "",
                                style = PebbleType.caption,
                                color = pebble.muted,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleGroup(header = "Address") {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        PebbleSearchField(value = host, onValueChange = { host = it }, placeholder = "host")
                        Spacer(Modifier.height(8.dp))
                        PebbleSearchField(
                            value = if (connectPort > 0) connectPort.toString() else "",
                            onValueChange = { connectPort = it.toIntOrNull() ?: 0 },
                            placeholder = "port",
                        )
                    }
                }

                Spacer(Modifier.height(PebbleDim.groupGap))

                PebblePrimaryButton(
                    text = if (connected) "Reconnect" else "Connect",
                    onClick = {
                        Thread {
                            try {
                                val msg = Adb.get().connect(host, connectPort, 8000, true)
                                stateMsg = msg
                                connected = true
                                AdbService.start(context, host, connectPort, true)
                            } catch (t: Throwable) {
                                stateMsg = t.message ?: "Could not connect"
                                connected = false
                            }
                        }.start()
                    },
                )
                Spacer(Modifier.height(10.dp))
                Row {
                    PebblePill(
                        text = if (searching) "Searching…" else "Find port",
                        onClick = {
                            searching = true
                            AdbFind.discover(
                                context,
                                object : AdbFind.Done {
                                    override fun on(cp: Int, pp: Int, h: String) {
                                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                                            connectPort = cp
                                            pairingPort = pp
                                            if (h.isNotEmpty()) host = h
                                            searching = false
                                            Pm.toast(
                                                if (cp == 0 && pp == 0) "No wireless debugging service advertised yet"
                                                else "Ports found",
                                            )
                                        }
                                    }
                                },
                            )
                        },
                    )
                    Spacer(Modifier.padding(horizontal = 5.dp))
                    PebblePill(
                        text = "Disconnect",
                        onClick = {
                            try {
                                Adb.get().close()
                            } catch (t: Throwable) {
                            }
                            AdbService.stop(context)
                            connected = false
                            stateMsg = "Not connected"
                        },
                    )
                }

                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleGroup(header = "Pairing", footer = "Wireless debugging on Android 11+ only accepts a paired key over TLS. Open Wireless debugging → Pair device with pairing code and type the six digits there.") {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        Text(
                            if (pairingPort > 0) "Pairing service on $host:$pairingPort" else "No pairing service advertised yet — tap Find port",
                            style = PebbleType.body,
                            color = pebble.muted,
                        )
                        Spacer(Modifier.height(8.dp))
                        PebblePill(
                            text = "Ask to pair",
                            onClick = {
                                if (pairingPort > 0) PairNotifier.ask(context, host, pairingPort)
                                else Pm.toast("Still looking for the pairing service")
                            },
                        )
                    }
                }
            }
        }
    }
}
