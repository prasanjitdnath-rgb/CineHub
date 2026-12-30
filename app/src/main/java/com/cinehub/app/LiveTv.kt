package com.cinehub.app
import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.*

private data class Channel(val name: String, val logo: String, val groups: List<String>, val url: String)

private fun channels(text: String): List<Channel> {
    val list = mutableListOf<Channel>()
    var info = ""
    fun attr(name: String) = info.substringAfter("$name=\"", "").substringBefore('"')
    text.lineSequence().map { it.trim() }.forEach {
        if (it.startsWith("#EXTINF")) info = it
        else if (it.startsWith("http") && info.isNotEmpty()) {
            list += Channel(info.substringAfterLast("\",").trim(), attr("tvg-logo"),
                attr("group-title").split(';').filter { g -> g.isNotBlank() }.ifEmpty { listOf("Other") }, it)
            info = ""
        }
    }
    return list.sortedBy { it.name.lowercase() }
}

private val first = listOf("All", "Movies", "News", "Music", "Entertainment")

@Composable
fun LiveTv(query: String) {
    val context = LocalContext.current
    var all by remember { mutableStateOf<List<Channel>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var group by remember { mutableStateOf("All") }
    val focused = LocalWindowInfo.current.isWindowFocused
    var checked by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { Dead.dailyCheck(context); checked++ }
    val dead = remember(focused, checked) { Dead.urls(context) }
    LaunchedEffect(attempt) {
        failed = false
        try {
            all = withContext(Dispatchers.IO) { channels(fetch(Config.get("live_url"), true) { "#EXTINF" in it }) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = true }
    }
    val list = all
    if (list == null) {
        if (failed) Text("Couldn't load channels. Select to retry.", Modifier.padding(16.dp).tv { attempt++ }.padding(8.dp))
        else Skeleton()
        return
    }
    val groups = remember(list) {
        val found = list.flatMap { it.groups }.distinct().sorted()
        first.filter { it == "All" || it in found } + found.filterNot { it in first }
    }
    LazyRow(contentPadding = PaddingValues(16.dp, 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(groups) { g ->
            Text(g, Modifier.tv { group = g }.background(if (g == group) Gold else Panel).padding(16.dp, 8.dp),
                color = if (g == group) Ink else Color.White)
        }
    }
    val shown = list.filter { it.url !in dead && (group == "All" || group in it.groups) && it.name.contains(query, true) }
    LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.enter(group), contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        items(shown) { c ->
            Column(Modifier.tv {
                Now.channels = shown.map { Movie(it.name, "", it.logo, "Live", listOf(Source(it.name, it.url, "live")), emptyList()) }
                Now.movie = Now.channels[shown.indexOf(c)]
                Now.source = 0
                context.startActivity(Intent(context, PlayerActivity::class.java))
            }.background(Panel), horizontalAlignment = Alignment.CenterHorizontally) {
                AsyncImage(c.logo, c.name, Modifier.fillMaxWidth().aspectRatio(1.4f).padding(12.dp), contentScale = ContentScale.Fit)
                Text(c.name, Modifier.padding(8.dp), maxLines = 1)
            }
        }
    }
}
