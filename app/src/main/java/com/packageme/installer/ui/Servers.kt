package com.packageme.installer.ui

/** One public broker the Hall of Fame sync can travel over. */
data class SyncServer(
    val id: String,
    val name: String,
    val url: String,
    val note: String,
)

/**
 * The servers the app syncs over.
 *
 * These are the same four public MQTT brokers the web build tried in order:
 * no account, no key, no server of our own. The user can pick one and put them
 * in any order; the list in [PmPrefs.serverOrder] is that order.
 */
object SyncServers {
    val all =
        listOf(
            SyncServer("emqx", "EMQX", "wss://broker.emqx.io:8883", "Public broker · 8883"),
            SyncServer("hivemq", "HiveMQ", "wss://broker.hivemq.com:8883", "Public broker · 8883"),
            SyncServer("mosquitto", "Mosquitto", "wss://test.mosquitto.org:8883", "Public broker · 8883"),
            SyncServer("eclipse", "Eclipse", "wss://mqtt.eclipseprojects.io:8883", "Public broker · 8883"),
        )

    fun byId(id: String): SyncServer = all.firstOrNull { it.id == id } ?: all.first()
}
