package com.cinehub.app
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*
import coil.Coil
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.ImageLoader
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput

val Gold = Color(0xFFFFB300)
val Ink = Color(0xFF0E0B1F)
val Panel = Color(0xFF221D3A)
private val menu = listOf("Home" to "", "Bollywood" to "bollywood", "Hollywood" to "hollywood", "Web series" to "serials", "Live TV" to "live")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Config.cacheDir = filesDir
        // Keep posters on the device even if the server sends no cache headers
        Coil.setImageLoader(ImageLoader.Builder(this).respectCacheHeaders(false).crossfade(true).build())
        setContent {
            MaterialTheme(darkColorScheme(primary = Gold, background = Ink, surface = Ink)) {
                Surface(Modifier.fillMaxSize()) { App() }
            }
        }
    }
}

// Highlight for both remote focus and touch
@Composable
fun Modifier.tv(zoom: Float = 1.03f, onClick: () -> Unit): Modifier {
    var on by remember { mutableStateOf(false) }
    val size = animateFloatAsState(if (on) zoom else 1f, tween(120), label = "focus")
    return onFocusChanged { on = it.isFocused }
        .clickable(interactionSource = null, indication = null, onClick = onClick)
        .graphicsLayer { scaleX = size.value; scaleY = size.value }
        .border(2.dp, if (on) Gold else Color.Transparent, MaterialTheme.shapes.small)
        .clip(MaterialTheme.shapes.small)
}

@Composable
fun App() {
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<Movie?>(null) }
    val featured = remember { Feed("Suggestions", "") }
    var splash by remember { mutableStateOf(true) }
    // Stay on the logo until Home has content, for 5 seconds at most
    LaunchedEffect(Unit) {
        delay(1500)
        withTimeoutOrNull(3500) { snapshotFlow { featured.status }.first { !it.startsWith("Loading") } }
        splash = false
    }
    val feeds = remember(tab, query) {
        (if (tab == 0) menu.subList(1, 4) else listOf(menu[tab])).map { Feed(it.first, it.second, query) }
    }
    Box(Modifier.fillMaxSize().systemBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                item { key(tab) { SearchBox { query = it } } }
                items(menu.size) { i ->
                    Text(menu[i].first, Modifier.tv { tab = i; query = "" }.padding(12.dp, 8.dp),
                        color = if (i == tab) Gold else Color.White,
                        fontWeight = if (i == tab) FontWeight.Bold else FontWeight.Normal)
                }
            }
            if (tab == 4) LiveTv(query)
            else if (tab == 0) LazyColumn(Modifier.enter(tab), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (query.isEmpty()) item {
                    Loader(featured)
                    HeroBanner(featured.items.take(10)) { picked = it }
                }
                items(feeds) { feed ->
                    Text(feed.label, Modifier.padding(16.dp, 8.dp), style = MaterialTheme.typography.titleLarge)
                    Loader(feed)
                    key(feed) {
                        LazyRow(contentPadding = PaddingValues(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(feed.items) { m -> Poster(m, Modifier.width(140.dp)) { picked = m } }
                        }
                    }
                }
            } else {
                val feed = feeds[0]
                key(feed) {
                    val state = rememberLazyGridState()
                    LaunchedEffect(feed) {
                        feed.more()
                        snapshotFlow { (state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) to feed.items.size }
                            .collect { (last, size) -> if (size > 0 && last >= size - 6) feed.more() }
                    }
                    LazyVerticalGrid(GridCells.Adaptive(130.dp), modifier = Modifier.enter(tab), state = state, contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(feed.items) { m -> Poster(m, Modifier.fillMaxWidth()) { picked = m } }
                        item(span = { GridItemSpan(maxLineSpan) }) { Loader(feed) }
                    }
                }
            }
        }
        picked?.let { m -> Details(m) { picked = null } }
        AnimatedVisibility(splash, exit = fadeOut()) { Splash() }
    }
}

