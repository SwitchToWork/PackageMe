package com.packageme.installer.ui

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import org.json.JSONArray
import org.json.JSONObject

/** One installed package, as the Apps screen shows it. */
data class AppRow(
    val pkg: String,
    val label: String,
    val version: String,
    val system: Boolean,
    val enabled: Boolean,
)

/** One line of the install history. */
data class HistRow(
    val pkg: String,
    val label: String,
    val version: String,
    val ok: Boolean,
    val code: String,
    val message: String,
    val method: String,
    val ts: Long,
)

/** What the authorizer is currently able to do. */
data class AuthState(
    val privileged: Boolean = false,
    val installGranted: Boolean = false,
    val canInstall: Boolean = true,
    val isDefault: Boolean = false,
    val root: String = "unknown",
    val shizukuLib: Boolean = false,
    val shizukuRunning: Boolean = false,
    val shizukuGranted: Boolean = false,
    val shizukuInstalled: Boolean = false,
)

/**
 * The app's own little state store.
 *
 * The web UI kept a plain `S` object and re-rendered innerHTML whenever anything
 * changed; this is the same idea with Compose state instead of innerHTML. One
 * process, one activity, so a single object is the whole store.
 */
object Pm {
    lateinit var app: Application
        private set

    var apps by mutableStateOf<List<AppRow>?>(null)
    var history by mutableStateOf<List<HistRow>>(emptyList())
    var auth by mutableStateOf(AuthState())
    var deviceInfo by mutableStateOf<JSONObject?>(null)

    /** The Hall of Fame: the list lives on the public ntfy topic, cached on the device. */
    lateinit var hof: HallOfFame

    /** One-shot messages: a toast is shown and the list is cleared. */
    val messages = mutableStateListOf<String>()

    fun init(application: Application) {
        app = application
        PmPrefs.init(application)
        Strings.init(application)
        history = readHistory(application)
        hof = HallOfFame(application)
        refreshAuth()
    }

    fun toast(msg: String) {
        messages.add(msg)
    }

    // ---------------------------------------------------------------- history

    private const val HIST = "history"

    private fun readHistory(context: Context): List<HistRow> {
        val raw = context.getSharedPreferences("pm_ui", Context.MODE_PRIVATE).getString(HIST, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                HistRow(
                    pkg = o.optString("pkg"),
                    label = o.optString("label"),
                    version = o.optString("v"),
                    ok = o.optBoolean("ok"),
                    code = o.optString("code"),
                    message = o.optString("msg"),
                    method = o.optString("method"),
                    ts = o.optLong("ts"),
                )
            }
        } catch (t: Throwable) {
            emptyList()
        }
    }

    fun recordHistory(row: HistRow) {
        val next = (listOf(row) + history).take(40)
        history = next
        val arr = JSONArray()
        next.forEach { r ->
            arr.put(
                JSONObject()
                    .put("pkg", r.pkg).put("label", r.label).put("v", r.version)
                    .put("ok", r.ok).put("code", r.code).put("msg", r.message)
                    .put("method", r.method).put("ts", r.ts),
            )
        }
        app.getSharedPreferences("pm_ui", Context.MODE_PRIVATE).edit().putString(HIST, arr.toString()).apply()
    }

    fun clearHistory() {
        history = emptyList()
        app.getSharedPreferences("pm_ui", Context.MODE_PRIVATE).edit().remove(HIST).apply()
    }

    // ---------------------------------------------------------------- apps

    fun refreshApps() {
        val context = app
        val pm = context.packageManager
        val list =
            pm.getInstalledPackages(0).mapNotNull { pi ->
                val ai: ApplicationInfo = pi.applicationInfo ?: return@mapNotNull null
                AppRow(
                    pkg = pi.packageName,
                    label = ai.loadLabel(pm).toString(),
                    version = pi.versionName ?: "",
                    system = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                    enabled = ai.enabled,
                )
            }.sortedBy { it.label.lowercase() }
        apps = list
    }

    // ---------------------------------------------------------------- auth

    fun refreshAuth() {
        val context = app
        val pm = context.packageManager
        val shizukuInstalled =
            try {
                pm.getPackageInfo("moe.shizuku.privileged.api", 0)
                true
            } catch (t: Throwable) {
                false
            }
        auth =
            AuthState(
                privileged = isPrivileged(context),
                installGranted = context.checkSelfPermission(android.Manifest.permission.INSTALL_PACKAGES) == PackageManager.PERMISSION_GRANTED,
                canInstall = Build.VERSION.SDK_INT < 26 || pm.canRequestPackageInstalls(),
                isDefault = isDefaultInstaller(context),
                root = when (com.packageme.installer.Shell.rootCached()) {
                    true -> "yes"
                    false -> "no"
                    null -> "unknown"
                },
                shizukuLib = com.packageme.installer.Shell.shizukuLibPresent(),
                shizukuRunning = com.packageme.installer.Shell.shizukuRunning(),
                shizukuGranted = com.packageme.installer.Shell.shizukuGranted(),
                shizukuInstalled = shizukuInstalled,
            )
    }

    private fun isPrivileged(context: Context): Boolean =
        context.checkSelfPermission(android.Manifest.permission.INSTALL_PACKAGES) == PackageManager.PERMISSION_GRANTED

    private fun isDefaultInstaller(context: Context): Boolean {
        return try {
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW)
            intent.setDataAndType(android.net.Uri.parse("content://x/x.apk"), "application/vnd.android.package-archive")
            val res = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            res?.activityInfo?.packageName == context.packageName
        } catch (t: Throwable) {
            false
        }
    }
}

