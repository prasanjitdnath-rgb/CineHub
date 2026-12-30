package com.cinehub.app
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import org.json.*
import java.net.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

data class Source(val name: String, val url: String, val type: String)
data class Movie(val title: String, val about: String, val poster: String, val info: String, val sources: List<Source>, val episodes: List<Episode>,
                 val year: String = "", val badge: String = "", val chips: List<String> = emptyList(),
                 val rating: String = "")
data class Episode(val season: Int, val number: Int, val sources: List<Source>)
object Now { var movie: Movie? = null; var source = 0; var channels = emptyList<Movie>() }

private fun sources(o: JSONObject) = o.optJSONArray("player").objects().map {
    Source(it.optString("translator"), it.optString("url"), it.optString("source"))
}
private fun day(time: Long) = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(time))

// The first request of each day goes to the server, later ones read the saved copy
fun fetch(url: String, cache: Boolean, valid: (String) -> Boolean = { it.trimStart().startsWith("[") || it.trimStart().startsWith("{") }): String {
    val file = File(Config.cacheDir, "api" + url.hashCode())
    if (cache && file.exists() && day(file.lastModified()) == day(System.currentTimeMillis())) return file.readText()
    return try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 15000
        val text = c.inputStream.bufferedReader().use { it.readText() }
        if (cache && valid(text)) file.writeText(text)
        text
    } catch (e: Exception) {
        if (cache && file.exists()) file.readText() else throw e
    }
}

private fun JSONArray?.objects() = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

private fun find(v: Any?): List<JSONObject> = when (v) {
    is JSONArray -> (0 until v.length()).flatMap { find(v.opt(it)) }
    is JSONObject -> if (v.has("title_en") || v.has("title_ru")) listOf(v) else v.keys().asSequence().toList().flatMap { find(v.opt(it)) }
    else -> emptyList()
}

private fun parse(text: String): List<Movie> {
    val array = find(JSONTokener(text).nextValue())
    return array.map { m ->
        val rating = m.optJSONObject("ratings")?.optJSONObject("imdb")?.optDouble("rating") ?: 0.0
        val info = listOfNotNull(
            m.optInt("year").takeIf { it > 0 }?.toString(),
            m.optInt("duration").takeIf { it > 0 }?.let { "$it min" },
            rating.takeIf { it > 0 }?.let { "IMDb $it" },
            m.optJSONArray("genres").objects().joinToString { it.optString("name") },
            m.optJSONArray("languages").objects().joinToString { it.optString("name") }
        ).filter { it.isNotBlank() }.joinToString("  |  ")
        val badge = m.optJSONArray("player").objects().map { it.optString("quality") }.firstOrNull { it.isNotBlank() }.orEmpty()
        Movie(m.optString("title_en").ifBlank { m.optString("title_ru") },
            m.optString("description"), m.optString("poster"), info,
 sources(m),
            m.optJSONArray("seasons").objects().flatMap { s ->
                s.optJSONArray("episodes").objects().map { Episode(s.optInt("season"), it.optInt("episode"), sources(it)) }
            },
            m.optInt("year").takeIf { it > 0 }?.toString().orEmpty(), badge,
            (listOf(badge) + m.optJSONArray("languages").objects().map { it.optString("name") }).filter { it.isNotBlank() },
            rating.takeIf { it > 0 }?.let { String.format(Locale.US, "%.1f", it) }.orEmpty())
    }
}

// key is "bollywood", "hollywood", "serials", or "" for the Home suggestions
class Feed(val label: String, private val key: String, private val query: String = "") {
    val items = mutableStateListOf<Movie>()
    var status by mutableStateOf("Loading")
    private var page = 1
    private var busy = false
    private var done = false

    private fun address(): String {
        val base = Config.get("base_url").trimEnd('/')
        if (key.isEmpty()) return base
        val search = if (query.isBlank()) "" else "&${Config.get("search_param")}=" + URLEncoder.encode(query, "UTF-8")
        return "$base/${Config.get(key)}?${Config.get("page_param")}=$page&${Config.get("limit_param")}=${Config.get("limit")}$search"
    }

    suspend fun more() {
        if (busy || done) return
        busy = true
        status = if (items.isEmpty()) "Loading" else "Loading more"
        try {
            val list = withContext(Dispatchers.IO) {
                parse(fetch(address(), query.isBlank()))
            }
            val fresh = list.distinct().filterNot { it in items }
            items.addAll(fresh)
            page++
            done = key.isEmpty() || fresh.isEmpty()
            status = if (items.isEmpty()) "No titles found" else ""
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            status = "Couldn't load. Check your connection, then select to retry."
        } finally {
            busy = false
        }
    }
}
