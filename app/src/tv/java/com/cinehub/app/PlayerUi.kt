package com.cinehub.app
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

import androidx.activity.compose.BackHandler
import androidx.compose.ui.focus.*
import androidx.compose.ui.input.key.*

private val Shade = Color(0x66000000)
private val Modes = listOf(AspectRatioFrameLayout.RESIZE_MODE_FIT, AspectRatioFrameLayout.RESIZE_MODE_ZOOM, AspectRatioFrameLayout.RESIZE_MODE_FILL)

@Composable
fun AppPlayer(movie: Movie, player: ExoPlayer) {
    val s = session(movie, player)
    var menu by remember { mutableStateOf(false) }
    var gear by remember { mutableStateOf(false) }
    var recent by remember { mutableStateOf(true) }
    var pressed by remember { mutableIntStateOf(0) }
    var mode by remember { mutableIntStateOf(0) }
    var lastKey by remember { mutableStateOf(Key.Unknown) }
    var lastTime by remember { mutableLongStateOf(0L) }
    var bar by remember { mutableStateOf(false) }
    val root = remember { FocusRequester() }
    val play = remember { FocusRequester() }
    BackHandler(menu) { menu = false }
    LaunchedEffect(pressed, gear) { recent = true; delay(5000); recent = false; if (!gear && s.playing) menu = false }
    LaunchedEffect(menu) { delay(100); runCatching { if (menu) play.requestFocus() else root.requestFocus() } }

    // Single press: 5 seconds. Second press in the same direction: 5 minutes in total
    fun skip(key: Key) {
        val now = System.currentTimeMillis()
        val double = key == lastKey && now - lastTime < 400
        s.seek((if (key == Key.DirectionLeft) -1 else 1) * if (double) 295_000L else 5_000L)
        lastKey = if (double) Key.Unknown else key
        lastTime = now
    }

    Box(Modifier.fillMaxSize().background(Color.Black).focusRequester(root).onPreviewKeyEvent {
        pressed++
        val down = it.type == KeyEventType.KeyDown && it.nativeKeyEvent.repeatCount == 0
        val way = when (it.key) {
            Key.MediaNext, Key.ChannelUp -> 1
            Key.MediaPrevious, Key.ChannelDown -> -1
            else -> 0
        }
        val ok = it.key == Key.DirectionCenter || it.key == Key.Enter
        val side = it.key == Key.DirectionLeft || it.key == Key.DirectionRight
        val vertical = it.key == Key.DirectionUp || it.key == Key.DirectionDown
        when {
            way != 0 -> { if (down) s.step(way); true }
            it.key == Key.MediaPlayPause -> { if (down) s.toggle(); true }
            menu || !(ok || side || vertical) -> false
            else -> {
                if (down) { if (ok) s.toggle() else if (side) skip(it.key) else menu = true }
                true
            }
        }
    }.focusable()) {
        AndroidView({ PlayerView(it).apply { this.player = player; useController = false; isFocusable = false } }, Modifier.fillMaxSize(),
            update = { it.resizeMode = Modes[mode] })
        if (s.error) Text("Couldn't play this stream. Press Up, then open settings.", Modifier.align(Alignment.TopCenter).padding(120.dp), color = Color.White)
        if (menu || recent || !s.playing) {
            Row(Modifier.fillMaxWidth().background(Shade).padding(48.dp, 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(s.title, Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Speed(s)
                Round(Icons.Default.AspectRatio, "Screen size") { mode = (mode + 1) % Modes.size }
                Round(Icons.Default.Settings, "Playback settings") { gear = true }
            }
            Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.CenterVertically) {
                Round(Icons.Default.SkipPrevious, "Previous", size = 64.dp, back = Disc, enabled = s.has(-1)) { s.step(-1) }
                Round(if (s.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause",
                    Modifier.focusRequester(play), size = 88.dp, back = Disc) { s.toggle() }
                Round(Icons.Default.SkipNext, "Next", size = 64.dp, back = Disc, enabled = s.has(1)) { s.step(1) }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Shade).padding(48.dp, 20.dp)) {
                if (s.live) Text("● LIVE", color = Color.White) else Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(time(s.at), color = Color.White)
                    // Focus this bar, then left / right to seek
                    Box(Modifier.weight(1f).padding(horizontal = 16.dp).onFocusChanged { f -> bar = f.isFocused }
                        .onKeyEvent {
                            val side = it.key == Key.DirectionLeft || it.key == Key.DirectionRight
                            if (side && it.type == KeyEventType.KeyDown && it.nativeKeyEvent.repeatCount == 0) skip(it.key)
                            side
                        }.focusable().padding(vertical = 8.dp)) {
                        LinearProgressIndicator({ s.progress }, Modifier.fillMaxWidth().height(if (bar) 10.dp else 5.dp), color = Purple)
                    }
                    Text(time(s.length), color = Color.White)
                }
            }
        }
        if (gear) PlayerSettings(s) { gear = false }
    }
}
