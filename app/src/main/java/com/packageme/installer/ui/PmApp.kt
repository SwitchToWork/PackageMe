package com.packageme.installer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.packageme.installer.ui.pebble.PebbleDim
import com.packageme.installer.ui.screens.AboutScreen
import com.packageme.installer.ui.screens.AppsScreen
import com.packageme.installer.ui.screens.AuthorizerScreen
import com.packageme.installer.ui.screens.DebloatScreen
import com.packageme.installer.ui.screens.FameScreen
import com.packageme.installer.ui.screens.HistoryScreen
import com.packageme.installer.ui.screens.HomeScreen
import com.packageme.installer.ui.screens.LogsScreen
import com.packageme.installer.ui.screens.NewsScreen
import com.packageme.installer.ui.screens.ScanScreen
import com.packageme.installer.ui.screens.BlacklistScreen
import com.packageme.installer.ui.screens.ProfileEditScreen
import com.packageme.installer.ui.screens.ProfilesScreen
import com.packageme.installer.ui.screens.SettingsScreen
import com.packageme.installer.ui.screens.AdbScreen
import com.packageme.installer.ui.screens.SystemScreen
import com.packageme.installer.ui.screens.UninstallScreen
import com.packageme.installer.ui.screens.UpdatesScreen
import com.packageme.installer.ui.theme.PackageMeTheme
import com.packageme.installer.ui.theme.PebblePalette
import com.packageme.installer.ui.theme.PebbleType
import com.packageme.installer.ui.theme.pebble

/** Every page the app can show. */
sealed interface PmScreen {
    data object Install : PmScreen

    data object Apps : PmScreen

    data object History : PmScreen

    data object Scan : PmScreen

    data object News : PmScreen

    data object Settings : PmScreen

    data object About : PmScreen

    data object Debloat : PmScreen

    data object Fame : PmScreen

    data object Authorizer : PmScreen

    data object Logs : PmScreen

    data object Profiles : PmScreen

    data class ProfileEdit(val id: String) : PmScreen

    data object Uninstall : PmScreen

    data object Updates : PmScreen

    data object Blacklist : PmScreen

    data object System : PmScreen

    data object Adb : PmScreen
}

private data class Tab(val screen: PmScreen, val label: String, val icon: ImageVector)

private val TABS =
    listOf(
        Tab(PmScreen.Install, "Install", Icons.Rounded.InstallMobile),
        Tab(PmScreen.Apps, "Apps", Icons.Rounded.Apps),
        Tab(PmScreen.History, "History", Icons.Rounded.History),
        Tab(PmScreen.Scan, "Scan", Icons.Rounded.Shield),
        Tab(PmScreen.News, "News", Icons.Rounded.Campaign),
    )

/**
 * The whole app.
 *
 * Pebble's shape: the page is a tinted wash, the content sits on cards, and the
 * bottom bar is a floating card of its own with one accent pill that travels to
 * the tab in force. Everything else is a page pushed on top of the current tab.
 */
