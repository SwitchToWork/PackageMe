package com.packageme.installer.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Text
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
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebblePrimaryButton
import com.packageme.installer.ui.pebble.PebblePrompt
import com.packageme.installer.ui.pebble.PebbleRoundButton
import com.packageme.installer.ui.pebble.PebbleSheet
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble
import org.json.JSONArray
import org.json.JSONObject

/** One person on the Hall of Fame. */
data class FameMember(
    val login: String = "",
    val telegram: String = "",
    val name: String = "",
    val helped: String = "",
)

/** The list the app ships with — the same two the web UI carried. */
val FAME_DEFAULT =
    listOf(
        FameMember(login = "SwitchToMonk", helped = "Built PackageMe and the Gitly design language it uses."),
        FameMember(telegram = "WorkFluentAgency", helped = "Owned by WorkFluently — design and support."),
    )

/**
 * The Hall of Fame list, kept on the device the way the web UI kept it in
 * localStorage: the owner (admin) edits it, everyone else reads the copy.
 */
object FameStore {
    private const val FILE = "pm_ui"
    private const val KEY = "fameMembers"
    private const val ADMIN = "fameAdmin"

    private fun toJson(m: FameMember): JSONObject =
        JSONObject().put("login", m.login).put("telegram", m.telegram).put("name", m.name).put("helped", m.helped)

    private fun fromJson(o: JSONObject): FameMember =
        FameMember(
            login = o.optString("login"),
            telegram = o.optString("telegram"),
            name = o.optString("name"),
            helped = o.optString("helped"),
        )

    fun all(context: Context): List<FameMember> {
        val raw = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null) ?: return FAME_DEFAULT
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }.ifEmpty { FAME_DEFAULT }
        } catch (t: Throwable) {
            FAME_DEFAULT
        }
    }

    fun save(context: Context, list: List<FameMember>) {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }

    fun isAdmin(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(ADMIN, false)

    fun setAdmin(context: Context, on: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(ADMIN, on).apply()
    }
}

@Composable
fun FameScreen(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var showServers by remember { mutableStateOf(false) }
    var members by remember { mutableStateOf(FameStore.all(context)) }
    var admin by remember { mutableStateOf(FameStore.isAdmin(context)) }
    var editing by remember { mutableStateOf<Int?>(null) }
    var adding by remember { mutableStateOf(false) }

    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(
                title = "Hall of Fame",
                eyebrow = "The people who helped",
                onBack = onBack,
                actions = {
                    PebbleRoundButton(
                        icon = Icons.Rounded.Sync,
                        description = "Sync",
                        onClick = { com.packageme.installer.ui.SyncClient.start() },
                    )
                    PebbleRoundButton(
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
                        members.forEachIndexed { i, m ->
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
                                onClick = if (admin) ({ editing = i }) else null,
                            )
                            if (i < members.lastIndex) PebbleDivider(startInset = PebbleDim.cardPad)
                        }
                    }
                }
                if (admin) {
                    item {
                        Spacer(Modifier.height(PebbleDim.groupGap))
                        PebblePrimaryButton(
                            text = "Add a person",
                            icon = Icons.Rounded.Add,
                            onClick = { adding = true },
                        )
                    }
                }
            }
        }
    }

    if (showServers) ServerPanel { showServers = false }

    if (adding) {
        MemberSheet(
            initial = FameMember(),
            onSave = { m ->
                val next = members + m
                members = next
                FameStore.save(context, next)
                adding = false
            },
            onDelete = null,
            onDismiss = { adding = false },
        )
    }

    editing?.let { index ->
        val m = members.getOrNull(index)
        if (m != null) {
            MemberSheet(
                initial = m,
                onSave = { updated ->
                    val next = members.toMutableList().also { it[index] = updated }
                    members = next
                    FameStore.save(context, next)
                    editing = null
                },
                onDelete = {
                    val next = members.toMutableList().also { it.removeAt(index) }
                    members = next
                    FameStore.save(context, next)
                    editing = null
                },
                onDismiss = { editing = null },
            )
        }
    }
}

@Composable
private fun MemberSheet(
    initial: FameMember,
    onSave: (FameMember) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var m by remember { mutableStateOf(initial) }
    PebbleSheet(onDismiss = onDismiss, title = if (onDelete == null) "Add a person" else "Edit person") {
        Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
            PebblePromptField("Name", m.name) { m = m.copy(name = it) }
            PebblePromptField("GitHub login", m.login) { m = m.copy(login = it) }
            PebblePromptField("Telegram", m.telegram) { m = m.copy(telegram = it) }
            PebblePromptField("What they helped with", m.helped) { m = m.copy(helped = it) }
            Spacer(Modifier.height(10.dp))
            PebblePrimaryButton(text = "Save", onClick = { onSave(m) })
            if (onDelete != null) {
                Spacer(Modifier.height(10.dp))
                PebblePill(text = "Remove", icon = Icons.Rounded.DeleteOutline, onClick = onDelete)
            }
        }
    }
}

@Composable
private fun PebblePromptField(label: String, value: String, onValue: (String) -> Unit) {
    Text(label, style = PebbleType.label, color = pebble.muted, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
    com.packageme.installer.ui.pebble.PebbleSearchField(value = value, onValueChange = onValue, placeholder = label)
}

/** The admin login sheet: the code name and the password the web UI checked. */
@Composable
fun FameAdminLogin(onDone: (Boolean) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    PebbleSheet(onDismiss = onDismiss, title = "Admin access", subtitle = "The Hall of Fame is edited only by the owner") {
        Column(Modifier.padding(horizontal = PebbleDim.gutter)) {
            Text("Code name", style = PebbleType.label, color = pebble.muted)
            com.packageme.installer.ui.pebble.PebbleSearchField(value = name, onValueChange = { name = it }, placeholder = "Code name")
            Spacer(Modifier.height(8.dp))
            Text("Password", style = PebbleType.label, color = pebble.muted)
            com.packageme.installer.ui.pebble.PebbleSearchField(value = pass, onValueChange = { pass = it }, placeholder = "Password")
            Spacer(Modifier.height(12.dp))
            PebblePrimaryButton(
                text = "Unlock",
                onClick = {
                    val ok = name.trim().equals("SwitchToMonk", ignoreCase = true) && pass == "BonkerUnkilBonki"
                    onDone(ok)
                },
            )
        }
    }
}
