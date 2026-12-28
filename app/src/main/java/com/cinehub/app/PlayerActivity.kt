package com.cinehub.app
import android.os.Bundle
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
            // TV only: outline the selected control and let the arrows move between controls
            w.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    if (BuildConfig.FLAVOR == "tv") {
                        view.evaluateJavascript(assets.open("tv-focus.js").bufferedReader().use { it.readText() }, null)
                        view.requestFocus()
                    }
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
    override fun onStop() { super.onStop(); player?.pause(); web?.onPause() }
    override fun onStart() { super.onStart(); web?.onResume() }
    override fun onDestroy() { player?.release(); web?.destroy(); super.onDestroy() }
}
