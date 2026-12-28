package com.cinehub.app
import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import androidx.compose.material3.Slider
import android.os.*
import android.view.*
import android.webkit.*
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

private val isTv = BuildConfig.FLAVOR == "tv"

class PlayerActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val movie = Now.movie ?: return finish()
        val p = ExoPlayer.Builder(this).build()
        player = p
        setContent { MaterialTheme(darkColorScheme(primary = Gold)) { Screen(movie, p) } }
    }
    override fun onStop() { super.onStop(); player?.pause() }
    override fun onDestroy() { player?.release(); super.onDestroy() }
}

private fun time(ms: Long): String {
    val s = ms.coerceAtLeast(0) / 1000
    return "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
}

@Composable
private fun Pick(label: String, options: List<String>, pick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilledTonalButton({ open = true }) { Text("$label  ▾") }
        DropdownMenu(open, { open = false }) {
            options.forEachIndexed { i, o -> DropdownMenuItem({ Text(o) }, { open = false; pick(i) }) }
        }
    }
}

@Composable
private fun Screen(movie: Movie, player: ExoPlayer) {
    val audio = LocalAudio()
    var episode by remember { mutableStateOf(movie.episodes.firstOrNull()) }
    val sources = episode?.sources ?: movie.sources
    var choice by remember { mutableIntStateOf(Now.source) }
    val source = sources.getOrNull(choice) ?: sources.firstOrNull() ?: return
    val web = source.type == "iframe"
    var shown by remember { mutableStateOf(true) }
    var touched by remember { mutableIntStateOf(0) }
    var dim by remember { mutableFloatStateOf(0f) }
    var at by remember { mutableLongStateOf(0L) }
    var length by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(Tracks.EMPTY) }
    var lastEpisode by remember { mutableStateOf(episode) }
    val root = remember { FocusRequester() }
    val main = remember { FocusRequester() }
    fun seek(by: Long) { player.seekTo((player.currentPosition + by).coerceAtLeast(0)); touched++ }
    fun toggle() { if (player.isPlaying) player.pause() else player.play(); touched++ }

    LaunchedEffect(source) {
        val keep = if (episode == lastEpisode) player.currentPosition else 0L
        lastEpisode = episode
        error = false
        if (web) player.stop() else {
            val item = MediaItem.Builder().setUri(source.url)
            if (source.type == "m3u8") item.setMimeType(MimeTypes.APPLICATION_M3U8)
            player.setMediaItem(item.build(), keep)
            player.prepare()
            player.play()
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            at = player.currentPosition
            length = player.duration.coerceAtLeast(0)
            playing = player.playWhenReady
            tracks = player.currentTracks
            error = player.playerError != null
            delay(500)
        }
    }
    LaunchedEffect(shown, touched, playing) { if (shown && playing && !web) { delay(6000); shown = false } }
    LaunchedEffect(shown, web) { if (!web) { delay(100); runCatching { if (shown) main.requestFocus() else root.requestFocus() } } }
    BackHandler(isTv && shown && !web) { shown = false }

    Box(Modifier.fillMaxSize().background(Color.Black).focusRequester(root).onPreviewKeyEvent {
        touched++
        if (web || shown) false else {
            if (it.key == Key.Back) false else {
                if (it.type == KeyEventType.KeyUp) {
                    when (it.key) {
                        Key.DirectionLeft -> seek(-10000)
                        Key.DirectionRight -> seek(10000)
                        Key.MediaPlayPause -> toggle()
                    }
                    shown = true
                }
                true
            }
        }
    }.focusable()) {
        if (web) key(source.url) {
            AndroidView({ c -> CursorWeb(c, source.url) }, Modifier.fillMaxSize(), onRelease = { it.web.destroy() })
        } else {
            AndroidView({ c -> PlayerView(c).apply { this.player = player; useController = false; isFocusable = false } }, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim))
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { shown = !shown }, onDoubleTap = { seek(if (it.x < size.width / 2) -10000 else 10000) })
                }
                .pointerInput(Unit) {
                    var sum = 0f
                    detectVerticalDragGestures { change, y ->
                        if (change.position.x < size.width / 2) dim = (dim + y / size.height).coerceIn(0f, 0.85f)
                        else {
                            sum += y
                            if (kotlin.math.abs(sum) > 40) { audio(if (sum < 0) 1 else -1); sum = 0f }
                        }
                    }
                })
        }
        if (error && !web) Text("Couldn't play. Choose another language or player.", Modifier.align(Alignment.Center), color = Color.White)

        // Top bar: season, episode, language, quality
        AnimatedVisibility(shown || web, Modifier.align(Alignment.TopStart), enter = fadeIn(), exit = fadeOut()) {
            Row(Modifier.statusBarsPadding().padding(16.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                episode?.let { current ->
                    val seasons = movie.episodes.map { it.season }.distinct()
                    Pick("Season ${current.season}", seasons.map { "Season $it" }) { i ->
                        episode = movie.episodes.first { it.season == seasons[i] }
                    }
                    val list = movie.episodes.filter { it.season == current.season }
                    Pick("Episode ${current.number}", list.map { "Episode ${it.number}" }) { episode = list[it] }
                }
                Pick(source.name, sources.map { it.name }) { choice = it }
                if (!web) listOf(C.TRACK_TYPE_AUDIO to "Audio", C.TRACK_TYPE_VIDEO to "Quality").forEach { (type, label) ->
                    val found = tracks.groups.filter { it.type == type }.flatMap { g -> (0 until g.length).map { g to it } }
                    if (found.size > 1) Pick(label, found.map { (g, i) ->
                        val f = g.getTrackFormat(i)
                        if (type == C.TRACK_TYPE_VIDEO) "${f.height}p" else f.label ?: f.language ?: "Track ${i + 1}"
                    }) { n ->
                        val (g, i) = found[n]
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build()
                    }
                }
            }
        }
        AnimatedVisibility(shown && !web, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            Column(Modifier.background(Color.Black.copy(alpha = 0.6f)).navigationBarsPadding().padding(16.dp, 8.dp)) {
                if (isTv) LinearProgressIndicator({ if (length > 0) at.toFloat() / length else 0f }, Modifier.fillMaxWidth())
                else Slider(if (length > 0) at.toFloat() / length else 0f,
                    { at = (it * length).toLong(); player.seekTo(at); touched++ })
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button({ toggle() }, Modifier.focusRequester(main)) { Text(if (playing) "❚❚ Pause" else "▶ Play") }
                    TextButton({ seek(-10000) }) { Text("−10s") }
                    TextButton({ seek(10000) }) { Text("+10s") }
                    Text("${time(at)} / ${time(length)}", color = Color.White)
                    TextButton({ audio(-1) }) { Text("Vol −") }
                    TextButton({ audio(1) }) { Text("Vol +") }
                    TextButton({ dim = (dim + 0.15f).coerceAtMost(0.85f) }) { Text("Light −") }
                    TextButton({ dim = (dim - 0.15f).coerceAtLeast(0f) }) { Text("Light +") }
                }
            }
        }
    }
}

