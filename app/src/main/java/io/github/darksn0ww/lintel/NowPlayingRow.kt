@file:OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class)

package io.github.darksn0ww.lintel

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface

/** Artwork and title (select to open the app), then previous, play or pause, and next. */
@Composable
fun NowPlayingRow(now: NowPlaying, onOpen: () -> Unit) {
    Column(Modifier.padding(top = 2.dp)) {
        Txt("Now playing", 16.sp, FontWeight.Bold, modifier = Modifier.padding(start = 52.dp))
        Row(Modifier.padding(horizontal = 48.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            ControlSurface(onOpen, Modifier.width(360.dp).height(88.dp), RoundedCornerShape(18.dp)) {
                Row(Modifier.fillMaxSize().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    val art = remember(now.art) { now.art?.asImageBitmap() }
                    Box(
                        Modifier.size(68.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF3A3A3C)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Image(Icons.Filled.MusicNote, null, Modifier.size(28.dp), colorFilter = ColorFilter.tint(Color.White))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Txt(now.title, 14.sp, FontWeight.SemiBold, maxLines = 1, shadow = false)
                        if (now.subtitle.isNotEmpty()) Txt(now.subtitle, 12.sp, alpha = 0.7f, maxLines = 1, shadow = false)
                    }
                }
            }
            Row(Modifier.padding(start = 18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val controls = now.controller.transportControls
                Control(Icons.Filled.SkipPrevious, "Previous") { controls.skipToPrevious() }
                Control(if (now.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (now.playing) "Pause" else "Play") {
                    if (now.playing) controls.pause() else controls.play()
                }
                Control(Icons.Filled.SkipNext, "Next") { controls.skipToNext() }
            }
        }
    }
}

@Composable
private fun Control(icon: ImageVector, label: String, size: Dp = 52.dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    ControlSurface({ runCatching { onClick() } }, modifier.size(size), CircleShape) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Image(icon, label, Modifier.size(size / 2), colorFilter = ColorFilter.tint(Color.White))
        }
    }
}

/** The art's average colour, darkened enough for white text. */
private fun tintOf(art: Bitmap?): Color {
    if (art == null) return Color(0xFF1C1C1E)
    val c = runCatching { Bitmap.createScaledBitmap(art, 1, 1, true).getPixel(0, 0) }.getOrNull() ?: return Color(0xFF1C1C1E)
    fun part(v: Int) = v / 255f * 0.45f
    return Color(part(android.graphics.Color.red(c)), part(android.graphics.Color.green(c)), part(android.graphics.Color.blue(c)))
}

/**
 * Among the widgets, laid out as on iOS: artwork on top (select to open the app), then title and
 * artist, then the controls. The remote lands on "previous" when it moves onto the card; the
 * artwork is one press up from there.
 */
@Composable
fun NowPlayingCard(now: NowPlaying, modifier: Modifier, onOpen: () -> Unit) {
    val art = remember(now.art) { now.art?.asImageBitmap() }
    val tint = remember(now.art) { tintOf(now.art) }
    val previous = remember { FocusRequester() }
    Column(
        modifier.clip(CardShape).background(tint)
            .focusProperties { enter = { previous } }
            .focusGroup()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ControlSurface(onOpen, Modifier.size(68.dp), RoundedCornerShape(12.dp)) {
            Box(Modifier.fillMaxSize().background(Color(0xFF3A3A3C)), contentAlignment = Alignment.Center) {
                if (art != null) Image(art, "Open the app", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Image(Icons.Filled.MusicNote, "Open the app", Modifier.size(30.dp), colorFilter = ColorFilter.tint(Color.White))
            }
        }
        Spacer(Modifier.height(6.dp))
        Txt(now.title, 13.sp, FontWeight.SemiBold, maxLines = 1, shadow = false)
        // Paused isn't spelled out: the button changing to "play" says it.
        Txt(now.subtitle.ifEmpty { " " }, 11.sp, alpha = 0.75f, maxLines = 1, shadow = false)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val controls = now.controller.transportControls
            Control(Icons.Filled.SkipPrevious, "Previous", 30.dp, Modifier.focusRequester(previous)) { controls.skipToPrevious() }
            Control(if (now.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (now.playing) "Pause" else "Play", 30.dp) {
                if (now.playing) controls.pause() else controls.play()
            }
            Control(Icons.Filled.SkipNext, "Next", 30.dp) { controls.skipToNext() }
        }
    }
}

@Composable
private fun ControlSurface(onClick: () -> Unit, modifier: Modifier, shape: androidx.compose.ui.graphics.Shape, content: @Composable () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0xE61C1C1E), focusedContainerColor = Color(0xFF636366),
            contentColor = Color.White, focusedContentColor = Color.White,
        ),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(2.dp, Color.White), shape = shape)),
    ) { content() }
}
