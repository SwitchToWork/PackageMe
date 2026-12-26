package com.packageme.installer.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.packageme.installer.InstallService
import com.packageme.installer.Installer
import com.packageme.installer.Journal
import com.packageme.installer.Pkg
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * The install flow: pick files → analyse → the install sheet → a job.
 *
 * This is what the web UI drove through the bridge: the picker hands over URIs,
 * each one is copied into the package's own slot, [Pkg.analyze] reads them, and
 * the analysed group becomes the sheet. The job is then the same JSON the web
 * UI sent to `PackageMe.install`.
 */
object InstallerFlow {
    /** The groups the last analysis produced, as the same JSON `Pkg.toJson` gives the web UI. */
    var groups by mutableStateOf<List<JSONObject>>(emptyList())
        private set

    var analyzing by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    var sheetOpen by mutableStateOf(false)

    /** The id of the install in flight, and where it is. */
    var activeId by mutableStateOf<String?>(null)
        private set

    var stage by mutableStateOf("")
        private set

    var pct by mutableStateOf(0)
        private set

    var progressMsg by mutableStateOf("")
        private set

    var result by mutableStateOf<JSONObject?>(null)

    /** The group being installed, so the progress and result panels can show its icon and name. */
    var currentGroup by mutableStateOf<JSONObject?>(null)

    // The old "Downloading…" sheet: a bar, done / total, and a Cancel.
    var dlActive by mutableStateOf(false)
    var dlPct by mutableStateOf(0)
    var dlDone by mutableStateOf(0L)
    var dlTotal by mutableStateOf(0L)
    private var dlCancel: com.packageme.installer.Net.Cancel? = null

    fun beginDownload(cancel: com.packageme.installer.Net.Cancel) {
        dlCancel = cancel
        dlActive = true
        dlPct = 0
        dlDone = 0
        dlTotal = 0
    }

    fun downloadProgress(pct: Int, done: Long, total: Long) {
        dlPct = pct.coerceIn(0, 100)
        dlDone = done
        dlTotal = total
    }

    fun endDownload() {
        dlActive = false
        dlCancel = null
    }

    fun cancelDownload() {
        dlCancel?.on = true
        dlCancel = null
        dlActive = false
    }

    fun dismissSheet() {
        sheetOpen = false
        groups = emptyList()
        error = null
    }

    fun analyze(context: Context, uris: List<Uri>, module: Boolean = false) {
        if (uris.isEmpty()) return
        analyzing = true
        error = null
        groups = emptyList()
        Thread {
            try {
                val slot = Pkg.newSlot(context)
                val files = ArrayList<File>()
                for (u in uris) {
                    val f = copyUri(context, u, slot)
                    if (f != null) files.add(f)
                }
                if (files.isEmpty()) {
                    error = "That file could not be read. Try sharing it instead."
                    analyzing = false
                    sheetOpen = true
                    return@Thread
                }
                val gs = Pkg.analyze(context, files, slot)
                val arr = ArrayList<JSONObject>()
                for (g in gs) arr.add(Pkg.toJson(context, g))
                groups = arr
                if (gs.isEmpty()) error = "No installable package was found in that file."
                Journal.add("analyzed ${uris.size} file(s): ${gs.size} package(s)")
                if (module && gs.isNotEmpty()) {
                    val paths = arr.flatMap { g ->
                        val apks = g.optJSONArray("apks") ?: JSONArray()
                        (0 until apks.length()).map { apks.getJSONObject(it).optString("path") }
                    }
                    installModule(context, paths)
                    return@Thread
                }
            } catch (t: Throwable) {
                error = "Could not read the file: ${t.message}"
                Journal.add("analysis failed: ${t.message}")
            }
            analyzing = false
            sheetOpen = true
        }.start()
    }

    /** Publishes an already-analysed list of groups to the install sheet. */
    fun publish(context: Context, gs: List<Pkg.Group>) {
        groups = gs.map { Pkg.toJson(context, it) }
        error = if (gs.isEmpty()) "No installable package was found in that file." else null
        sheetOpen = true
    }