@Composable
fun Loader(feed: Feed) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(feed) { if (feed.items.isEmpty()) feed.more() }
    if (feed.status.startsWith("Loading")) Skeleton() else if (feed.status.isNotEmpty()) Text(feed.status, Modifier.padding(8.dp).tv { scope.launch { feed.more() } }.padding(8.dp))
}

@Composable
fun Badge(text: String, modifier: Modifier) {
    Text(text, modifier.background(Color(0xE6000000), RoundedCornerShape(8.dp)).padding(10.dp, 3.dp),
        color = Gold, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
}

@Composable
fun Poster(m: Movie, modifier: Modifier, open: () -> Unit) {
    Box(modifier.tv(onClick = open).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).background(Panel)) {
        AsyncImage(m.poster, m.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (m.badge.isNotBlank()) Badge(m.badge, Modifier.align(Alignment.TopEnd).padding(6.dp))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color(0x99000000)).padding(8.dp, 5.dp)) {
            Text(m.title, color = Color.White, maxLines = 1, style = MaterialTheme.typography.titleSmall)
            val context = LocalContext.current
            val rating by produceState(m.rating, m) { if (value.isEmpty()) value = Ratings.get(context, m) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(m.year, color = Color.White, style = MaterialTheme.typography.bodySmall)
                if (rating.isNotEmpty()) Text("⭐ $rating", color = Color.White, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun SearchBox(search: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    Row(Modifier.animateContentSize().background(Panel, MaterialTheme.shapes.small), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (open) Icons.Default.Close else Icons.Default.Search, if (open) "Close search" else "Search",
            Modifier.tv { if (open) { text = ""; search("") }; open = !open }.padding(8.dp), tint = Gold)
        if (open) {
            BasicTextField(text, { text = it },
                Modifier.width(220.dp).padding(8.dp).focusRequester(focus).onPreviewKeyEvent {
                    if (it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown) manager.moveFocus(FocusDirection.Down) else false
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                cursorBrush = SolidColor(Gold),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search(text.trim()); keyboard?.hide() }))
            LaunchedEffect(Unit) { focus.requestFocus() }
        }
    }
}

@Composable
fun Details(m: Movie, close: () -> Unit) {
    val context = LocalContext.current
    val first = remember { FocusRequester() }
    val wide = LocalConfiguration.current.screenWidthDp > 600
    val focused = LocalWindowInfo.current.isWindowFocused
    val saved = remember(focused) { context.getSharedPreferences("resume", 0) }
    val series = m.episodes.isNotEmpty()
    val play: @Composable (Int, Modifier) -> Unit = { i, width ->
        val resume = if (series) saved.contains("e" + m.title) else m.sources[i].type != "iframe" && saved.contains(resumeKey(m, null))
        val word = if (resume) "Resume" else "Play"
        FocusButton("▶  $word" + if (series) " series" else " · ${m.sources[i].name}",
            width.then(if (i == 0) Modifier.focusRequester(first) else Modifier)) {
            Now.movie = m
            Now.source = i
            context.startActivity(Intent(context, PlayerActivity::class.java))
        }
    }
    val count = if (series) 1 else m.sources.size
    val poster: @Composable (Modifier) -> Unit = { size ->
        Box(size) {
            AsyncImage(m.poster, m.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (wide && m.badge.isNotBlank()) Badge(m.badge, Modifier.align(Alignment.TopEnd).padding(8.dp))
        }
    }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Ink)) {
            if (wide) Row(Modifier.fillMaxSize().padding(40.dp, 28.dp), horizontalArrangement = Arrangement.spacedBy(32.dp),
                verticalAlignment = Alignment.CenterVertically) {
                poster(Modifier.fillMaxHeight().aspectRatio(2f / 3f, true).clip(RoundedCornerShape(16.dp)))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(m.title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                    Text(m.info, color = Color(0xFFB9B5CC))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(4.dp)) {
                        items(count) { play(it, Modifier) }
                    }
                    Text(m.about)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(m.chips) { Text(it, Modifier.background(Panel, RoundedCornerShape(6.dp)).padding(10.dp, 4.dp)) }
                    }
                    Text("Press BACK to exit", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                }
            } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Box {
                    poster(Modifier.fillMaxWidth().aspectRatio(0.8f))
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.7f to Color.Transparent, 1f to Ink)))
                }
                Column(Modifier.padding(20.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(m.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(m.info, color = Gold, style = MaterialTheme.typography.bodySmall)
                    repeat(count) { play(it, Modifier.fillMaxWidth()) }
                    Text(m.about, color = Color(0xFFCFCBE0))
                }
            }
            FocusButton("✕", Modifier.align(Alignment.TopEnd).padding(16.dp), close)
        }
    }
    LaunchedEffect(Unit) { delay(150); runCatching { first.requestFocus() } }
}

