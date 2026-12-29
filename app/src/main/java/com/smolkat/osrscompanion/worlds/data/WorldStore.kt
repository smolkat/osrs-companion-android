package com.smolkat.osrscompanion.worlds.data

import android.content.Context
import android.content.SharedPreferences
import com.smolkat.osrscompanion.worlds.core.FilterPreset
import com.smolkat.osrscompanion.worlds.core.MembershipFilter
import com.smolkat.osrscompanion.worlds.core.PingFilter
import com.smolkat.osrscompanion.worlds.core.PingStats
import com.smolkat.osrscompanion.worlds.core.PingStatus
import com.smolkat.osrscompanion.worlds.core.PopulationFilter
import com.smolkat.osrscompanion.worlds.core.SortColumn
import com.smolkat.osrscompanion.worlds.core.SortDirection
import com.smolkat.osrscompanion.worlds.core.WorldCategoryFilter
import com.smolkat.osrscompanion.worlds.core.WorldEntry
import com.smolkat.osrscompanion.worlds.core.WorldFilterState
import com.smolkat.osrscompanion.worlds.core.WorldRegion
import org.json.JSONArray
import org.json.JSONObject

class WorldStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): AppSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return AppSettings()
        return runCatching {
            val o = JSONObject(raw)
            AppSettings(
                themeMode = enumOrDefault(o.optString("themeMode"), ThemeMode.DARK),
                accentPalette = enumOrDefault(o.optString("accentPalette"), AccentPalette.GOLD),
                rowDensity = enumOrDefault(o.optString("rowDensity"), RowDensity.COMFORTABLE),
                pingPortMode = enumOrDefault(o.optString("pingPortMode"), PingPortMode.AUTO),
                pingTimeoutMs = o.optInt("pingTimeoutMs", 1200).coerceIn(400, 4000),
                pingConcurrency = o.optInt("pingConcurrency", 12).coerceIn(4, 24),
                autoRefreshSeconds = o.optInt("autoRefreshSeconds", 60),
                autoPingOnRefresh = o.optBoolean("autoPingOnRefresh", false),
                pinFavoritesTop = o.optBoolean("pinFavoritesTop", true),
                showNotesInline = o.optBoolean("showNotesInline", true),
                userTotalLevel = o.optInt("userTotalLevel", 0).coerceIn(0, 2376),
                goodPingMaxMs = o.optInt("goodPingMaxMs", 60).coerceIn(20, 200),
                fairPingMaxMs = o.optInt("fairPingMaxMs", 130).coerceIn(40, 350),
                highPingMaxMs = o.optInt("highPingMaxMs", 220).coerceIn(80, 600)
            )
        }.getOrDefault(AppSettings())
    }

    fun saveSettings(settings: AppSettings) {
        val o = JSONObject().apply {
            put("themeMode", settings.themeMode.name)
            put("accentPalette", settings.accentPalette.name)
            put("rowDensity", settings.rowDensity.name)
            put("pingPortMode", settings.pingPortMode.name)
            put("pingTimeoutMs", settings.pingTimeoutMs)
            put("pingConcurrency", settings.pingConcurrency)
            put("autoRefreshSeconds", settings.autoRefreshSeconds)
            put("autoPingOnRefresh", settings.autoPingOnRefresh)
            put("pinFavoritesTop", settings.pinFavoritesTop)
            put("showNotesInline", settings.showNotesInline)
            put("userTotalLevel", settings.userTotalLevel)
            put("goodPingMaxMs", settings.goodPingMaxMs)
            put("fairPingMaxMs", settings.fairPingMaxMs)
            put("highPingMaxMs", settings.highPingMaxMs)
        }
        prefs.edit().putString(KEY_SETTINGS, o.toString()).apply()
    }

    fun loadFavorites(): Set<Int> {
        val set = prefs.getStringSet(KEY_FAVORITES, emptySet()).orEmpty()
        val out = LinkedHashSet<Int>(set.size)
        for (s in set) {
            s.toIntOrNull()?.let { out.add(it) }
        }
        return out
    }

    fun saveFavorites(favorites: Set<Int>) {
        val strSet = favorites.mapTo(LinkedHashSet(favorites.size)) { it.toString() }
        prefs.edit().putStringSet(KEY_FAVORITES, strSet).apply()
    }

    fun loadNotes(): Map<Int, String> {
        val raw = prefs.getString(KEY_NOTES, null) ?: return emptyMap()
        return runCatching {
            val o = JSONObject(raw)
            val out = LinkedHashMap<Int, String>()
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val id = k.toIntOrNull() ?: continue
                val note = o.optString(k, "").trim()
                if (note.isNotEmpty()) out[id] = note
            }
            out
        }.getOrDefault(emptyMap())
    }

    fun saveNotes(notes: Map<Int, String>) {
        val o = JSONObject()
        for ((id, note) in notes) {
            if (note.isNotBlank()) {
                o.put(id.toString(), note.trim())
            }
        }
        prefs.edit().putString(KEY_NOTES, o.toString()).apply()
    }

    fun loadFilterState(): WorldFilterState {
        val raw = prefs.getString(KEY_FILTER_STATE, null) ?: return WorldFilterState()
        return runCatching {
            decodeFilterState(JSONObject(raw))
        }.getOrDefault(WorldFilterState())
    }

    fun saveFilterState(state: WorldFilterState) {
        prefs.edit().putString(KEY_FILTER_STATE, encodeFilterState(state).toString()).apply()
    }

    fun loadCustomPresets(): List<FilterPreset> {
        val raw = prefs.getString(KEY_PRESETS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<FilterPreset>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val name = o.optString("name")
                if (id.isBlank() || name.isBlank()) continue
                val desc = o.optString("description")
                val filterObj = o.optJSONObject("filter") ?: continue
                out.add(
                    FilterPreset(
                        id = id,
                        name = name,
                        description = desc,
                        filter = decodeFilterState(filterObj),
                        builtIn = false
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    fun saveCustomPresets(presets: List<FilterPreset>) {
        val arr = JSONArray()
        for (p in presets) {
            if (p.builtIn) continue
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("description", p.description)
                    put("filter", encodeFilterState(p.filter))
                }
            )
        }
        prefs.edit().putString(KEY_PRESETS, arr.toString()).apply()
    }

    fun loadCachedWorlds(): Pair<List<WorldEntry>, Long> {
        val raw = prefs.getString(KEY_WORLDS_CACHE, null) ?: return emptyList<WorldEntry>() to 0L
        val fetchedAt = prefs.getLong(KEY_WORLDS_FETCHED_AT, 0L)
        val worlds = runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<WorldEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    WorldEntry(
                        id = o.getInt("id"),
                        flags = o.getInt("flags"),
                        host = o.getString("host"),
                        activity = o.optString("activity", "-"),
                        locationCode = o.optInt("loc", -1),
                        players = o.optInt("players", -1)
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
        return worlds to fetchedAt
    }

    fun saveCachedWorlds(worlds: List<WorldEntry>, fetchedAtMs: Long) {
        val arr = JSONArray()
        for (w in worlds) {
            arr.put(
                JSONObject().apply {
                    put("id", w.id)
                    put("flags", w.flags)
                    put("host", w.host)
                    put("activity", w.activity)
                    put("loc", w.locationCode)
                    put("players", w.players)
                }
            )
        }
        prefs.edit()
            .putString(KEY_WORLDS_CACHE, arr.toString())
            .putLong(KEY_WORLDS_FETCHED_AT, fetchedAtMs)
            .apply()
    }

    fun loadCachedPings(): Map<Int, PingStats> {
        val raw = prefs.getString(KEY_PING_CACHE, null) ?: return emptyMap()
        return runCatching {
            val o = JSONObject(raw)
            val out = LinkedHashMap<Int, PingStats>()
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val id = k.toIntOrNull() ?: continue
                val p = o.optJSONObject(k) ?: continue
                val lastMs = if (p.has("ms") && !p.isNull("ms")) p.getInt("ms") else null
                val updated = p.optLong("ts", 0L)
                val port = if (p.has("port") && !p.isNull("port")) p.getInt("port") else null
                if (lastMs != null && lastMs > 0) {
                    out[id] = PingStats(
                        status = PingStatus.OK,
                        lastMs = lastMs,
                        samples = listOf(lastMs),
                        updatedAtMs = updated,
                        portUsed = port
                    )
                }
            }
            out
        }.getOrDefault(emptyMap())
    }

    fun saveCachedPings(pings: Map<Int, PingStats>) {
        val o = JSONObject()
        for ((id, stats) in pings) {
            val ms = stats.lastMs ?: continue
            if (stats.status != PingStatus.OK) continue
            o.put(
                id.toString(),
                JSONObject().apply {
                    put("ms", ms)
                    put("ts", stats.updatedAtMs)
                    if (stats.portUsed != null) put("port", stats.portUsed)
                }
            )
        }
        prefs.edit().putString(KEY_PING_CACHE, o.toString()).apply()
    }

    fun clearCache() {
        prefs.edit()
            .remove(KEY_WORLDS_CACHE)
            .remove(KEY_WORLDS_FETCHED_AT)
            .remove(KEY_PING_CACHE)
            .apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun encodeFilterState(s: WorldFilterState): JSONObject = JSONObject().apply {
        put("query", s.query)
        put("membership", s.membership.name)
        put("category", s.category.name)
        val regArr = JSONArray()
        for (r in s.regions) regArr.put(r.code)
        put("regions", regArr)
        put("population", s.population.name)
        put("pingFilter", s.pingFilter.name)
        put("favoritesOnly", s.favoritesOnly)
        put("namedOnly", s.namedOnly)
        if (s.maxSkillTotal != null) put("maxSkillTotal", s.maxSkillTotal)
        put("hideIneligibleSkillTotal", s.hideIneligibleSkillTotal)
        put("sortColumn", s.sortColumn.name)
        put("sortDirection", s.sortDirection.name)
    }

    private fun decodeFilterState(o: JSONObject): WorldFilterState {
        val regArr = o.optJSONArray("regions")
        val regions = LinkedHashSet<WorldRegion>()
        if (regArr != null) {
            for (i in 0 until regArr.length()) {
                val r = WorldRegion.fromCode(regArr.optString(i))
                if (r != WorldRegion.UNKNOWN) regions.add(r)
            }
        }
        val maxSkill = if (o.has("maxSkillTotal") && !o.isNull("maxSkillTotal")) {
            o.optInt("maxSkillTotal")
        } else {
            null
        }
        return WorldFilterState(
            query = o.optString("query", ""),
            membership = enumOrDefault(o.optString("membership"), MembershipFilter.ALL),
            category = enumOrDefault(o.optString("category"), WorldCategoryFilter.ALL),
            regions = regions,
            population = enumOrDefault(o.optString("population"), PopulationFilter.ANY),
            pingFilter = enumOrDefault(o.optString("pingFilter"), PingFilter.ANY),
            favoritesOnly = o.optBoolean("favoritesOnly", false),
            namedOnly = o.optBoolean("namedOnly", false),
            maxSkillTotal = maxSkill,
            hideIneligibleSkillTotal = o.optBoolean("hideIneligibleSkillTotal", false),
            sortColumn = enumOrDefault(o.optString("sortColumn"), SortColumn.WORLD),
            sortDirection = enumOrDefault(o.optString("sortDirection"), SortDirection.ASC)
        )
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, fallback: T): T {
        if (name.isNullOrBlank()) return fallback
        return runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)
    }

    companion object {
        private const val PREFS_NAME = "osrs_worlds_prefs"
        private const val KEY_SETTINGS = "settings"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_NOTES = "notes"
        private const val KEY_FILTER_STATE = "filter_state"
        private const val KEY_PRESETS = "custom_presets"
        private const val KEY_WORLDS_CACHE = "worlds_cache"
        private const val KEY_WORLDS_FETCHED_AT = "worlds_fetched_at"
        private const val KEY_PING_CACHE = "ping_cache"
    }
}
