package app.radioreplay

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import app.radioreplay.ui.ProgressBar
import app.radioreplay.ui.formatTime
import app.radioreplay.ui.glowEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import app.radioreplay.data.Playable
import app.radioreplay.ui.ButtonLabel
import app.radioreplay.ui.Glyph
import app.radioreplay.ui.LiveDot
import app.radioreplay.ui.Mouja
import app.radioreplay.ui.MoujaIcon
import app.radioreplay.ui.MoujaTheme
import app.radioreplay.ui.PillButton
import app.radioreplay.ui.StationLogo
import kotlinx.coroutines.delay

/**
 * Full-screen YouTube player inside Mouja.
 *
 * Loads YouTube's official embed page in a WebView, then puts the <video> element into
 * fullscreen. In fullscreen, Android's WebView hands the video to a dedicated video surface,
 * which is the only way this TV (Realtek decoder) shows the picture: inline web video plays
 * sound but stays black. Mouja's own controls sit on top.
 */
class VideoActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private lateinit var videoLayer: FrameLayout
    private var customView: View? = null
    private val main = Handler(Looper.getMainLooper())

    // Observed by the Compose overlay.
    private var playing by mutableStateOf(false)
    private var error by mutableStateOf<String?>(null)
    private var poke by mutableIntStateOf(0)
    private var controlsVisible by mutableStateOf(true)

    // Time in the video, in seconds (reported by the page twice a second).
    private var position by mutableFloatStateOf(0f)
    private var duration by mutableFloatStateOf(0f) // 0 for lives
    private var liveStart by mutableFloatStateOf(0f) // how far back a live can be rewound
    private var liveEnd by mutableFloatStateOf(0f)
    private var pendingTarget by mutableStateOf<Float?>(null) // where repeated presses are taking us
    private var seekFocused = false
    private var ignoreTimeUntil = 0L

    /** The part of the video you can move in, or null when it can't be moved (yet). */
    private fun seekRange(): Pair<Float, Float>? {
        val (lo, hi) = if (duration > 0f) 0f to duration else liveStart to liveEnd
        return if (hi - lo > 5f) lo to hi else null
    }

    /** Move by [seconds]; presses add up and the jump happens once you pause pressing. */
    private fun nudge(seconds: Float) {
        val (lo, hi) = seekRange() ?: return
        val base = pendingTarget ?: position
        pendingTarget = (base + seconds).coerceIn(lo, (hi - 1f).coerceAtLeast(lo))
        main.removeCallbacks(commitSeek)
        main.postDelayed(commitSeek, 500)
    }

    private val commitSeek = Runnable {
        val t = pendingTarget ?: return@Runnable
        webView.evaluateJavascript(
            "(function(){var p=document.getElementById('movie_player');" +
                "if(p&&p.seekTo){p.seekTo($t,true);}else{var v=document.querySelector('video');if(v)v.currentTime=$t;}})()",
            null,
        )
        position = t
        pendingTarget = null
        ignoreTimeUntil = SystemClock.uptimeMillis() + 1500
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val p = playableFrom(intent)

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        webView = WebView(this).apply {
            isFocusable = false
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            // Give the video renderer priority so it is not starved (less stutter).
            if (android.os.Build.VERSION.SDK_INT >= 26) setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    view.evaluateJavascript(HOOKS, null)
                    // A real tap gives the page the "user gesture" fullscreen needs.
                    main.postDelayed({ tapCenter() }, 2500)
                    main.postDelayed({ if (customView == null) tapCenter() }, 6000)
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    android.util.Log.i("MoujaVideo", "fullscreen video view shown: ${view.javaClass.simpleName}")
                    customView = view
                    videoLayer.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                    videoLayer.visibility = View.VISIBLE
                }
                override fun onHideCustomView() {
                    customView?.let { videoLayer.removeView(it) }
                    customView = null
                    videoLayer.visibility = View.GONE
                }
            }
            addJavascriptInterface(Bridge(), "Mouja")
        }
        videoLayer = FrameLayout(this).apply { visibility = View.GONE; setBackgroundColor(Color.BLACK) }
        val overlay = ComposeView(this).apply { setContent { MoujaTheme { Overlay(p) } } }

        root.addView(webView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(videoLayer, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(overlay, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)

        val url = p.videoId?.let { "https://www.youtube.com/embed/$it?autoplay=1&playsinline=0&rel=0&modestbranding=1&iv_load_policy=3" }
            ?: "https://www.youtube.com/embed/live_stream?channel=${p.channel.channelId}&autoplay=1&rel=0"
        // YouTube requires a referrer for embedded playback.
        webView.loadUrl(url, mapOf("Referer" to "https://mouja.app/"))
    }

    private fun tapCenter() {
        if (isFinishing) return
        android.util.Log.i("MoujaVideo", "tap to enter fullscreen (custom view present: ${customView != null})")
        val x = webView.width / 2f
        val y = webView.height / 2f
        val t = SystemClock.uptimeMillis()
        webView.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0))
        webView.dispatchTouchEvent(MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, x, y, 0))
    }

    fun togglePlay() {
        webView.evaluateJavascript("(function(){var v=document.querySelector('video');if(v){v.paused?v.play():v.pause();}})()", null)
        poke++
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        // Holding the key goes faster: 10 s, then 30 s, then 1 min per step.
        val step = when {
            event.repeatCount < 4 -> 10f
            event.repeatCount < 12 -> 30f
            else -> 60f
        }
        when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { if (down) togglePlay(); return true }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { if (down) { nudge(30f); poke++ }; return true }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { if (down) { nudge(-30f); poke++ }; return true }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT ->
                // Left/right move in time when the controls are hidden or the time bar is selected.
                if (seekRange() != null && (!controlsVisible || seekFocused)) {
                    if (down) {
                        nudge(if (event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) step else -step)
                        poke++
                    }
                    return true
                }
        }
        if (down) poke++
        return super.dispatchKeyEvent(event)
    }

    override fun onPause() {
        super.onPause()
        webView.evaluateJavascript("(function(){var v=document.querySelector('video');if(v)v.pause();})()", null)
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        // Free the web page's memory as soon as the video is closed.
        webView.loadUrl("about:blank")
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.removeAllViews()
        webView.destroy()
        super.onDestroy()
    }

    private inner class Bridge {
        @JavascriptInterface fun onState(state: Int) {
            main.post {
                if (playing != (state == 1)) android.util.Log.i("MoujaVideo", "video state=$state (1=playing, 2=paused, 0=no video yet)")
                playing = state == 1
            }
        }
        @JavascriptInterface fun onTime(current: Double, total: Double, seekStart: Double, seekEnd: Double) {
            main.post {
                if (SystemClock.uptimeMillis() > ignoreTimeUntil) position = current.toFloat()
                duration = total.toFloat()
                liveStart = seekStart.toFloat()
                liveEnd = seekEnd.toFloat()
            }
        }
        @JavascriptInterface fun onQuality(level: String) {
            android.util.Log.i("MoujaVideo", "quality set to $level")
        }
        @JavascriptInterface fun onError(message: String) {
            main.post { error = if (message.isBlank()) "La vidéo ne peut pas être lue ici." else "YouTube : ${message.trim().take(120)}" }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Overlay(p: Playable) {
        val visible = controlsVisible
        val focus = remember { FocusRequester() }
        val seekFocus = remember { FocusRequester() }
        val canSeek = seekRange() != null
        LaunchedEffect(poke) { controlsVisible = true; delay(5_000); if (error == null) controlsVisible = false }
        LaunchedEffect(visible, error, canSeek) {
            if (visible || error != null) {
                delay(100)
                runCatching { if (canSeek && error == null) seekFocus.requestFocus() else focus.requestFocus() }
            }
        }
        DisposableEffect(Unit) { onDispose { seekFocused = false } }

        AnimatedVisibility(visible || error != null, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.8f), androidx.compose.ui.graphics.Color.Transparent)))
                        .padding(horizontal = 36.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StationLogo(p.channel.name, p.channel.logo, 40.dp, lightLogo = p.channel.lightLogo)
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(p.channel.name, style = Mouja.Title.copy(fontSize = 18.sp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (p.isLive) { LiveDot(7.dp); Text("  EN DIRECT · ", style = Mouja.Kicker.copy(color = Mouja.LiveRed)) }
                            Text(p.title.orEmpty(), style = Mouja.Meta.copy(fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Text("via YouTube", style = Mouja.Meta)
                }
                Column(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.85f))))
                        .padding(horizontal = 36.dp, vertical = 24.dp),
                ) {
                    error?.let { Text(it, style = Mouja.BodyStrong.copy(color = Mouja.LiveRed), modifier = Modifier.padding(bottom = 12.dp)) }
                    if (error == null) seekRange()?.let { (lo, hi) -> TimeBar(lo, hi, p.isLive, seekFocus) }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (error == null) {
                            PillButton(onClick = { togglePlay() }, primary = true, modifier = Modifier.focusRequester(focus)) {
                                Glyph(if (playing) MoujaIcon.PAUSE else MoujaIcon.PLAY, 18.dp)
                                ButtonLabel(if (playing) "Pause" else "Lecture")
                            }
                        }
                        PillButton(
                            onClick = { openInYouTube(this@VideoActivity, p) },
                            primary = error != null,
                            modifier = if (error != null) Modifier.focusRequester(focus) else Modifier,
                        ) { Glyph(MoujaIcon.ARROW, 16.dp); ButtonLabel("Ouvrir dans YouTube") }
                        Text("Retour pour revenir", style = Mouja.Meta)
                    }
                }
            }
        }
    }

    /** Gold time bar: selected by default; left/right move in the video, OK pauses. */
    @androidx.compose.runtime.Composable
    private fun TimeBar(lo: Float, hi: Float, live: Boolean, seekFocus: FocusRequester) {
        var focused by remember { mutableStateOf(false) }
        val pending = pendingTarget
        val shown = pending ?: position
        val fraction = if (hi > lo) ((shown - lo) / (hi - lo)).coerceIn(0f, 1f) else 0f
        val timeStyle = Mouja.BodyStrong.copy(fontSize = 15.sp, color = if (pending != null) Mouja.GoldLight else Mouja.Cream)
        Column(
            Modifier.fillMaxWidth().padding(bottom = 18.dp)
                .focusRequester(seekFocus)
                .onFocusChanged { focused = it.isFocused; seekFocused = it.isFocused }
                .onKeyEvent {
                    if (it.type == KeyEventType.KeyDown && (it.key == Key.DirectionCenter || it.key == Key.Enter)) { togglePlay(); true } else false
                }
                .focusable(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val left = if (live) {
                    val behind = hi - shown
                    if (behind < 15f) "EN DIRECT" else "−" + formatTime((behind * 1000).toLong())
                } else formatTime(((shown - lo) * 1000).toLong())
                Text(left, style = timeStyle, modifier = Modifier.width(92.dp))
                BoxWithConstraints(Modifier.weight(1f).height(20.dp), contentAlignment = Alignment.CenterStart) {
                    ProgressBar(fraction, height = if (focused) 6.dp else 4.dp)
                    if (focused) {
                        Box(
                            Modifier.offset(x = maxWidth * fraction - 9.dp).size(18.dp).glowEdge(9.dp)
                                .clip(CircleShape).background(Mouja.GoldLight)
                        )
                    }
                }
                Text(
                    if (live) "Direct" else formatTime(((hi - lo) * 1000).toLong()),
                    style = Mouja.Meta.copy(fontSize = 14.sp),
                    modifier = Modifier.padding(start = 14.dp),
                )
            }
            if (focused) {
                Text(
                    "Gauche / droite : reculer ou avancer · maintenez pour aller plus vite · OK : pause",
                    style = Mouja.Meta.copy(fontSize = 12.sp), modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }

    companion object {
        // Injected into YouTube's embed page: the next tap puts the <video> itself in fullscreen,
        // and the page reports play state and YouTube error messages back to the app.
        private val HOOKS = """
            (function(){
              if (window.__mouja) return; window.__mouja = 1;
              document.addEventListener('click', function(e){
                var v = document.querySelector('video');
                if (v && !document.fullscreenElement) {
                  e.stopPropagation(); e.preventDefault();
                  var go = v.requestFullscreen || v.webkitRequestFullscreen || v.webkitEnterFullscreen;
                  if (go) go.call(v);
                  v.play();
                }
              }, true);
              // Best picture: YouTube picks quality from the player's size in CSS pixels, which
              // on a TV WebView is small, so ask for the highest level up to 1080p ourselves.
              var ORDER = ['hd1080','hd720','large','medium','small','tiny'];
              try { localStorage.setItem('yt-player-quality', JSON.stringify({data:'hd1080', expiration: Date.now()+31536000000, creation: Date.now()})); } catch(e) {}
              function best(){
                var p = document.getElementById('movie_player');
                if (!p || !p.getAvailableQualityLevels) return;
                var levels = p.getAvailableQualityLevels() || [];
                var want = null;
                for (var i = 0; i < ORDER.length && !want; i++) if (levels.indexOf(ORDER[i]) >= 0) want = ORDER[i];
                if (want && p.getPlaybackQuality && p.getPlaybackQuality() !== want) {
                  if (p.setPlaybackQualityRange) p.setPlaybackQualityRange(want, want);
                  if (p.setPlaybackQuality) p.setPlaybackQuality(want);
                  Mouja.onQuality(want);
                }
              }
              setInterval(function(){
                best();
                var v = document.querySelector('video');
                Mouja.onState(v ? (v.paused ? 2 : 1) : 0);
                if (v) {
                  var s = v.seekable, ss = 0, se = 0;
                  if (s && s.length) { ss = s.start(0); se = s.end(s.length - 1); }
                  Mouja.onTime(v.currentTime || 0, isFinite(v.duration) ? v.duration : 0, ss, se);
                }
                var err = document.querySelector('.ytp-error');
                if (err && err.offsetParent) Mouja.onError(err.innerText || '');
              }, 500);
            })();
        """.trimIndent()

        private const val EXTRA_NAME = "name"
        private const val EXTRA_CHANNEL = "channel"
        private const val EXTRA_LOGO = "logo"
        private const val EXTRA_LIGHT = "light"
        private const val EXTRA_VIDEO = "video"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_LIVE = "live"

        fun start(context: Context, p: Playable) {
            context.startActivity(
                Intent(context, VideoActivity::class.java)
                    .putExtra(EXTRA_NAME, p.channel.name).putExtra(EXTRA_CHANNEL, p.channel.channelId)
                    .putExtra(EXTRA_LOGO, p.channel.logo).putExtra(EXTRA_LIGHT, p.channel.lightLogo)
                    .putExtra(EXTRA_VIDEO, p.videoId).putExtra(EXTRA_TITLE, p.title).putExtra(EXTRA_LIVE, p.isLive)
            )
        }

        private fun playableFrom(i: Intent) = Playable(
            channel = app.radioreplay.data.VideoChannel(
                i.getStringExtra(EXTRA_NAME).orEmpty(), i.getStringExtra(EXTRA_CHANNEL).orEmpty(),
                i.getStringExtra(EXTRA_LOGO).orEmpty(), i.getBooleanExtra(EXTRA_LIGHT, false),
            ),
            videoId = i.getStringExtra(EXTRA_VIDEO),
            title = i.getStringExtra(EXTRA_TITLE),
            isLive = i.getBooleanExtra(EXTRA_LIVE, false),
        )

        fun openInYouTube(context: Context, p: Playable) {
            val url = p.videoId?.let { "https://www.youtube.com/watch?v=$it" } ?: "https://www.youtube.com/channel/${p.channel.channelId}/live"
            val uri = Uri.parse(url)
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.youtube.tv"))
            } catch (_: ActivityNotFoundException) {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
            }
        }
    }
}
