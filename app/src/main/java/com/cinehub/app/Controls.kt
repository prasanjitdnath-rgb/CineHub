package com.cinehub.app
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.*

val Purple = Color(0xFF825CF6)
val Disc = Color(0xCC17122E)

@Composable
fun Round(icon: ImageVector, label: String, modifier: Modifier = Modifier, size: Dp = 40.dp,
          back: Color = Color.Transparent, enabled: Boolean = true, onClick: () -> Unit) {
    var on by remember { mutableStateOf(false) }
    Box(modifier.size(size).onFocusChanged { on = it.isFocused }.clip(CircleShape)
        .background(if (on) Purple else back).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(size * 0.52f), tint = if (enabled) Color.White else Color.Gray)
    }
}

@Composable
fun Speed(s: Session, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    Box {
        TextButton({ open = true }, modifier) { Text("${speed}x".replace(".0x", "x"), color = Color.White, fontSize = 13.sp) }
        DropdownMenu(open, { open = false }) {
            listOf(0.5f, 1f, 1.25f, 1.5f, 2f).forEach {
                DropdownMenuItem({ Text("${it}x") }, { speed = it; s.player.setPlaybackSpeed(it); open = false })
            }
        }
    }
}

// Gear menu: season, episode, server, audio language and quality
@Composable
fun PlayerSettings(s: Session, close: () -> Unit) {
    AlertDialog(onDismissRequest = close, title = { Text("Playback settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pickers(s)
                TrackPick(s, androidx.media3.common.C.TRACK_TYPE_VIDEO, "Quality")
            }
        },
        confirmButton = { TextButton(close) { Text("Done") } })
}

// Thin seek line with a small round handle; tap or drag to seek
@Composable
fun SeekBar(progress: Float, modifier: Modifier, focused: Boolean = false, onSeek: (Float) -> Unit) {
    Canvas(modifier.height(28.dp)
        .pointerInput(Unit) { detectTapGestures { onSeek((it.x / size.width).coerceIn(0f, 1f)) } }
        .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> onSeek((change.position.x / size.width).coerceIn(0f, 1f)) } }) {
        val y = size.height / 2
        val x = size.width * progress
        val line = (if (focused) 5.dp else 3.dp).toPx()
        drawLine(Color(0x55FFFFFF), Offset(0f, y), Offset(size.width, y), line, StrokeCap.Round)
        drawLine(Purple, Offset(0f, y), Offset(x, y), line, StrokeCap.Round)
        drawCircle(Purple, (if (focused) 9.dp else 7.dp).toPx(), Offset(x, y))
    }
}

// Gold fill and a slight zoom show what the remote has selected
@Composable
fun FocusButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var on by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Box(modifier.onFocusChanged { on = it.isFocused }.graphicsLayer { scaleX = if (on) 1.03f else 1f; scaleY = scaleX }
        .clip(shape).background(if (on) Gold else Color(0x26FFFFFF)).border(1.dp, if (on) Color.White else Color(0x33FFFFFF), shape)
        .clickable(onClick = onClick).padding(18.dp, 11.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (on) Color.Black else Color.White, fontWeight = FontWeight.SemiBold)
    }
}