    /** Starts the install of one analysed group with the paths the user kept ticked. */
    fun install(context: Context, group: JSONObject, selectedPaths: List<String>, clone: Boolean = false, over: JSONObject? = null) {
        try {
            val id = "j" + System.currentTimeMillis().toString(36)
            val obbs = JSONArray()
            val gObbs = group.optJSONArray("obbs") ?: JSONArray()
            for (i in 0 until gObbs.length()) obbs.put(gObbs.getJSONObject(i))

            val files = JSONArray()
            selectedPaths.forEach { files.put(it) }

            val prof = Profiles.active()
            fun flag(key: String, dflt: Boolean): Boolean = over?.optBoolean(key, dflt) ?: dflt
            val opts =
                JSONObject()
                    .put("mode", if (prof.mode != "inherit") prof.mode else PmPrefs.mode)
                    .put("replace", flag("replace", prof.replace))
                    .put("downgrade", flag("downgrade", prof.downgrade))
                    .put("testOnly", flag("testOnly", prof.testOnly))
                    .put("grantAll", flag("grantAll", prof.grantAll))
                    .put("allUsers", prof.allUsers)
                    .put("userId", prof.userId)
                    .put("bypassTarget", flag("bypassTarget", prof.bypassTarget))
                    .put("installer", prof.installer)
                    .put("dexopt", prof.dexopt)
                    .put("deleteSource", prof.deleteSource)
                    .put("sigCheck", prof.sigCheck)
                    .put("deleteOriginal", prof.deleteOriginal)
                    .put("clearSec", PmPrefs.clearSec)

            val mode = if (prof.installMode != "inherit") prof.installMode else PmPrefs.installMode
            val background = mode == "notification" || mode == "silent"

            val job =
                JSONObject()
                    .put("id", id)
                    .put("pkg", group.optString("pkg"))
                    .put("label", group.optString("label"))
                    .put("background", background)
                    .put("quietProgress", mode == "silent")
                    .put("clone", clone)
                    .put("files", files)
                    .put("obbs", obbs)
                    .put("opts", opts)

            val parsed = Installer.parse(context, job)
            currentGroup = group
            activeId = id
            stage = ""
            pct = 0
            progressMsg = "Queued"
            result = null
            InstallService.enqueue(context, parsed)
            sheetOpen = false
        } catch (t: Throwable) {
            Pm.toast("Could not start the install: ${t.message}")
        }
    }

    /** Installs a cloned copy (a dual app) that the Cloner already produced. */
    fun installClone(context: Context, pkg: String, label: String, paths: List<String>) {
        try {
            val id = "j" + System.currentTimeMillis().toString(36)
            val files = JSONArray()
            paths.forEach { files.put(it) }
            val job =
                JSONObject()
                    .put("id", id).put("pkg", pkg).put("label", label)
                    .put("background", false).put("quietProgress", false)
                    .put("clone", true)
                    .put("files", files).put("obbs", JSONArray())
                    .put("opts", JSONObject().put("mode", PmPrefs.mode))
            val parsed = Installer.parse(context, job)
            activeId = id
            stage = ""
            pct = 0
            progressMsg = "Queued"
            result = null
            InstallService.enqueue(context, parsed)
        } catch (t: Throwable) {
            Pm.toast("Could not start the clone install: ${t.message}")
        }
    }

    /** Flashes one or more installer-module zips through the authorizer. */
    fun installModule(context: Context, paths: List<String>) {
        try {
            val id = "j" + System.currentTimeMillis().toString(36)
            val files = JSONArray()
            paths.forEach { files.put(it) }
            val job =
                JSONObject()
                    .put("id", id).put("pkg", "module").put("label", "Module")
                    .put("module", true).put("background", false)
                    .put("files", files).put("obbs", JSONArray())
                    .put("opts", JSONObject().put("mode", "root"))
            val parsed = Installer.parse(context, job)
            activeId = id
            stage = ""
            pct = 0
            progressMsg = "Queued"
            result = null
            InstallService.enqueue(context, parsed)
        } catch (t: Throwable) {
            Pm.toast("Could not flash the module: ${t.message}")
        }
    }

    /** Called from the bus sink for every event the engine emits. */
    fun onEvent(e: JSONObject) {
        when (e.optString("t")) {
            "progress" -> {
                if (e.optString("id") == activeId) {
                    stage = e.optString("stage")
                    pct = e.optInt("pct")
                    progressMsg = e.optString("msg")
                }
            }
            "result" -> {
                if (e.optString("id") == activeId) {
                    result = e
                    activeId = null
                }
                Pm.recordHistory(
                    HistRow(
                        pkg = e.optString("pkg"),
                        label = e.optString("label"),
                        version = e.optString("versionName"),
                        ok = e.optBoolean("ok"),
                        code = e.optString("code"),
                        message = e.optString("msg"),
                        method = e.optString("method"),
                        ts = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    /** Copies a picked URI into the slot directory, the same way the activity used to. */
    private fun copyUri(context: Context, u: Uri, dir: File): File? {
        var name: String? = null
        if ("file" == u.scheme) {
            name = File(u.path ?: return null).name
        } else {
            try {
                context.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) name = c.getString(0)
                }
            } catch (t: Throwable) {
            }
        }
        if (name.isNullOrEmpty()) name = "package_${System.currentTimeMillis()}.apk"
        name = name!!.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
        name = name.replace(Regex("[._]+$"), "")
        if (name.isEmpty()) name = "package_${System.currentTimeMillis()}"
        val lower = name.lowercase()
        if (!(lower.endsWith(".apk") || lower.endsWith(".apks") || lower.endsWith(".xapk") || lower.endsWith(".apkm") || lower.endsWith(".zip") || lower.endsWith(".apk.gz"))) {
            name = "$name.apk"
        }
        var out = File(dir, name)
        var n = 1
        while (out.exists()) out = File(dir, "${n++}_$name")
        val input = context.contentResolver.openInputStream(u) ?: return null
        input.use { ins ->
            FileOutputStream(out).use { os -> ins.copyTo(os) }
        }
        return if (out.length() == 0L) {
            out.delete()
            null
        } else {
            out
        }
    }
}
