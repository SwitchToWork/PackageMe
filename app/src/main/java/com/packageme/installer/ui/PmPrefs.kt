package com.packageme.installer.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.packageme.installer.ui.theme.AppFont

/**
 * The app's own settings, held in one place.
 *
 * The web UI kept these in the WebView's localStorage; the native app keeps them
 * in SharedPreferences and mirrors them into Compose state so a change repaints
 * the whole tree at once. Engine-owned keys (the VirusTotal key, the ADB
 * credentials) stay where the engine already reads them.
 */
object PmPrefs {
    private const val FILE = "pm_ui"
    private lateinit var sp: SharedPreferences

    /** System, Light, Dark or Pitch black. */
    var theme by mutableStateOf("material")
        private set

    /** "#RRGGBB", or "" for Pebble's own sage. */
    var accent by mutableStateOf("")
        private set

    var font by mutableStateOf(AppFont.ONEGIT)
        private set

    var lang by mutableStateOf("auto")
        private set

    /** root, shizuku, adb or system — who installs the package. */
    var mode by mutableStateOf("auto")
        private set

    /** true when the engine may use the network (link installs, VirusTotal, the debloat list). */
    var netAllowed by mutableStateOf(true)
        private set

    /** The servers in the order the user put them in the panel. */
    var serverOrder by mutableStateOf(SyncServers.all.map { it.id })
        private set

    /** The server the sync uses right now. */
    var serverSelected by mutableStateOf(SyncServers.all.first().id)
        private set

    /** dialog | automatic | notification | silent — how an install is shown. */
    var installMode by mutableStateOf("dialog")
        private set

    /** Ask for the screen lock before installing. */
    var gate by mutableStateOf(false)
        private set

    /** Show the full path of the package being installed. */
    var showPath by mutableStateOf(false)
        private set

    var uninstallAsk by mutableStateOf(true)
        private set

    var uninstallKeep by mutableStateOf(false)
        private set

    /** Optional keys, kept on this device only. */
    var vtKey by mutableStateOf("")
        private set

    var updRepo by mutableStateOf("SwitchToWork/PackageMe")
        private set

    var updAuto by mutableStateOf(true)
        private set

    var updAutoDownload by mutableStateOf(false)
        private set

    /** Seconds after which the success notification clears; 0 = never. */
    var clearSec by mutableStateOf(0)
        private set

    /** Mark the installer module active by hand when detection cannot read it. */
    var modManual by mutableStateOf(false)
        private set

    /** The CorePatch / root-bypass hook settings, as JSON. */
    var hookCfg by mutableStateOf("{}")
        private set

    /** Profiles, as JSON. */
    var profilesJson by mutableStateOf("")
        private set

    var activeProfileId by mutableStateOf("default")
        private set

    /** The blacklist: packages and shared UIDs that are never installed. */
    var blacklistJson by mutableStateOf("{}")
        private set

    /** Show sheets as a floating card in the middle instead of a bottom panel. */
    var centreCard by mutableStateOf(false)
        private set

    /** Page slides and the loading shimmer. */
    var fancyMotion by mutableStateOf(true)
        private set

    /** Soft light around buttons and cards. */
    var glow by mutableStateOf(true)
        private set

    /** bloom | classic — the opening animation. */
    var splashAnim by mutableStateOf("bloom")
        private set

    var navGlow by mutableStateOf(false)
        private set

    /** Take the install sheet's colour from the app's icon. */
    var iconColor by mutableStateOf(true)
        private set

    fun init(context: Context) {
        sp = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        theme = sp.getString("theme", "material") ?: "material"
        accent = sp.getString("accent", "") ?: ""
        font = AppFont.fromStorage(sp.getString("font", AppFont.ONEGIT.storageId))
        lang = sp.getString("lang", "auto") ?: "auto"
        mode = sp.getString("mode", "auto") ?: "auto"
        netAllowed = sp.getBoolean("net", true)
        val saved = sp.getString("serverOrder", null)
        if (saved != null) {
            val ids = saved.split(",").filter { it.isNotEmpty() }
            val known = SyncServers.all.map { it.id }
            // keep the saved order, then any server the saved list did not know about
            serverOrder = ids.filter { it in known }.distinct() + known.filter { it !in ids }
        }
        serverSelected = sp.getString("serverSelected", SyncServers.all.first().id) ?: SyncServers.all.first().id
        installMode = sp.getString("installMode", "dialog") ?: "dialog"
        gate = sp.getBoolean("gate", false)
        showPath = sp.getBoolean("showPath", false)
        uninstallAsk = sp.getBoolean("uninstallAsk", true)
        uninstallKeep = sp.getBoolean("uninstallKeep", false)
        vtKey = sp.getString("vtKey", "") ?: ""
        updRepo = sp.getString("updRepo", "SwitchToWork/PackageMe") ?: "SwitchToWork/PackageMe"
        updAuto = sp.getBoolean("updAuto", true)
        updAutoDownload = sp.getBoolean("updAutoDownload", false)
        clearSec = sp.getInt("clearSec", 0)
        modManual = sp.getBoolean("modManual", false)
        hookCfg = sp.getString("hookCfg", "{}") ?: "{}"
        profilesJson = sp.getString("profiles", "") ?: ""
        activeProfileId = sp.getString("activeProfile", "default") ?: "default"
        blacklistJson = sp.getString("blacklist", "{}") ?: "{}"
        centreCard = sp.getBoolean("centreCard", false)
        fancyMotion = sp.getBoolean("fancyMotion", true)
        glow = sp.getBoolean("glow", true)
        splashAnim = sp.getString("splashAnim", "bloom") ?: "bloom"
        navGlow = sp.getBoolean("navGlow", false)
        iconColor = sp.getBoolean("iconColor", true)
    }