@Composable
private fun LocalAudio(): (Int) -> Unit {
    val manager = androidx.compose.ui.platform.LocalContext.current.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    return { manager.adjustStreamVolume(AudioManager.STREAM_MUSIC, it, AudioManager.FLAG_SHOW_UI) }
}

// Web player. On TV the remote moves a pointer so the page's own menus can be used
private class CursorWeb(c: Context, url: String) : FrameLayout(c) {
    val web = WebView(c)
    private val dot = View(c)
    private var px = 300f
    private var py = 200f
    init {
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.webViewClient = WebViewClient()
        web.webChromeClient = WebChromeClient()
        addView(web, LayoutParams(-1, -1))
        if (isTv) {
            dot.background = android.graphics.drawable.GradientDrawable().apply { shape = 1; setColor(0xCCFFB300.toInt()) }
            addView(dot, LayoutParams(28, 28))
            dot.x = px; dot.y = py
            isFocusable = true
            descendantFocusability = FOCUS_BLOCK_DESCENDANTS
            post { requestFocus() }
        }
        web.loadUrl(url)
    }
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val down = e.action == KeyEvent.ACTION_DOWN
        val step = 30f + e.repeatCount * 6
        if (!isTv) return super.dispatchKeyEvent(e)
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (down) px -= step
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) px += step
            KeyEvent.KEYCODE_DPAD_UP -> if (down) py -= step
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) py += step
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                val now = SystemClock.uptimeMillis()
                val action = if (down) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_UP
                if (e.repeatCount == 0) MotionEvent.obtain(now, now, action, px + 14, py + 14, 0).let { web.dispatchTouchEvent(it); it.recycle() }
                return true
            }
            else -> return super.dispatchKeyEvent(e)
        }
        px = px.coerceIn(0f, width - 28f)
        py = py.coerceIn(0f, height - 28f)
        dot.x = px; dot.y = py
        return true
    }
}