/** Loads a package's icon as an [ImageBitmap], or null when it cannot be read. */
fun loadAppIcon(context: Context, pkg: String): ImageBitmap? {
    return try {
        val drawable: Drawable = context.packageManager.getApplicationIcon(pkg)
        drawable.toBitmap(96, 96).asImageBitmap()
    } catch (t: Throwable) {
        null
    }
}

fun Bitmap.asIcon(): ImageBitmap = asImageBitmap()

/**
 * The accent colour an app's icon carries — the web UI's "Colour from app icon".
 *
 * The same weighted average the web UI used: a pixel counts by how saturated it
 * is and how far it is from the middle of the luminance range, so a coloured
 * mark beats a white or grey background.
 */
fun iconTint(icon: ImageBitmap?): androidx.compose.ui.graphics.Color? {
    if (icon == null) return null
    return try {
        val src = icon.asAndroidBitmap()
        val small = android.graphics.Bitmap.createScaledBitmap(src, 32, 32, true)
        var r = 0.0
        var g = 0.0
        var b = 0.0
        var w = 0.0
        for (y in 0 until 32) {
            for (x in 0 until 32) {
                val p = small.getPixel(x, y)
                val a = android.graphics.Color.alpha(p)
                if (a < 200) continue
                val pr = android.graphics.Color.red(p)
                val pg = android.graphics.Color.green(p)
                val pb = android.graphics.Color.blue(p)
                val mx = maxOf(pr, pg, pb)
                val mn = minOf(pr, pg, pb)
                val sat = if (mx > 0) (mx - mn).toDouble() / mx else 0.0
                val lum = (mx + mn) / 510.0
                val wt = sat * sat * (1 - Math.abs(lum - 0.5))
                r += pr * wt
                g += pg * wt
                b += pb * wt
                w += wt
            }
        }
        if (w < 0.5) return null
        androidx.compose.ui.graphics.Color(
            (r / w).toInt().coerceIn(0, 255),
            (g / w).toInt().coerceIn(0, 255),
            (b / w).toInt().coerceIn(0, 255),
        )
    } catch (t: Throwable) {
        null
    }
}

/** Decodes a "data:image/png;base64,…" icon string (what Pkg.iconData produces) into an ImageBitmap. */
fun decodeDataUrl(s: String?): ImageBitmap? {
    if (s.isNullOrEmpty()) return null
    return try {
        val comma = s.indexOf(',')
        val b64 = if (comma >= 0) s.substring(comma + 1) else s
        val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (t: Throwable) {
        null
    }
}

// -------------------------------------------------------------------- formatting

fun fmtSize(b: Long): String {
    if (b < 1024) return "$b B"
    if (b < 1048576) return String.format("%.1f KB", b / 1024.0)
    if (b < 1073741824L) return String.format("%.1f MB", b / 1048576.0)
    return String.format("%.2f GB", b / 1073741824.0)
}

fun timeAgo(ts: Long): String {
    val s = (System.currentTimeMillis() - ts) / 1000
    return when {
        s < 60 -> "just now"
        s < 3600 -> "${s / 60}m ago"
        s < 86400 -> "${s / 3600}h ago"
        else -> "${s / 86400}d ago"
    }
}
