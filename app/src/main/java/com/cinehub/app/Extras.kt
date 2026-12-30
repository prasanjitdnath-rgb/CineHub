package com.cinehub.app
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 8000; readTimeout = 8000 }

// Live channels that failed. They stay hidden until a daily check finds them working
object Dead {
    private fun prefs(c: Context) = c.getSharedPreferences("dead", 0)
    fun urls(c: Context): Set<String> = prefs(c).getStringSet("urls", emptySet()).orEmpty().toSet()
    fun add(c: Context, url: String) = prefs(c).edit().putStringSet("urls", urls(c) + url).apply()

    fun online(c: Context): Boolean {
        val m = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return m.getNetworkCapabilities(m.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }

    private fun alive(url: String) = runCatching {
        val c = open(url)
        try {
            c.responseCode in 200..299 && c.inputStream.bufferedReader().let { r ->
                ".m3u8" !in url || r.readLine()?.contains("#EXTM3U") == true
            }
        } finally { c.disconnect() }
    }.getOrDefault(false)

    suspend fun dailyCheck(c: Context) = withContext(Dispatchers.IO) {
        val day = System.currentTimeMillis() / 86_400_000
        if (prefs(c).getLong("checked", 0) == day || !online(c)) return@withContext
        val back = urls(c).chunked(8).flatMap { group ->
            group.map { async { it.takeIf { u -> alive(u) } } }.awaitAll().filterNotNull()
        }
        prefs(c).edit().putStringSet("urls", urls(c) - back.toSet()).putLong("checked", day).apply()
    }
}

// IMDb rating through the OMDb API, used only when the catalog has none
object Ratings {
    suspend fun get(c: Context, m: Movie): String = withContext(Dispatchers.IO) {
        val prefs = c.getSharedPreferences("ratings", 0)
        val id = m.title + "|" + m.year
        val key = Config.get("omdb_key")
        prefs.getString(id, null) ?: if (key.isBlank()) "" else runCatching {
            val url = "https://www.omdbapi.com/?apikey=$key&y=${m.year}&t=" + URLEncoder.encode(m.title, "UTF-8")
            val json = JSONObject(open(url).inputStream.bufferedReader().use { it.readText() })
            val found = json.optString("imdbRating").takeIf { it.toFloatOrNull() != null }.orEmpty()
            prefs.edit().putString(id, found).apply()
            found
        }.getOrDefault("")
    }
}
