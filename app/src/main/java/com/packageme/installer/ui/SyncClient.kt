package com.packageme.installer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.packageme.installer.Sync

/**
 * The Hall of Fame sync over the public brokers.
 *
 * The selected server is tried first; if it does not answer, the rest are tried
 * in the order the user set in the server panel. That order lives in
 * [PmPrefs.serverOrder] and the selected one in [PmPrefs.serverSelected].
 */
object SyncClient {
    private val sync = Sync()
    private const val TOPIC = "packageme/hof/v1/6c1f9a72b4"

    var connected by mutableStateOf(false)
        private set

    var stateText by mutableStateOf("")
        private set

    var lastPayload by mutableStateOf<String?>(null)
        private set

    fun start() {
        val order = PmPrefs.serverOrder
        val selected = PmPrefs.serverSelected
        val ordered = listOf(selected) + order.filter { it != selected }
        tryNext(ordered, 0)
    }

    private fun tryNext(list: List<String>, i: Int) {
        if (i >= list.size) {
            connected = false
            stateText = "no server answered"
            return
        }
        val s = SyncServers.byId(list[i])
        sync.start(
            s.url,
            TOPIC,
            object : Sync.Sink {
                override fun onMessage(payload: String) {
                    lastPayload = payload
                }

                override fun onState(ok: Boolean, why: String) {
                    if (ok) {
                        connected = true
                        stateText = s.name
                    } else {
                        tryNext(list, i + 1)
                    }
                }
            },
        )
    }

    fun publish(json: String): Boolean = sync.publish(json, true)

    fun stop() {
        try {
            sync.stop()
        } catch (t: Throwable) {
        }
        connected = false
    }
}
