package com.packageme.installer.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleDivider
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebblePrimaryButton
import com.packageme.installer.ui.pebble.PebbleRoundButton
import com.packageme.installer.ui.pebble.PebbleSearchField
import com.packageme.installer.ui.pebble.PebbleSheet
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/**
 * The Hall of Fame.
 *
 * The list is one small JSON message on a public ntfy topic — no account, no key,
 * no server of ours — and every device keeps a cached copy, so the people stay
 * listed whatever happens to any single account. Names, pictures and about come
 * from each member's public GitHub / Telegram page.
 */
@Composable
fun FameScreen(onBack: () -> Unit) {
    val hof = Pm.hof
    val context = LocalContext.current
    var person by remember { mutableStateOf<JSONObject?>(null) }
    var editing by remember { mutableStateOf<JSONObject?>(null) }
    var adding by remember { mutableStateOf(false) }
    var login by remember { mutableStateOf(false) }
    var showServers by remember { mutableStateOf(false) }

    // One pass now and one a minute while the page is open.
    LaunchedEffect(Unit) {
        hof.refresh()
        while (true) {
            delay(60_000)
            hof.refresh()
        }
    }

    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(
                title = "Hall of Fame",
                eyebrow = "People who helped build PackageMe",
                onBack = onBack,
                actions = {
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
                if (hof.admin) {
                    item {
                        PebbleCard {
                            Row(Modifier.padding(PebbleDim.cardPad), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PebblePill(text = "Add", icon = Icons.Rounded.Add, onClick = { adding = true })
                                PebblePill(
                                    text = "Refresh all",
                                    icon = Icons.Rounded.Refresh,
                                    onClick = { hof.refresh(force = true) },
                                )
                                PebblePill(text = "Publish", icon = Icons.Rounded.Send, onClick = { hof.publish() })
                                PebblePill(text = "Sign out", icon = Icons.Rounded.Logout, onClick = { hof.signOut() })
                            }
                        }
                        Spacer(Modifier.height(PebbleDim.groupGap))
                    }
                }
                hof.upload?.let { text ->
                    item {
                        Text(
                            text,
                            style = PebbleType.caption,
                            color = pebble.muted,
                            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp),
                        )
                    }
                }
                if (hof.members.isEmpty()) {
                    item {
                        Text(
                            if (hof.syncing) "Syncing the Hall of Fame…" else "Nobody here yet.",
                            style = PebbleType.body,
                            color = pebble.muted,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                } else {
                    item {
                        PebbleCard {
                            hof.members.forEachIndexed { i, m ->
                                val about = hof.about(m).ifBlank { hof.contribution(m).lineSequence().firstOrNull().orEmpty() }
                                    .ifBlank { "@" + hof.handle(m) }
                                PebbleNavRow(
                                    title = hof.label(m),
                                    subtitle = about,
                                    leading = { MemberPhoto(hof, m, 44.dp) },
                                    chevron = true,
                                    onClick = { person = m },
                                )
                                if (i < hof.members.lastIndex) PebbleDivider(startInset = PebbleDim.cardPad)
                            }
                        }
                    }
                }
                if (hof.syncing && hof.members.isNotEmpty()) {
                    item {
                        Text(
                            "Updating profiles…",
                            style = PebbleType.caption,
                            color = pebble.muted,
                            modifier = Modifier.padding(start = 6.dp, top = 8.dp),
                        )
                    }
                }
                item {
                    Text(
                        "Thank you to everyone who contributed. Profile pictures and names come from their public GitHub and Telegram pages.",
                        style = PebbleType.caption,
                        color = pebble.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, start = 6.dp, end = 6.dp),
                    )
                }
            }
        }
    }

    if (showServers) ServerPanel { showServers = false }

    person?.let { m ->
        PersonSheet(
            hof = hof,
            m = m,
            onClose = { person = null },
            onEdit = {
                editing = m
                person = null
            },
            onRemove = {
                hof.remove(m)
                person = null
            },
        )
    }
    if (adding) PersonForm(hof, null, onClose = { adding = false })
    editing?.let { PersonForm(hof, it, onClose = { editing = null }) }
    if (login) AdminLogin(hof, onClose = { login = false })

    // keep the context referenced so a future link handler can use it
    context.packageName
}

