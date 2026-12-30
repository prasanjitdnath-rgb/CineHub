package com.cinehub.app
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay

// Playback state shared by the mobile and TV players
class Session(start: Movie, val player: ExoPlayer) {
    var movie by mutableStateOf(start)
    val native = movie.episodes.filter { e -> e.sources.any { it.type != "iframe" } }.sortedWith(compareBy({ it.season }, { it.number }))
    var episode by mutableStateOf(movie.episodes.firstOrNull { e -> e.sources.any { it.type != "iframe" } })
    var choice by mutableIntStateOf(Now.source)
    val sources get() = (episode?.sources ?: movie.sources).filter { it.type != "iframe" }
    val source get() = (episode?.sources ?: movie.sources).getOrNull(choice)?.takeIf { it.type != "iframe" } ?: sources.first()
    val live get() = source.type == "live"
    val title get() = movie.title + (episode?.let { " - S%02dE%02d".format(it.season, it.number) } ?: "")
    // Previous / next: channel on Live TV, episode in a series
    private fun target(way: Int): Any? = if (live) Now.channels.getOrNull(Now.channels.indexOf(movie).let { if (it < 0) -9 else it + way })
        else episode?.let { native.getOrNull(native.indexOf(it) + way) }
    fun has(way: Int) = target(way) != null
    fun step(way: Int) {
        when (val next = target(way)) {
            is Movie -> { choice = 0; movie = next }
            is Episode -> episode = next
        }
    }
    var at by mutableLongStateOf(0L)
    var length by mutableLongStateOf(0L)
    var playing by mutableStateOf(true)
    var error by mutableStateOf(false)
    var tracks by mutableStateOf(Tracks.EMPTY)
    val progress get() = if (length > 0) (at.toFloat() / length).coerceIn(0f, 1f) else 0f
    fun toggle() { if (player.playWhenReady) player.pause() else player.play(); playing = player.playWhenReady }
    fun seek(by: Long) { if (!live) player.seekTo((player.currentPosition + by).coerceAtLeast(0)) }
}

fun resumeKey(m: Movie, e: Episode?) = m.title + "|" + m.info + "|" + (e?.let { "${it.season},${it.number}" } ?: "")

@Composable
fun session(movie: Movie, player: ExoPlayer): Session {
    val saved = LocalContext.current.getSharedPreferences("resume", 0)
    val s = remember {
        Session(movie, player).also { s ->
            // Reopen a series on the episode watched last
            val last = saved.getString("e" + movie.title, null)
            s.native.find { "${it.season},${it.number}" == last }?.let { s.episode = it }
        }
    }
    var last by remember { mutableStateOf(s.episode) }
    LaunchedEffect(s.source) {
        val key = resumeKey(s.movie, s.episode)
        val keep = when {
            s.live -> 0L
            s.episode == last && player.currentMediaItem != null -> player.currentPosition
            else -> saved.getLong(key, 28_000L) // new videos start at 0:28
        }
        last = s.episode
        s.episode?.let { saved.edit().putString("e" + s.movie.title, "${it.season},${it.number}").apply() }
        val item = MediaItem.Builder().setUri(s.source.url).setMediaId(if (s.live) "" else key)
        if (s.source.type == "m3u8" && !s.live || ".m3u8" in s.source.url) item.setMimeType(MimeTypes.APPLICATION_M3U8)
        player.setMediaItem(item.build(), keep)
        player.prepare()
        player.play()
    }
    // Live TV: a channel that errors or stays silent for 15s is hidden and the next one starts
    val context = LocalContext.current
    var failures by remember { mutableIntStateOf(0) }
    LaunchedEffect(s.source) {
        var waited = 0
        while (s.live) {
            delay(500)
            if (player.playbackState == Player.STATE_READY) { waited = 0; failures = 0; continue }
            val problem = player.playerError
            if (problem?.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                player.seekToDefaultPosition(); player.prepare(); continue
            }
            if (player.playWhenReady) waited++
            if (problem == null && waited < 30) continue
            // No internet, or many failures in a row, is not the channel's fault
            if (!Dead.online(context) || failures >= 8) break
            failures++
            Dead.add(context, s.source.url)
            val at = Now.channels.indexOf(s.movie)
            Now.channels = Now.channels.filterNot { it == s.movie }
            val next = Now.channels.getOrNull(if (at < 0 || at >= Now.channels.size) 0 else at) ?: break
            Toast.makeText(context, "Channel not responding. Playing ${next.title}", Toast.LENGTH_SHORT).show()
            s.choice = 0
            s.movie = next
            break
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            s.at = player.currentPosition
            s.length = player.duration.coerceAtLeast(0)
            s.playing = player.playWhenReady
            s.tracks = player.currentTracks
            s.error = player.playerError != null
            val id = player.currentMediaItem?.mediaId.orEmpty()
            if (id.isNotEmpty() && s.length > 0 && s.at > 5000) {
                if (s.at > s.length * 0.95) saved.edit().remove(id).apply()
                else if (kotlin.math.abs(s.at - saved.getLong(id, 0L)) >= 3000) saved.edit().putLong(id, s.at).apply()
            }
            delay(500)
        }
    }
    return s
}

fun time(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return if (s < 3600) "%02d:%02d".format(s / 60, s % 60) else "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
}

@Composable
fun Pick(label: String, options: List<String>, modifier: Modifier = Modifier, pick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FocusButton("$label  ▾", modifier) { open = true }
        DropdownMenu(open, { open = false }) {
            options.forEachIndexed { i, o -> DropdownMenuItem({ Text(o) }, { open = false; pick(i) }) }
        }
    }
}

// Season, episode and language menus
@Composable
fun Pickers(s: Session, first: Modifier = Modifier) {
    s.episode?.let { current ->
        val seasons = s.native.map { it.season }.distinct()
        Pick("Season ${current.season}", seasons.map { "Season $it" }) { i -> s.episode = s.native.first { it.season == seasons[i] } }
        val list = s.native.filter { it.season == current.season }
        Pick("Episode ${current.number}", list.map { "Episode ${it.number}" }) { s.episode = list[it] }
    }
    Pick(s.source.name, s.sources.map { it.name }, first) { i ->
        s.choice = (s.episode?.sources ?: s.movie.sources).indexOf(s.sources[i])
    }
    TrackPick(s, C.TRACK_TYPE_AUDIO, "Audio")
}

@Composable
fun TrackPick(s: Session, type: Int, label: String) {
    val found = s.tracks.groups.filter { it.type == type }.flatMap { g -> (0 until g.length).map { g to it } }
    if (found.size > 1) Pick(label, found.map { (g, i) ->
        val f = g.getTrackFormat(i)
        if (type == C.TRACK_TYPE_VIDEO) "${f.height}p" else f.label ?: f.language ?: "Track ${i + 1}"
    }) { n ->
        val (g, i) = found[n]
        s.player.trackSelectionParameters = s.player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build()
    }
}
