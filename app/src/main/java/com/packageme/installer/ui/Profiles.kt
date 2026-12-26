package com.packageme.installer.ui

import org.json.JSONArray
import org.json.JSONObject

/**
 * A profile: how one package gets installed.
 *
 * The web UI kept these in localStorage as one JSON array. This is the same
 * shape and the same fields, in Kotlin.
 */
data class Profile(
    val id: String = "default",
    val name: String = "Default",
    val mode: String = "inherit",
    val installMode: String = "inherit",
    val installer: String = "",
    val replace: Boolean = true,
    val downgrade: Boolean = false,
    val testOnly: Boolean = false,
    val grantAll: Boolean = false,
    val allUsers: Boolean = false,
    val userId: Int = 0,
    val bypassTarget: Boolean = false,
    val dexopt: String = "",
    val deleteSource: Boolean = true,
    val deleteOriginal: Boolean = false,
    val splitMode: String = "smart",
    val sigCheck: Boolean = true,
    val confirmDowngrade: Boolean = true,
)

object Profiles {
    private fun toJson(p: Profile): JSONObject =
        JSONObject()
            .put("id", p.id).put("name", p.name).put("mode", p.mode).put("installMode", p.installMode)
            .put("installer", p.installer).put("replace", p.replace).put("downgrade", p.downgrade)
            .put("testOnly", p.testOnly).put("grantAll", p.grantAll).put("allUsers", p.allUsers)
            .put("userId", p.userId).put("bypassTarget", p.bypassTarget).put("dexopt", p.dexopt)
            .put("deleteSource", p.deleteSource).put("deleteOriginal", p.deleteOriginal)
            .put("splitMode", p.splitMode).put("sigCheck", p.sigCheck).put("confirmDowngrade", p.confirmDowngrade)

    private fun fromJson(o: JSONObject): Profile =
        Profile(
            id = o.optString("id", "default"),
            name = o.optString("name", "Default"),
            mode = o.optString("mode", "inherit"),
            installMode = o.optString("installMode", "inherit"),
            installer = o.optString("installer", ""),
            replace = o.optBoolean("replace", true),
            downgrade = o.optBoolean("downgrade", false),
            testOnly = o.optBoolean("testOnly", false),
            grantAll = o.optBoolean("grantAll", false),
            allUsers = o.optBoolean("allUsers", false),
            userId = o.optInt("userId", 0),
            bypassTarget = o.optBoolean("bypassTarget", false),
            dexopt = o.optString("dexopt", ""),
            deleteSource = o.optBoolean("deleteSource", true),
            deleteOriginal = o.optBoolean("deleteOriginal", false),
            splitMode = o.optString("splitMode", "smart"),
            sigCheck = o.optBoolean("sigCheck", true),
            confirmDowngrade = o.optBoolean("confirmDowngrade", true),
        )

    fun all(): List<Profile> {
        val raw = PmPrefs.profilesJson
        if (raw.isBlank()) return listOf(Profile())
        return try {
            val arr = JSONArray(raw)
            val list = (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
            if (list.isEmpty()) listOf(Profile()) else list
        } catch (t: Throwable) {
            listOf(Profile())
        }
    }

    fun save(list: List<Profile>) {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        PmPrefs.updateProfiles(arr.toString())
    }

    fun active(): Profile = all().firstOrNull { it.id == PmPrefs.activeProfileId } ?: all().first()

    fun upsert(p: Profile) {
        val list = all().toMutableList()
        val i = list.indexOfFirst { it.id == p.id }
        if (i >= 0) list[i] = p else list.add(p)
        save(list)
    }

    fun remove(id: String) {
        val list = all().filter { it.id != id }
        save(list.ifEmpty { listOf(Profile()) })
        if (PmPrefs.activeProfileId == id) PmPrefs.updateActiveProfile(list.firstOrNull()?.id ?: "default")
    }

    fun newId(): String = "p" + System.currentTimeMillis().toString(36)
}
