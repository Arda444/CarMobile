package com.carmobile.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.ui.PlayerView as NativePlayerView
import kotlinx.coroutines.delay

internal data class Progress(val position: Long = 0, val duration: Long = 0)

@Composable
internal fun playbackProgress(controller: MediaController?, playing: Boolean): Progress {
    val progress by produceState(Progress(), controller, playing) {
        if (controller != null) while (true) {
            value = Progress(controller.currentPosition.coerceAtLeast(0), controller.duration.coerceAtLeast(0))
            delay(if (playing) 300 else 600)
        }
    }
    return progress
}

@Composable
@UnstableApi
internal fun VideoScreen(controller: MediaController?, player: PlayerView, onBack: () -> Unit,
                         onClock: () -> Unit, onToggle: () -> Unit, onToggleShuffle: () -> Unit) {
    var controls by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    fun showControls() { controls = true; interaction++ }
    LaunchedEffect(player.track?.uri) { showControls() }
    LaunchedEffect(player.playing, interaction) {
        if (player.playing) { delay(4_000); controls = false }
        else controls = true
    }
    val progress = playbackProgress(controller, player.playing)
    var dragging by remember(player.track?.uri) { mutableStateOf<Float?>(null) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (controller != null) {
            AndroidView(
                factory = { context ->
                    NativePlayerView(context).apply {
                        useController = false
                        isClickable = true
                        setOnClickListener { showControls() }
                    }
                },
                update = { view -> view.player = controller },
                onRelease = { view -> view.player = null },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (controls) {
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xD9000000), Color.Transparent)))
                .safeDrawingPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CarIcon("Videodan çık", Icons.AutoMirrored.Rounded.ArrowBack, onBack)
                Text(player.track?.title.orEmpty(), color = Color.White, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 9.dp))
                CarIcon("Saat ekranı", Icons.Rounded.Schedule, onClock)
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEE000000))))
                .safeDrawingPadding().padding(horizontal = 20.dp, vertical = 9.dp)) {
                val fraction = if (progress.duration > 0) (progress.position.toDouble() / progress.duration).toFloat().coerceIn(0f, 1f)
                else 0f
                Slider(
                    value = dragging ?: fraction, enabled = progress.duration > 0,
                    onValueChange = { dragging = it; showControls() },
                    onValueChangeFinished = {
                        dragging?.let { controller?.seekTo((it * progress.duration).toLong()) }
                        dragging = null
                        showControls()
                    },
                    colors = SliderDefaults.colors(thumbColor = MediaAccent, activeTrackColor = MediaAccent),
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(durationLabel(progress.position), color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    ShuffleControl(player.shuffled) { onToggleShuffle(); showControls() }
                    CarIcon("Önceki video", Icons.Rounded.SkipPrevious, {
                        controller?.seekToPreviousMediaItem()
                        showControls()
                    }, enabled = player.previous)
                    CarIcon("10 saniye geri", Icons.Rounded.Replay10, {
                        controller?.seekTo((progress.position - 10_000).coerceAtLeast(0))
                        showControls()
                    })
                    CarIcon(if (player.playing) "Duraklat" else "Oynat",
                        if (player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        { onToggle(); showControls() }, prominent = true, accent = MediaAction, size = 56.dp)
                    CarIcon("10 saniye ileri", Icons.Rounded.Forward10, {
                        controller?.seekTo((progress.position + 10_000).coerceAtMost(progress.duration))
                        showControls()
                    }, enabled = progress.duration > 0)
                    CarIcon("Sonraki video", Icons.Rounded.SkipNext, {
                        controller?.seekToNextMediaItem()
                        showControls()
                    }, enabled = player.next)
                    Text(durationLabel(progress.duration), color = Color.White, fontSize = 13.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

