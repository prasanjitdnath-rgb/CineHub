package com.cinehub.app
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.addCallback
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.webkit.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.*
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer

class PlayerActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    private var web: WebView? = null
    private var video: View? = null

    private fun fullScreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && web != null) fullScreen()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val movie = Now.movie ?: return finish()
        val all = movie.episodes.firstOrNull()?.sources ?: movie.sources
        val source = all.getOrNull(Now.source) ?: return finish()
        val iframeOnly = source.type == "iframe" &&
            movie.episodes.none { e -> e.sources.any { it.type != "iframe" } }
        if (iframeOnly) {
            val w = WebView(this)
            web = w
            w.settings.javaScriptEnabled = true
            w.settings.domStorageEnabled = true
            w.settings.mediaPlaybackRequiresUserGesture = false
            w.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    view.evaluateJavascript(assets.open("player.js").bufferedReader().use { it.readText() }, null)
                    view.requestFocus()
                }
            }
            var done: WebChromeClient.CustomViewCallback? = null
            val exit = onBackPressedDispatcher.addCallback(this, false) { done?.onCustomViewHidden() }
            // Lets the page's own full screen button work
            w.webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                    (window.decorView as ViewGroup).addView(view, ViewGroup.LayoutParams(-1, -1))
                    video = view
                    done = callback
                    exit.isEnabled = true
                    fullScreen()
                }
                override fun onHideCustomView() {
                    video?.let { (window.decorView as ViewGroup).removeView(it) }
                    video = null
                    exit.isEnabled = false
                }
            }
            setContentView(w)
            fullScreen()
            w.loadUrl(source.url)
        } else {
            val p = ExoPlayer.Builder(this).setLoadControl(
                DefaultLoadControl.Builder().setBufferDurationsMs(15000, 50000, 1000, 2000).build()).build()
            player = p
            setContent { MaterialTheme(darkColorScheme(primary = Gold)) { AppPlayer(movie, p) } }
        }
    }
    private var menu = false
    private var lastSide = 0
    private var lastTime = 0L

    // TV remote for the web player. OK: play/pause, left/right: seek, up/down: choose season, episode, language
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val w = web
        val key = event.keyCode
        val ok = key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER
        val side = if (key == KeyEvent.KEYCODE_DPAD_LEFT) -1 else if (key == KeyEvent.KEYCODE_DPAD_RIGHT) 1 else 0
        val vertical = if (key == KeyEvent.KEYCODE_DPAD_UP) -1 else if (key == KeyEvent.KEYCODE_DPAD_DOWN) 1 else 0
        val play = key == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        val leave = menu && key == KeyEvent.KEYCODE_BACK
        if (w == null || BuildConfig.FLAVOR != "tv" || !(ok || play || leave || side != 0 || vertical != 0))
            return super.dispatchKeyEvent(event)
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return true
        fun js(code: String) = w.evaluateJavascript(code, null)
        when {
            leave -> { menu = false; js("tvClear()") }
            play || (ok && !menu) -> js("tvCmd('toggle')")
            ok -> w.evaluateJavascript("tvAt()") { tap(w, it) }
            menu -> js("tvMove($side,$vertical)")
            vertical != 0 -> { menu = true; js("tvMove(0,0)") }
            else -> {
                val now = SystemClock.uptimeMillis()
                val double = side == lastSide && now - lastTime < 400
                js("tvCmd('seek','${if (side < 0) "-" else "+"}${if (double) 295 else 5}')")
                lastSide = if (double) 0 else side
                lastTime = now
            }
        }
        return true
    }

    // A real touch, so the page's own menus react as they do on a phone
    private fun tap(w: WebView, result: String) {
        val p = result.trim('"').split(',').mapNotNull { it.toFloatOrNull() }
        if (p.size < 3) return
        val scale = w.width / p[2]
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val touch = MotionEvent.obtain(now, now, action, p[0] * scale, p[1] * scale, 0)
            w.dispatchTouchEvent(touch)
            touch.recycle()
        }
    }
    override fun onStop() { super.onStop(); player?.pause(); web?.onPause() }
    override fun onStart() { super.onStart(); web?.onResume() }
    override fun onDestroy() { player?.release(); web?.destroy(); super.onDestroy() }
}
