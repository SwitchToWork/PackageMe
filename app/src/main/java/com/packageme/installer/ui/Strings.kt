package com.packageme.installer.ui

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * The web UI's translations, ported.
 *
 * `i18n.js` was an exact-text table: an English string in, the same string in
 * the chosen language out, or the English one when the table has no row for it.
 * That is the same contract here — [t] takes the English text a composable was
 * written with and returns the translation in force.
 */
object Strings {
    private var langs: List<String> = emptyList()
    private var names: Map<String, String> = emptyMap()
    private var rows: Map<String, JSONArray> = emptyMap()
    private var index = -1

    /** Language names as the picker shows them, e.g. "hi" -> "हिन्दी". */
    fun names(): Map<String, String> = names

    fun init(context: Context) {
        if (rows.isNotEmpty()) return
        try {
            val raw = context.assets.open("i18n.json").bufferedReader().use { it.readText() }
            val o = JSONObject(raw)
            val l = o.optJSONArray("langs") ?: JSONArray()
            langs = (0 until l.length()).map { l.getString(it) }
            val nm = o.optJSONObject("names") ?: JSONObject()
            names = nm.keys().asSequence().associateWith { nm.optString(it) }
            val r = o.optJSONArray("rows") ?: JSONArray()
            val m = HashMap<String, JSONArray>(r.length())
            for (i in 0 until r.length()) {
                val row = r.optJSONArray(i) ?: continue
                if (row.length() == 0) continue
                m[row.getString(0)] = row
            }
            rows = m
        } catch (t: Throwable) {
            rows = emptyMap()
        }
        apply(PmPrefs.lang)
    }

    /** "auto" follows the device language; any other code is one of [langs]. */
    fun apply(code: String) {
        if (code == "auto" || code.isEmpty()) {
            val device = Locale.getDefault().language
            index = langs.indexOf(device)
        } else {
            index = langs.indexOf(code)
        }
    }

    /**
     * The English text, translated into the language in force (or itself when there
     * is no row). Composable so it reads the language setting: changing it repaints
     * every string in the tree.
     */
    @androidx.compose.runtime.Composable
    fun t(text: String): String {
        PmPrefs.lang
        return lookup(text)
    }

    private fun lookup(text: String): String {
        if (index < 0 || text.isEmpty()) return text
        val row = rows[text] ?: return text
        val v = row.optString(index + 1, "")
        return v.ifEmpty { text }
    }
}
