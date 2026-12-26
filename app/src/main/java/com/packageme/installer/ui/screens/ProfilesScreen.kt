package com.packageme.installer.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.packageme.installer.ui.PmPrefs
import com.packageme.installer.ui.Profile
import com.packageme.installer.ui.Profiles
import com.packageme.installer.ui.pebble.PebbleBadge
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleDivider
import com.packageme.installer.ui.pebble.PebbleGroup
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebblePill
import com.packageme.installer.ui.pebble.PebblePrimaryButton
import com.packageme.installer.ui.pebble.PebbleSearchField
import com.packageme.installer.ui.pebble.PebbleSegmented
import com.packageme.installer.ui.pebble.PebbleToggleRow
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.pebble.PebbleTone
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble

private val AUTHORIZERS = listOf("inherit" to "Global", "auto" to "Automatic", "root" to "Root", "shizuku" to "Shizuku", "adb" to "Wireless", "system" to "System")
private val INSTALL_MODES = listOf("inherit" to "Global", "dialog" to "Dialog", "automatic" to "Automatic", "notification" to "Notification", "silent" to "Silent")
private val INSTALLERS = listOf("" to "None", "@initiator" to "Initiating app", "@self" to "PackageMe", "com.android.vending" to "Play Store", "com.android.shell" to "Shell")
private val DEXOPTS = listOf("" to "Off", "speed-profile" to "Speed profile", "speed" to "Speed", "everything" to "Everything")

@Composable
fun ProfilesScreen(onBack: () -> Unit, onEdit: (String) -> Unit) {
    val list = Profiles.all()
    val active = PmPrefs.activeProfileId

    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "Profiles", eyebrow = "How packages are installed", onBack = onBack)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = PebbleDim.gutter)
                    .padding(bottom = 40.dp),
            ) {
                PebbleCard {
                    list.forEachIndexed { i, p ->
                        PebbleNavRow(
                            title = p.name,
                            subtitle = "${label(AUTHORIZERS, p.mode)} · ${label(INSTALL_MODES, p.installMode)}" +
                                if (p.installer.isNotEmpty()) " · as ${p.installer}" else "",
                            trailing = if (p.id == active) ({ PebbleBadge("Active", tone = PebbleTone.Ok) }) else null,
                            onClick = { onEdit(p.id) },
                        )
                        if (i < list.lastIndex) PebbleDivider(startInset = PebbleDim.cardPad)
                    }
                }
                Spacer(Modifier.height(PebbleDim.groupGap))
                PebblePrimaryButton(
                    text = "New profile",
                    icon = Icons.Rounded.Add,
                    onClick = {
                        val p = Profile(id = Profiles.newId(), name = "Profile ${list.size + 1}")
                        Profiles.upsert(p)
                        onEdit(p.id)
                    },
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "A profile decides how a package is installed: which authorizer, which flags, what install source to declare. The one marked Active is used for every install.",
                    style = PebbleType.caption,
                    color = pebble.muted,
                )
            }
        }
    }
}

private fun label(opts: List<Pair<String, String>>, v: String): String = opts.firstOrNull { it.first == v }?.second ?: v