@Composable
fun Splash() {
    val move = rememberInfiniteTransition(label = "splash")
    val pulse by move.animateFloat(0.9f, 1.08f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse")
    val turn by move.animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "turn")
    Box(Modifier.fillMaxSize().background(Ink).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            AsyncImage(R.drawable.icon, "CineHub", Modifier.size(120.dp).graphicsLayer { scaleX = pulse; scaleY = pulse })
            Text("CineHub", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            androidx.compose.foundation.Canvas(Modifier.size(36.dp).graphicsLayer { rotationZ = turn }) {
                drawArc(Gold, 0f, 270f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx()))
            }
        }
    }
}

@Composable
fun Modifier.enter(id: Any): Modifier {
    val a = remember(id) { Animatable(0f) }
    LaunchedEffect(id) { a.animateTo(1f, tween(450)) }
    return graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 60f }
}

@Composable
fun Skeleton() {
    val glow by rememberInfiniteTransition(label = "load").animateFloat(0.25f, 0.9f,
        infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "glow")
    Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp).graphicsLayer { alpha = glow },
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(6) { Box(Modifier.weight(1f).aspectRatio(2f / 3f).background(Panel, MaterialTheme.shapes.small)) }
    }
}

@Composable
fun HeroBanner(list: List<Movie>, open: (Movie) -> Unit) {
    if (list.isEmpty()) return
    var index by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }
    fun step(by: Int) { index = (index + by + list.size) % list.size }
    LaunchedEffect(list.size, held, index) { if (!held) { delay(5000); step(1) } }
    val current = list[index % list.size]
    val screen = LocalConfiguration.current
    val wide = screen.screenWidthDp > 600
    Box(Modifier.fillMaxWidth().height((screen.screenHeightDp * 0.62f).dp.coerceIn(300.dp, 460.dp))
        .onFocusChanged { held = it.isFocused }
        .onPreviewKeyEvent {
            val by = if (it.key == Key.DirectionRight) 1 else if (it.key == Key.DirectionLeft) -1 else 0
            if (by != 0 && it.type == KeyEventType.KeyDown) step(by)
            by != 0
        }
        .pointerInput(list.size) {
            var drag = 0f
            detectHorizontalDragGestures(onDragStart = { drag = 0f }, onDragEnd = { step(if (drag < 0) 1 else -1) }) { _, x -> drag += x }
        }
        .tv(1f) { open(current) }) {
        Crossfade(current, label = "slide") { m ->
            Box(Modifier.fillMaxSize()) {
                AsyncImage(m.poster, m.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                    alignment = BiasAlignment(0f, -0.4f))
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Ink.copy(alpha = 0.95f), Color.Transparent))))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Ink))))
                if (wide) AsyncImage(m.poster, null, Modifier.align(Alignment.CenterEnd).padding(end = 48.dp, top = 16.dp, bottom = 16.dp)
                    .fillMaxHeight().aspectRatio(2f / 3f).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop)
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth(if (wide) 0.55f else 1f).padding(24.dp, 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(m.title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, maxLines = 2)
                    Text(m.info, color = Gold, maxLines = 2)
                    Text(m.about, maxLines = 3)
                    Text("▶  Watch now", Modifier.background(Gold, MaterialTheme.shapes.small).padding(18.dp, 9.dp),
                        color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
