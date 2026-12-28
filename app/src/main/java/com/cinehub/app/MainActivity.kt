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
fun Modifier.tv(zoom: Float = 1.07f, onClick: () -> Unit): Modifier {
    var on by remember { mutableStateOf(false) }
    val size = animateFloatAsState(if (on) zoom else 1f, label = "focus")
    return onFocusChanged { on = it.isFocused }.graphicsLayer { scaleX = size.value; scaleY = size.value }
        .border(2.dp, if (on) Gold else Color.Transparent, MaterialTheme.shapes.small)
        .clip(MaterialTheme.shapes.small).clickable(onClick = onClick)
}

@Composable
fun App() {
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<Movie?>(null) }
    val featured = remember { Feed("Suggestions", "") }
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
                    Slider(featured.items.take(10)) { picked = it }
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
    }
}

@Composable
fun Loader(feed: Feed) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(feed) { if (feed.items.isEmpty()) feed.more() }
    if (feed.status.startsWith("Loading")) Skeleton() else if (feed.status.isNotEmpty()) Text(feed.status, Modifier.padding(8.dp).tv { scope.launch { feed.more() } }.padding(8.dp))
}

@Composable
fun Poster(m: Movie, modifier: Modifier, open: () -> Unit) {
    Column(modifier.tv(onClick = open)) {
        AsyncImage(m.poster, m.title, Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(Panel),
            contentScale = ContentScale.Crop)
        Text(m.title, Modifier.padding(6.dp), maxLines = 1, style = MaterialTheme.typography.bodyMedium)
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
    BackHandler(onBack = close)
    AlertDialog(onDismissRequest = close, containerColor = Panel,
        title = { Text(m.title) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text(m.info, color = Gold) }
                val series = m.episodes.isNotEmpty()
                items(if (series) 1 else m.sources.size) { i ->
                    Button({
                        Now.movie = m
                        Now.source = i
                        context.startActivity(Intent(context, PlayerActivity::class.java))
                    }, Modifier.fillMaxWidth()) { Text(if (series) "Play series" else "Play: ${m.sources[i].name}") }
                }
                item { Text(m.about) }
            }
        },
        confirmButton = { TextButton(close, Modifier.focusRequester(first)) { Text("Close") } })
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}

@Composable
fun Slider(list: List<Movie>, open: (Movie) -> Unit) {
    if (list.isEmpty()) return
    var index by remember { mutableIntStateOf(0) }
    var held by remember { mutableStateOf(false) }
    fun step(by: Int) { index = (index + by + list.size) % list.size }
    LaunchedEffect(list.size, held, index) { if (!held) { delay(5000); step(1) } }
    val current = list[index % list.size]
    Box(Modifier.fillMaxWidth().padding(16.dp, 8.dp).height(260.dp)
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
        .tv(1.01f) { open(current) }) {
        Crossfade(current, label = "slide") { m ->
            Box(Modifier.fillMaxSize()) {
                AsyncImage(m.poster, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.45f)
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Ink, Color.Transparent))))
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Bottom) {
                    AsyncImage(m.poster, m.title, Modifier.fillMaxHeight().aspectRatio(2f / 3f), contentScale = ContentScale.Crop)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(m.title, style = MaterialTheme.typography.headlineMedium, maxLines = 2)
                        Text(m.info, color = Gold, maxLines = 2)
                        Text(m.about, maxLines = 3)
                    }
                }
            }
        }
        Text("${index % list.size + 1} / ${list.size}", Modifier.align(Alignment.TopEnd).padding(12.dp), color = Gold)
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
