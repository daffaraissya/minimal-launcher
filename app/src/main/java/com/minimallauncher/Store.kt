package com.minimallauncher

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

/** [feed] is the address that last worked, found from [url]. */
data class Source(val name: String, val url: String, val feed: String? = null)

/** Apps are named by component, "package/activity". Day keys in [opens] are epoch days. */
data class Saved(
    val setupDone: Boolean = false,
    val home: List<String> = emptyList(),
    val dock: List<String> = emptyList(),
    val rules: Map<String, Rule> = emptyMap(),
    val exempt: Set<String> = emptySet(),
    val distracting: Set<String> = emptySet(),
    val unlockAllowed: Boolean = true,
    val unlockedUntil: Map<String, Long> = emptyMap(),
    /** Emergency unlocks used on [unlockDay], for all apps together. */
    val unlockDay: Long = 0,
    val unlocksUsed: Int = 0,
    val textSize: Int = 1,
    val centered: Boolean = false,
    val showClock: Boolean = true,
    val clock24: Boolean = true,
    val favorites: List<Contact> = emptyList(),
    val sources: List<Source> = defaultSources,
    val opens: Map<Long, Map<String, Int>> = emptyMap(),
)

val defaultSources = listOf(
    Source("The Conversation Indonesia", "https://theconversation.com/id/articles.atom"),
    Source("Tempo", "https://www.tempo.co"),
    Source("Project Multatuli", "https://projectmultatuli.org"),
    Source("Mojok", "https://mojok.co"),
    Source("Bloomberg Markets", "https://www.bloomberg.com/feeds/markets/news.rss"),
    Source("Nikkei Asia", "https://asia.nikkei.com/rss/feed/nar"),
    Source("CNA", "https://www.channelnewsasia.com/api/v1/rss-outbound-feed?_format=xml&category=6511"),
)

private val Context.data by preferencesDataStore("launcher", ReplaceFileCorruptionHandler { emptyPreferences() })
private val KEY = stringPreferencesKey("state")

class Store(private val context: Context) {
    /** Null on the very first start. */
    suspend fun load(): Saved? =
        context.data.data.first()[KEY]?.let { runCatching { read(JSONObject(it)) }.getOrNull() }

    suspend fun save(s: Saved) { context.data.edit { it[KEY] = write(s).toString() } }

    private fun write(s: Saved) = JSONObject().apply {
        put("setupDone", s.setupDone)
        put("home", JSONArray(s.home))
        put("dock", JSONArray(s.dock))
        put("rules", JSONObject().apply {
            s.rules.forEach { (id, r) ->
                put(id, JSONObject().put("kind", r.kind.name).put("from", r.from).put("until", r.until).put("days", JSONArray(r.days.toList())))
            }
        })
        put("exempt", JSONArray(s.exempt.toList()))
        put("distracting", JSONArray(s.distracting.toList()))
        put("unlockAllowed", s.unlockAllowed)
        put("unlockedUntil", JSONObject().apply { s.unlockedUntil.forEach { (k, v) -> put(k, v) } })
        put("unlockDay", s.unlockDay)
        put("unlocksUsed", s.unlocksUsed)
        put("textSize", s.textSize)
        put("centered", s.centered)
        put("showClock", s.showClock)
        put("clock24", s.clock24)
        put("favorites", JSONArray().apply {
            s.favorites.forEach { put(JSONObject().put("name", it.name).put("number", it.number)) }
        })
        put("sources", JSONArray().apply {
            s.sources.forEach { put(JSONObject().put("name", it.name).put("url", it.url).putOpt("feed", it.feed)) }
        })
        put("opens", JSONObject().apply {
            s.opens.forEach { (day, counts) ->
                put(day.toString(), JSONObject().apply { counts.forEach { (k, v) -> put(k, v) } })
            }
        })
    }

    private fun read(o: JSONObject) = Saved(
        setupDone = o.optBoolean("setupDone"),
        home = o.optJSONArray("home").strings(),
        dock = o.optJSONArray("dock").strings(),
        rules = o.optJSONObject("rules").entries { r, id ->
            r.getJSONObject(id).let { j ->
                val days = j.getJSONArray("days")
                Rule(RuleKind.valueOf(j.getString("kind")), j.getInt("from"), j.getInt("until"), (0 until days.length()).map(days::getInt).toSet())
            }
        },
        exempt = o.optJSONArray("exempt").strings().toSet(),
        distracting = o.optJSONArray("distracting").strings().toSet(),
        unlockAllowed = o.optBoolean("unlockAllowed", true),
        unlockedUntil = o.optJSONObject("unlockedUntil").entries { j, k -> j.getLong(k) },
        unlockDay = o.optLong("unlockDay"),
        unlocksUsed = o.optInt("unlocksUsed"),
        textSize = o.optInt("textSize", 1).coerceIn(0, 2),
        centered = o.optBoolean("centered"),
        showClock = o.optBoolean("showClock", true),
        clock24 = o.optBoolean("clock24", true),
        favorites = o.optJSONArray("favorites")?.let { a ->
            (0 until a.length()).map { i -> a.getJSONObject(i).let { Contact(it.getString("name"), it.getString("number")) } }
        }.orEmpty(),
        sources = o.optJSONArray("sources")?.let { a ->
            (0 until a.length()).map { i ->
                a.getJSONObject(i).let { Source(it.getString("name"), it.getString("url"), it.optString("feed").ifEmpty { null }) }
            }
        } ?: defaultSources,
        opens = o.optJSONObject("opens").entries { j, day -> j.optJSONObject(day).entries { c, k -> c.getInt(k) } }
            .mapKeys { it.key.toLong() },
    )
}

internal fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }

private fun <V> JSONObject?.entries(value: (JSONObject, String) -> V): Map<String, V> =
    this?.keys()?.asSequence()?.associateWith { value(this, it) }.orEmpty()
