package com.cinehub.app
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.*

val Purple = Color(0xFF825CF6)
val Disc = Color(0xCC17122E)

@Composable
fun Round(icon: ImageVector, label: String, modifier: Modifier = Modifier, size: Dp = 48.dp,
          back: Color = Color.Transparent, enabled: Boolean = true, onClick: () -> Unit) {
    var on by remember { mutableStateOf(false) }
    Box(modifier.size(size).onFocusChanged { on = it.isFocused }.clip(CircleShape)
        .background(if (on) Purple else back).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(size * 0.55f), tint = if (enabled) Color.White else Color.Gray)
    }
}

@Composable
fun Speed(s: Session, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    Box {
        TextButton({ open = true }, modifier) { Text("${speed}x".replace(".0x", "x"), color = Color.White) }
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
