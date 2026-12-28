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

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.gestures.*
import androidx.compose.material3.Slider
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.core.view.*

private val Shade = Color(0x66000000)
private val Modes = listOf(AspectRatioFrameLayout.RESIZE_MODE_FIT, AspectRatioFrameLayout.RESIZE_MODE_ZOOM, AspectRatioFrameLayout.RESIZE_MODE_FILL)

@Composable
fun AppPlayer(movie: Movie, player: ExoPlayer) {
    val s = session(movie, player)
    val activity = LocalContext.current as ComponentActivity
    val window = activity.window
    var shown by remember { mutableStateOf(true) }
    var touched by remember { mutableIntStateOf(0) }
    var locked by remember { mutableStateOf(false) }
    var gear by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var full by remember { mutableStateOf(true) }
    var mode by remember { mutableIntStateOf(0) }
    var pip by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val listener = Consumer<PictureInPictureModeChangedInfo> { pip = it.isInPictureInPictureMode }
        activity.addOnPictureInPictureModeChangedListener(listener)
        onDispose { activity.removeOnPictureInPictureModeChangedListener(listener) }
    }
    LaunchedEffect(full) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        if (full) bars.hide(WindowInsetsCompat.Type.systemBars()) else bars.show(WindowInsetsCompat.Type.systemBars())
    }
    LaunchedEffect(shown, touched, s.playing, gear) { if (shown && s.playing && !gear) { delay(5000); shown = false } }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView({ PlayerView(it).apply { this.player = player; useController = false } }, Modifier.fillMaxSize(),
            update = { it.resizeMode = Modes[mode] })
        // Tap: controls. Double tap: 5s. Swipe left side: brightness, right side: sound
        Box(Modifier.fillMaxSize()
            .pointerInput(locked) { detectTapGestures(onTap = { shown = !shown },
                onDoubleTap = { if (!locked) s.seek(if (it.x < size.width / 2) -5000 else 5000) }) }
            .pointerInput(locked) {
                var sum = 0f
                if (!locked) detectVerticalDragGestures { change, y ->
                    sum += y
                    if (kotlin.math.abs(sum) > 40) {
                        val up = sum < 0
                        if (change.position.x < size.width / 2) window.attributes = window.attributes.apply {
                            val now = if (screenBrightness < 0) 0.5f else screenBrightness
                            screenBrightness = (now + if (up) 0.07f else -0.07f).coerceIn(0.02f, 1f)
                        } else (activity.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager)
                            .adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, if (up) 1 else -1, android.media.AudioManager.FLAG_SHOW_UI)
                        sum = 0f
                    }
                }
            })
        if (s.error) Text("Couldn't play this stream. Try another.", Modifier.align(Alignment.BottomCenter).padding(110.dp), color = Color.White)
        if (pip || !shown) return@Box
        if (locked) {
            Round(Icons.Default.Lock, "Unlock", Modifier.align(Alignment.TopEnd).padding(16.dp), back = Disc) { locked = false }
            return@Box
        }
        Row(Modifier.fillMaxWidth().background(Shade).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Round(Icons.Default.ArrowBack, "Back") { activity.finish() }
            Text(s.title, Modifier.weight(1f).padding(horizontal = 8.dp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Speed(s)
            Round(Icons.Default.Cast, "Cast") { runCatching { activity.startActivity(Intent(android.provider.Settings.ACTION_CAST_SETTINGS)) } }
            Round(Icons.Default.Lock, "Lock") { locked = true }
            Round(Icons.Default.Settings, "Playback settings") { gear = true }
        }
        Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically) {
            Round(Icons.Default.SkipPrevious, "Previous", size = 56.dp, back = Disc, enabled = s.has(-1)) { s.step(-1); touched++ }
            Round(if (s.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause", size = 76.dp, back = Disc) { s.toggle(); touched++ }
            Round(Icons.Default.SkipNext, "Next", size = 56.dp, back = Disc, enabled = s.has(1)) { s.step(1); touched++ }
        }
        Column(Modifier.align(Alignment.BottomCenter).background(Shade).padding(16.dp, 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (s.live) "● LIVE" else time(s.at), color = Color.White)
                if (s.live) Spacer(Modifier.weight(1f)) else {
                    Slider(s.progress, { s.at = (it * s.length).toLong(); player.seekTo(s.at); touched++ },
                        Modifier.weight(1f).padding(horizontal = 12.dp),
                        colors = SliderDefaults.colors(thumbColor = Purple, activeTrackColor = Purple))
                    Text(time(s.length), color = Color.White)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Round(if (muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp, "Mute") { muted = !muted; player.volume = if (muted) 0f else 1f }
                Spacer(Modifier.weight(1f))
                Round(Icons.Default.AspectRatio, "Screen size") { mode = (mode + 1) % Modes.size; touched++ }
                Round(Icons.Default.PictureInPictureAlt, "Picture in picture") {
                    if (Build.VERSION.SDK_INT >= 26 && activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE))
                        activity.enterPictureInPictureMode(PictureInPictureParams.Builder().build())
                }
                Round(if (full) Icons.Default.FullscreenExit else Icons.Default.Fullscreen, "Fullscreen") { full = !full }
            }
        }
        if (gear) PlayerSettings(s) { gear = false }
    }
}