@Composable
private fun MemberPhoto(hof: com.packageme.installer.ui.HallOfFame, m: JSONObject, size: Dp) {
    val path = m.optString("picLocal")
    val bmp =
        remember(path) {
            if (path.isNotEmpty()) {
                try {
                    BitmapFactory.decodeFile(path)?.asImageBitmap()
                } catch (t: Throwable) {
                    null
                }
            } else {
                null
            }
        }
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = null,
            modifier = Modifier.size(size).clip(CircleShape),
        )
    } else {
        Box(
            Modifier.size(size).clip(CircleShape).background(pebble.panel),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                hof.label(m).removePrefix("@").take(1).uppercase(),
                style = PebbleType.row.copy(fontWeight = FontWeight.Bold),
                color = pebble.muted,
            )
        }
    }
}

@Composable
private fun PersonSheet(
    hof: com.packageme.installer.ui.HallOfFame,
    m: JSONObject,
    onClose: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    val gh = hof.clean(m.optString("login"))
    val tg = hof.clean(m.optString("telegram"))
    val items =
        hof.contribution(m).lines().map { it.replace(Regex("^\\s*[-•*·]\\s*"), "").trim() }.filter { it.isNotBlank() }
    val links =
        runCatching { m.optJSONArray("links")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } }
            .getOrNull().orEmpty().filter { it.optString("url").isNotBlank() }

    fun open(url: String) {
        try {
            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
        } catch (t: Throwable) {
        }
    }

    PebbleSheet(onDismiss = onClose) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                MemberPhoto(hof, m, 96.dp)
                Spacer(Modifier.height(12.dp))
                Text(hof.label(m), style = PebbleType.sheetTitle, color = pebble.ink, textAlign = TextAlign.Center)
                if (hof.about(m).isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(hof.about(m), style = PebbleType.body, color = pebble.muted, textAlign = TextAlign.Center)
                }
            }
            Spacer(Modifier.height(12.dp))
            if (tg.isNotEmpty() || gh.isNotEmpty()) {
                PebbleCard {
                    if (tg.isNotEmpty()) {
                        PebbleNavRow(
                            title = "@$tg",
                            subtitle = "Telegram",
                            icon = Icons.Rounded.Send,
                            chevron = true,
                            onClick = { open("https://t.me/$tg") },
                        )
                    }
                    if (tg.isNotEmpty() && gh.isNotEmpty()) PebbleDivider(startInset = PebbleDim.cardPad)
                    if (gh.isNotEmpty()) {
                        PebbleNavRow(
                            title = "@$gh",
                            subtitle = "GitHub",
                            icon = Icons.Rounded.Code,
                            chevron = true,
                            onClick = { open("https://github.com/$gh") },
                        )
                    }
                }
                Spacer(Modifier.height(PebbleDim.groupGap))
            }
            if (items.isNotEmpty()) {
                PebbleCard {
                    items.forEachIndexed { i, line ->
                        PebbleNavRow(title = line, icon = Icons.Rounded.Favorite)
                        if (i < items.lastIndex) PebbleDivider(startInset = PebbleDim.cardPad)
                    }
                }
                Spacer(Modifier.height(PebbleDim.groupGap))
            }
            if (m.optString("contact").isNotBlank()) {
                PebbleCard {
                    PebbleNavRow(title = "Contact", subtitle = m.optString("contact"), icon = Icons.Rounded.Link)
                }
                Spacer(Modifier.height(PebbleDim.groupGap))
            }
            if (links.isNotEmpty()) {
                PebbleCard {
                    links.forEachIndexed { i, l ->
                        PebbleNavRow(
                            title = l.optString("label").ifBlank { l.optString("url") },
                            subtitle = l.optString("url"),
                            icon = Icons.Rounded.Link,
                            chevron = true,
                            onClick = { open(l.optString("url")) },
                        )
                        if (i < links.lastIndex) PebbleDivider(startInset = PebbleDim.cardPad)
                    }
                }
                Spacer(Modifier.height(PebbleDim.groupGap))
            }
            if (hof.admin) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PebblePrimaryButton(text = "Edit", onClick = onEdit, modifier = Modifier.weight(1f))
                    PebblePill(text = "Remove", icon = Icons.Rounded.DeleteOutline, onClick = onRemove)
                }
            }
        }
    }
}

