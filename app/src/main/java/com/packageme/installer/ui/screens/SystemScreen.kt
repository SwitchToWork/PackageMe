package com.packageme.installer.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.packageme.installer.Extras
import com.packageme.installer.MainActivity
import com.packageme.installer.Preferred
import com.packageme.installer.Shell
import com.packageme.installer.ui.Pm
import com.packageme.installer.ui.pebble.PebbleBadge
import com.packageme.installer.ui.pebble.PebbleCard
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.pebble.PebbleGroup
import com.packageme.installer.ui.pebble.PebbleNavRow
import com.packageme.installer.ui.pebble.PebblePage
import com.packageme.installer.ui.pebble.PebbleToggleRow
import com.packageme.installer.ui.pebble.PebbleTopBar
import com.packageme.installer.ui.pebble.PebbleTone
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble
import org.json.JSONObject

/** System integration: the installer module, the default-handler switch and the root bypasses. */
@Composable
fun SystemScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var state by remember { mutableStateOf<JSONObject?>(null) }
    var verifier by remember { mutableStateOf(false) }
    var hiddenApi by remember { mutableStateOf(false) }
    var blocklist by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        state =
            try {
                JSONObject(Extras.moduleState(context))
            } catch (t: Throwable) {
                null
            }
    }

    fun bypass(what: String, on: Boolean) {
        Thread {
            try {
                val l = if (Shell.rootAvailable(true)) Shell.root() else null
                if (l == null) {
                    Pm.toast("This needs root")
                    return@Thread
                }
                val v = if (on) "0" else "1"
                val cmd =
                    when (what) {
                        "verifier" -> "settings put global package_verifier_enable $v ; settings put global verifier_verify_adb_installs $v ; settings put global verifier_timeout 0"
                        "hiddenapi" -> "settings put global hidden_api_policy ${if (on) "1" else "0"} ; settings put global hidden_api_policy_pre_p_apps ${if (on) "1" else "0"} ; settings put global hidden_api_policy_p_apps ${if (on) "1" else "0"}"
                        else -> "settings put global block_untrusted_touches $v ; settings delete global nt_install_blocklist 2>/dev/null"
                    }
                val r = Shell.run(l, cmd, null, null)
                Pm.toast(if (r.ok()) "Applied — no reboot needed" else "Failed: ${r.out}")
            } catch (t: Throwable) {
                Pm.toast("Failed: ${t.message}")
            }
        }.start()
    }

    PebblePage {
        Column(Modifier.fillMaxSize()) {
            PebbleTopBar(title = "System integration", eyebrow = "Silent installs as a system app", onBack = onBack)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = PebbleDim.gutter)
                    .padding(bottom = 40.dp),
            ) {
                PebbleGroup(header = "Installer module") {
                    PebbleNavRow(
                        title = "Module status",
                        subtitle = when {
                            state == null -> "Checking…"
                            state!!.optBoolean("magisk") -> "Magisk / KernelSU detected"
                            else -> "No module manager found"
                        },
                        icon = Icons.Rounded.Extension,
                        trailing = {
                            PebbleBadge(
                                text = if (state?.optBoolean("magisk") == true) "Active" else "Off",
                                tone = if (state?.optBoolean("magisk") == true) PebbleTone.Ok else PebbleTone.Quiet,
                            )
                        },
                    )
                    PebbleNavRow(
                        title = "Open module manager",
                        subtitle = "Magisk, KernelSU or APatch",
                        icon = Icons.Rounded.Extension,
                        onClick = { Extras.openModuleManager(context) },
                    )
                    PebbleNavRow(
                        title = "Open LSPosed",
                        subtitle = "The module’s own manager",
                        icon = Icons.Rounded.Extension,
                        onClick = { Extras.openLsposed(context) },
                    )
                }

                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleGroup(header = "Default installer") {
                    PebbleNavRow(
                        title = "Make PackageMe the default",
                        subtitle = "So package files open here instead of the Android dialog",
                        icon = Icons.Rounded.InstallMobile,
                        onClick = {
                            Thread {
                                val res = Preferred.setDefault(context, android.content.ComponentName(context, MainActivity::class.java))
                                Pm.toast(if (res.isEmpty()) "PackageMe is now the default" else "Could not set: $res")
                            }.start()
                        },
                    )
                }

                Spacer(Modifier.height(PebbleDim.groupGap))

                PebbleGroup(header = "Root bypasses", footer = "These write Android settings through root. They take effect immediately.") {
                    PebbleToggleRow(
                        icon = Icons.Rounded.Bolt,
                        title = "Disable the package verifier",
                        subtitle = "Skips the install-time verification check",
                        checked = verifier,
                        onCheckedChange = {
                            verifier = it
                            bypass("verifier", it)
                        },
                    )
                    PebbleToggleRow(
                        icon = Icons.Rounded.Bolt,
                        title = "Allow the hidden API",
                        subtitle = "Lifts the hidden-API restriction",
                        checked = hiddenApi,
                        onCheckedChange = {
                            hiddenApi = it
                            bypass("hiddenapi", it)
                        },
                    )
                    PebbleToggleRow(
                        icon = Icons.Rounded.Bolt,
                        title = "Clear the install blocklist",
                        subtitle = "Removes Android’s untrusted-install blocklist",
                        checked = blocklist,
                        onCheckedChange = {
                            blocklist = it
                            bypass("blocklist", it)
                        },
                    )
                }

                Spacer(Modifier.height(PebbleDim.groupGap))
                Text(
                    "Root, Shizuku and Wireless debugging install silently, replace system apps, set the install source, allow downgrades and copy OBB data.",
                    style = PebbleType.caption,
                    color = pebble.muted,
                )
            }
        }
    }
}
