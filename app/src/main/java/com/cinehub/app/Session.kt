package com.cinehub.app
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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

@Composable
fun session(movie: Movie, player: ExoPlayer): Session {
    val s = remember { Session(movie, player) }
    var last by remember { mutableStateOf(s.episode) }
    LaunchedEffect(s.source) {
        val keep = if (s.episode == last && !s.live) player.currentPosition else 0L
        last = s.episode
        val item = MediaItem.Builder().setUri(s.source.url)
        if (s.source.type == "m3u8" && !s.live || ".m3u8" in s.source.url) item.setMimeType(MimeTypes.APPLICATION_M3U8)
        player.setMediaItem(item.build(), keep)
        player.prepare()
        player.play()
    }
    LaunchedEffect(Unit) {
        while (true) {
            s.at = player.currentPosition
            s.length = player.duration.coerceAtLeast(0)
            s.playing = player.playWhenReady
            s.tracks = player.currentTracks
            s.error = player.playerError != null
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
        FilledTonalButton({ open = true }, modifier, shape = MaterialTheme.shapes.small) { Text("$label  ▾") }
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
