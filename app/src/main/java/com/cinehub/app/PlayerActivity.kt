package com.cinehub.app
import android.os.Bundle
import android.view.WindowManager
import android.webkit.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.*
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer

class PlayerActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    private var web: WebView? = null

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
            w.webViewClient = WebViewClient()
            w.webChromeClient = WebChromeClient()
            setContentView(w)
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