    fun updateGlow(v: Boolean) {
        glow = v
        sp.edit().putBoolean("glow", v).apply()
    }

    fun updateSplashAnim(v: String) {
        splashAnim = v
        sp.edit().putString("splashAnim", v).apply()
    }

    fun updateNavGlow(v: Boolean) {
        navGlow = v
        sp.edit().putBoolean("navGlow", v).apply()
    }

    fun updateIconColor(v: Boolean) {
        iconColor = v
        sp.edit().putBoolean("iconColor", v).apply()
    }

    fun updateCentreCard(v: Boolean) {
        centreCard = v
        sp.edit().putBoolean("centreCard", v).apply()
    }

    fun updateFancyMotion(v: Boolean) {
        fancyMotion = v
        sp.edit().putBoolean("fancyMotion", v).apply()
    }

    fun updateInstallMode(v: String) {
        installMode = v
        sp.edit().putString("installMode", v).apply()
    }

    fun updateGate(v: Boolean) {
        gate = v
        sp.edit().putBoolean("gate", v).apply()
    }

    fun updateShowPath(v: Boolean) {
        showPath = v
        sp.edit().putBoolean("showPath", v).apply()
    }

    fun updateUninstallAsk(v: Boolean) {
        uninstallAsk = v
        sp.edit().putBoolean("uninstallAsk", v).apply()
    }

    fun updateUninstallKeep(v: Boolean) {
        uninstallKeep = v
        sp.edit().putBoolean("uninstallKeep", v).apply()
    }

    fun updateVtKey(v: String) {
        vtKey = v
        sp.edit().putString("vtKey", v).apply()
        // the engine reads the same key from its own file
        sp.edit().putString("packageme_vtKey", v).apply()
    }

    fun updateUpdRepo(v: String) {
        updRepo = v
        sp.edit().putString("updRepo", v).apply()
    }

    fun updateUpdAuto(v: Boolean) {
        updAuto = v
        sp.edit().putBoolean("updAuto", v).apply()
    }

    fun updateUpdAutoDownload(v: Boolean) {
        updAutoDownload = v
        sp.edit().putBoolean("updAutoDownload", v).apply()
    }

    fun updateClearSec(v: Int) {
        clearSec = v
        sp.edit().putInt("clearSec", v).apply()
    }

    fun updateModManual(v: Boolean) {
        modManual = v
        sp.edit().putBoolean("modManual", v).apply()
    }

    fun updateHookCfg(v: String) {
        hookCfg = v
        sp.edit().putString("hookCfg", v).apply()
    }

    fun updateProfiles(v: String) {
        profilesJson = v
        sp.edit().putString("profiles", v).apply()
    }

    fun updateActiveProfile(v: String) {
        activeProfileId = v
        sp.edit().putString("activeProfile", v).apply()
    }

    fun updateBlacklist(v: String) {
        blacklistJson = v
        sp.edit().putString("blacklist", v).apply()
    }

    fun selectServer(id: String) {
        serverSelected = id
        sp.edit().putString("serverSelected", id).apply()
    }

    /** Moves a server one place left (delta -1) or right (delta +1) in the panel. */
    fun moveServer(id: String, delta: Int) {
        val list = serverOrder.toMutableList()
        val i = list.indexOf(id)
        val j = i + delta
        if (i < 0 || j < 0 || j >= list.size) return
        val t = list[i]
        list[i] = list[j]
        list[j] = t
        serverOrder = list
        sp.edit().putString("serverOrder", list.joinToString(",")).apply()
    }

    fun resetServerOrder() {
        serverOrder = SyncServers.all.map { it.id }
        sp.edit().remove("serverOrder").apply()
    }

    fun updateTheme(v: String) {
        theme = v
        sp.edit().putString("theme", v).apply()
    }

    fun updateAccent(v: String) {
        accent = v
        sp.edit().putString("accent", v).apply()
    }

    fun updateFont(v: AppFont) {
        font = v
        sp.edit().putString("font", v.storageId).apply()
    }

    fun updateLang(v: String) {
        lang = v
        sp.edit().putString("lang", v).apply()
        Strings.apply(v)
    }

    fun updateMode(v: String) {
        mode = v
        sp.edit().putString("mode", v).apply()
    }

    fun updateNetAllowed(v: Boolean) {
        netAllowed = v
        sp.edit().putBoolean("net", v).apply()
    }

    /** True when the device is in night mode — used for the "system" theme. */
    fun isNight(context: Context): Boolean {
        val night = context.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK
        return night == android.content.res.Configuration.UI_MODE_NIGHT_YES
    }
}