@Composable
fun ProfileEditScreen(id: String, onBack: () -> Unit) {
    var profile by remember(id) { mutableStateOf(Profiles.all().firstOrNull { it.id == id } ?: Profile()) }
    fun put(p: Profile) {
        profile = p
        Profiles.upsert(p)
    }

    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = profile.name, eyebrow = "Profile", onBack = onBack)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = PebbleDim.gutter)
                    .padding(bottom = 40.dp),
            ) {
                PebbleSearchField(
                    value = profile.name,
                    onValueChange = { put(profile.copy(name = it.ifEmpty { "Profile" })) },
                    placeholder = "Profile name",
                )
                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleGroup(header = "Authorizer") {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        PebbleSegmented(
                            options = AUTHORIZERS.map { it.second },
                            selected = AUTHORIZERS.indexOfFirst { it.first == profile.mode }.coerceAtLeast(0),
                            onSelect = { put(profile.copy(mode = AUTHORIZERS[it].first)) },
                        )
                    }
                }
                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleGroup(header = "Install mode") {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        PebbleSegmented(
                            options = INSTALL_MODES.map { it.second },
                            selected = INSTALL_MODES.indexOfFirst { it.first == profile.installMode }.coerceAtLeast(0),
                            onSelect = { put(profile.copy(installMode = INSTALL_MODES[it].first)) },
                        )
                    }
                }
                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleGroup(header = "Installer (who Android says is installing)") {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        PebbleSegmented(
                            options = INSTALLERS.map { it.second },
                            selected = INSTALLERS.indexOfFirst { it.first == profile.installer }.coerceAtLeast(0),
                            onSelect = { put(profile.copy(installer = INSTALLERS[it].first)) },
                        )
                    }
                }
                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleGroup(header = "Options") {
                    PebbleToggleRow(
                        icon = Icons.Rounded.Add,
                        title = "Replace the existing app",
                        subtitle = "Install over the version already there",
                        checked = profile.replace,
                        onCheckedChange = { put(profile.copy(replace = it)) },
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleToggleRow(
                        icon = Icons.Rounded.Add,
                        title = "Allow downgrade",
                        subtitle = "Install an older version over a newer one",
                        checked = profile.downgrade,
                        onCheckedChange = { put(profile.copy(downgrade = it)) },
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleToggleRow(
                        icon = Icons.Rounded.Add,
                        title = "Test-only install",
                        subtitle = "Install as a test package",
                        checked = profile.testOnly,
                        onCheckedChange = { put(profile.copy(testOnly = it)) },
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleToggleRow(
                        icon = Icons.Rounded.Add,
                        title = "Grant all runtime permissions",
                        subtitle = "Root or Shizuku only",
                        checked = profile.grantAll,
                        onCheckedChange = { put(profile.copy(grantAll = it)) },
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleToggleRow(
                        icon = Icons.Rounded.Add,
                        title = "Install for all users",
                        subtitle = "All users on the device",
                        checked = profile.allUsers,
                        onCheckedChange = { put(profile.copy(allUsers = it)) },
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleToggleRow(
                        icon = Icons.Rounded.Add,
                        title = "Bypass target SDK check",
                        subtitle = "Install packages targeting an older SDK",
                        checked = profile.bypassTarget,
                        onCheckedChange = { put(profile.copy(bypassTarget = it)) },
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleToggleRow(
                        icon = Icons.Rounded.Add,
                        title = "Signature check",
                        subtitle = "Warn when the signature does not match the installed app",
                        checked = profile.sigCheck,
                        onCheckedChange = { put(profile.copy(sigCheck = it)) },
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleToggleRow(
                        icon = Icons.Rounded.Add,
                        title = "Delete the source after installing",
                        subtitle = "Remove the copied package when the install ends",
                        checked = profile.deleteSource,
                        onCheckedChange = { put(profile.copy(deleteSource = it)) },
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleToggleRow(
                        icon = Icons.Rounded.Add,
                        title = "Delete the original after installing",
                        subtitle = "Remove the file that was opened",
                        checked = profile.deleteOriginal,
                        onCheckedChange = { put(profile.copy(deleteOriginal = it)) },
                    )
                    PebbleDivider(startInset = PebbleDim.cardPad)
                    PebbleToggleRow(
                        icon = Icons.Rounded.Add,
                        title = "Ask before downgrading",
                        subtitle = "Open the panel for approval instead of installing silently",
                        checked = profile.confirmDowngrade,
                        onCheckedChange = { put(profile.copy(confirmDowngrade = it)) },
                    )
                }
                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleGroup(header = "Dexopt after installing") {
                    Column(Modifier.padding(PebbleDim.cardPad)) {
                        PebbleSegmented(
                            options = DEXOPTS.map { it.second },
                            selected = DEXOPTS.indexOfFirst { it.first == profile.dexopt }.coerceAtLeast(0),
                            onSelect = { put(profile.copy(dexopt = DEXOPTS[it].first)) },
                        )
                    }
                }
                Spacer(Modifier.height(PebbleDim.groupGap))

                Row {
                    PebblePill(
                        text = if (PmPrefs.activeProfileId == profile.id) "Active profile" else "Use this profile",
                        selected = PmPrefs.activeProfileId == profile.id,
                        onClick = { PmPrefs.updateActiveProfile(profile.id) },
                    )
                    Spacer(Modifier.padding(horizontal = 5.dp))
                    if (profile.id != "default") {
                        PebblePill(
                            text = "Delete",
                            icon = Icons.Rounded.DeleteOutline,
                            onClick = {
                                Profiles.remove(profile.id)
                                onBack()
                            },
                        )
                    }
                }
            }
        }
    }
}
