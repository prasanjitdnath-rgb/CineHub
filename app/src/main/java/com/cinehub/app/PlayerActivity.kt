package com.cinehub.app
import android.os.Bundle
import android.view.WindowManager
import android.webkit.*
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

class PlayerActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    private var web: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val url = intent.getStringExtra("url") ?: return finish()
        if (intent.getStringExtra("type") == "m3u8") {
            val p = ExoPlayer.Builder(this).build()
            player = p
            setContentView(PlayerView(this).also { it.player = p; it.requestFocus() })
            p.addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    Toast.makeText(this@PlayerActivity, "Couldn't play. Try another player.", Toast.LENGTH_LONG).show()
                }
            })
            p.setMediaItem(MediaItem.Builder().setUri(url).setMimeType(MimeTypes.APPLICATION_M3U8).build())
            p.prepare()
            p.play()
        } else {
            val w = WebView(this)
            web = w
            w.settings.javaScriptEnabled = true
            w.settings.domStorageEnabled = true
            w.settings.mediaPlaybackRequiresUserGesture = false
            w.webViewClient = WebViewClient()
            w.webChromeClient = WebChromeClient()
            setContentView(w)
            w.loadUrl(url)
        }
    }
    override fun onStop() { super.onStop(); player?.pause(); web?.onPause() }
    override fun onStart() { super.onStart(); web?.onResume() }
    override fun onDestroy() { player?.release(); web?.destroy(); super.onDestroy() }
}