@Composable
private fun PersonForm(hof: com.packageme.installer.ui.HallOfFame, old: JSONObject?, onClose: () -> Unit) {
    var login by remember { mutableStateOf(old?.optString("login").orEmpty()) }
    var tg by remember { mutableStateOf(old?.optString("telegram").orEmpty()) }
    var name by remember { mutableStateOf(old?.optString("name").orEmpty()) }
    var helped by remember { mutableStateOf(old?.optString("helped").orEmpty()) }
    var bio by remember { mutableStateOf(old?.optString("bio").orEmpty()) }
    var contact by remember { mutableStateOf(old?.optString("contact").orEmpty()) }
    var links by remember {
        mutableStateOf(
            old?.optJSONArray("links")?.let { a ->
                (0 until a.length()).joinToString("\n") {
                    a.getJSONObject(it).let { o -> (o.optString("label") + " | " + o.optString("url")).trim(' ', '|') }
                }
            }.orEmpty(),
        )
    }

    PebbleSheet(onDismiss = onClose, title = if (old == null) "Add a person" else "Edit person", subtitle = "Name, picture and about are fetched from their public pages") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Field("GitHub username", login) { login = it }
            Field("Telegram username", tg) { tg = it }
            Field("Name (optional, otherwise fetched)", name) { name = it }
            Field("What they contributed (one per line)", helped) { helped = it }
            Field("About (optional, otherwise fetched)", bio) { bio = it }
            Field("Contact (optional)", contact) { contact = it }
            Field("Links (one per line: label | address)", links) { links = it }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PebblePrimaryButton(
                    text = "Save",
                    onClick = {
                        val gh = hof.clean(login)
                        val t = hof.clean(tg)
                        if (gh.isEmpty() && t.isEmpty() && name.isBlank()) {
                            Pm.toast("A name or a handle is needed")
                            return@PebblePrimaryButton
                        }
                        val arr = JSONArray()
                        links.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { l ->
                            val p = l.split("|", limit = 2).map { it.trim() }
                            val url = if (p.size == 2) p[1] else p[0]
                            val label = if (p.size == 2) p[0] else ""
                            if (url.isNotEmpty()) {
                                arr.put(
                                    JSONObject().put("label", label)
                                        .put("url", if (Regex("^[a-z]+://").containsMatchIn(url)) url else "https://$url"),
                                )
                            }
                        }
                        val m = JSONObject(old?.toString() ?: "{}")
                        m.put("login", gh)
                        m.put("telegram", t)
                        m.put("name", name.trim())
                        m.put("helped", helped.trim())
                        m.put("bio", bio.trim())
                        m.put("contact", contact.trim())
                        if (arr.length() > 0) m.put("links", arr) else m.remove("links")
                        if (old == null || hof.clean(old.optString("login")) != gh || hof.clean(old.optString("telegram")) != t) {
                            listOf("picLocal", "fetchedAt", "ghAvatar", "tgAvatar").forEach { m.remove(it) }
                        }
                        hof.upsert(old, m)
                        onClose()
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String, onValue: (String) -> Unit) {
    Text(
        label,
        style = PebbleType.label,
        color = pebble.muted,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
    PebbleSearchField(value = value, onValueChange = onValue, placeholder = label)
}

/** The admin login: the code name and the password, checked on the phone like the web UI did. */
@Composable
fun AdminLogin(hof: com.packageme.installer.ui.HallOfFame, onClose: () -> Unit) {
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }
    PebbleSheet(onDismiss = onClose, title = "Admin access", subtitle = "Only the owner can change the Hall of Fame") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Field("Code name", user) {
                user = it
                err = false
            }
            Field("Password", pass) {
                pass = it
                err = false
            }
            if (err) {
                Text("Wrong name or password", style = PebbleType.caption, color = pebble.danger, modifier = Modifier.padding(top = 8.dp))
            }
            Spacer(Modifier.height(14.dp))
            PebblePrimaryButton(
                text = "Sign in",
                onClick = {
                    if (hof.signIn(user, pass)) onClose() else err = true
                },
            )
        }
    }
}