@Composable
fun PmApp() {
    val context = LocalContext.current
    val dark =
        when (PmPrefs.theme) {
            "light" -> false
            "dark" -> true
            "pitch" -> true
            else -> PmPrefs.isNight(context)
        }
    val pitch = PmPrefs.theme == "pitch"
    val accent = PebblePalette.hex(PmPrefs.accent)

    PackageMeTheme(dark = dark, pitchBlack = pitch, accent = accent, font = PmPrefs.font) {
        // Edge-to-edge: the page's wash runs behind the status bar, the content starts under it,
        // and the status-bar icons flip to whichever reads on the palette in force.
        val view = LocalView.current
        LaunchedEffect(dark) {
            val window = (view.context as? android.app.Activity)?.window ?: return@LaunchedEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }

        val stack = remember { mutableStateListOf<PmScreen>(PmScreen.Install) }
        val current = stack.last()
        val topLevel = TABS.any { it.screen == current }

        fun go(s: PmScreen) {
            stack.add(s)
        }

        fun back() {
            if (stack.size > 1) stack.removeAt(stack.lastIndex)
        }

        BackHandler(enabled = stack.size > 1) { back() }

        Box(Modifier.fillMaxSize().background(pebble.bg)) {
            AnimatedContent(
                targetState = current,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "page",
                modifier = Modifier.fillMaxSize().statusBarsPadding(),
            ) { screen ->
                when (screen) {
                    PmScreen.Install -> HomeScreen(
                        onApps = { stack.clear(); stack.add(PmScreen.Apps) },
                        onAuthorizer = { go(PmScreen.Authorizer) },
                        onDebloat = { go(PmScreen.Debloat) },
                        onSettings = { go(PmScreen.Settings) },
                        onUpdates = { go(PmScreen.Updates) },
                    )
                    PmScreen.Apps -> AppsScreen(onDebloat = { go(PmScreen.Debloat) })
                    PmScreen.History -> HistoryScreen()
                    PmScreen.Scan -> ScanScreen()
                    PmScreen.News -> NewsScreen(onFame = { go(PmScreen.Fame) })
                    PmScreen.Settings -> SettingsScreen(
                        onAuthorizer = { go(PmScreen.Authorizer) },
                        onDebloat = { go(PmScreen.Debloat) },
                        onAbout = { go(PmScreen.About) },
                        onLogs = { go(PmScreen.Logs) },
                        onProfiles = { go(PmScreen.Profiles) },
                        onUninstall = { go(PmScreen.Uninstall) },
                        onUpdates = { go(PmScreen.Updates) },
                        onBlacklist = { go(PmScreen.Blacklist) },
                        onSystem = { go(PmScreen.System) },
                    )
                    PmScreen.About -> AboutScreen(onBack = { back() })
                    PmScreen.Debloat -> DebloatScreen(onBack = { back() })
                    PmScreen.Fame -> FameScreen(onBack = { back() })
                    PmScreen.Authorizer -> AuthorizerScreen(onBack = { back() }, onAdb = { go(PmScreen.Adb) })
                    PmScreen.Logs -> LogsScreen(onBack = { back() })
                    PmScreen.Profiles -> ProfilesScreen(onBack = { back() }, onEdit = { go(PmScreen.ProfileEdit(it)) })
                    is PmScreen.ProfileEdit -> ProfileEditScreen(id = screen.id, onBack = { back() })
                    PmScreen.Uninstall -> UninstallScreen(onBack = { back() })
                    PmScreen.Updates -> UpdatesScreen(onBack = { back() })
                    PmScreen.Blacklist -> BlacklistScreen(onBack = { back() })
                    PmScreen.System -> SystemScreen(onBack = { back() })
                    PmScreen.Adb -> AdbScreen(onBack = { back() })
                }
            }

            if (topLevel) {
                PebbleBottomBar(
                    current = current,
                    onSelect = { stack.clear(); stack.add(it) },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            Toasts(modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 110.dp))
        }
    }
}

/** The floating bottom bar: a card of five tabs with one accent pill for the tab in force. */
@Composable
private fun PebbleBottomBar(
    current: PmScreen,
    onSelect: (PmScreen) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = pebble
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Row(
        modifier
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(PebbleDim.card))
            .background(pal.card)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TABS.forEach { tab ->
            val on = tab.screen == current
            val bg by androidx.compose.animation.animateColorAsState(
                if (on) pal.soft else Color.Transparent,
                androidx.compose.animation.core.tween(220),
                label = "tabBg",
            )
            val tint by androidx.compose.animation.animateColorAsState(
                if (on) pal.accentDeep else pal.muted,
                androidx.compose.animation.core.tween(220),
                label = "tabTint",
            )
            val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(PebbleDim.pill))
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                    ) {
                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        onSelect(tab.screen)
                    }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(PebbleDim.pill))
                        .background(bg)
                        .padding(horizontal = 16.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        tab.icon,
                        contentDescription = tab.label,
                        tint = tint,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    Strings.t(tab.label),
                    style = PebbleType.tab,
                    color = tint,
                )
            }
        }
    }
}

/** Pebble toasts: a dark pill that appears for a moment. */
@Composable
private fun Toasts(modifier: Modifier = Modifier) {
    val pal = pebble
    val messages = Pm.messages
    var shown by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            shown = messages.last()
            messages.clear()
        }
    }
    LaunchedEffect(shown) {
        if (shown != null) {
            kotlinx.coroutines.delay(2400)
            shown = null
        }
    }
    shown?.let { msg ->
        Box(
            modifier
                .clip(RoundedCornerShape(PebbleDim.pill))
                .background(pal.ink)
                .padding(horizontal = 18.dp, vertical = 11.dp),
        ) {
            Text(msg, style = PebbleType.body, color = pal.bg)
        }
    }
}
