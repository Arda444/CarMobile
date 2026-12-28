package com.carmobile.app

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.session.MediaController

@Composable
internal fun MusicScreen(controller: MediaController?, player: PlayerView, onBack: () -> Unit, onToggle: () -> Unit,
                         onToggleShuffle: () -> Unit, onToggleMute: () -> Unit, onFavorite: (Track) -> Unit, favorited: Boolean) {
    val track = player.track ?: return
    BoxWithConstraints(Modifier.fillMaxSize().clip(CardShape).background(MediaBackground.copy(alpha = .76f))) {
        val coverSize = (maxWidth * .27f).coerceIn(110.dp, 315.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(19.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            PageHeading("Şimdi çalıyor", onBack = onBack)
            Row(
                Modifier.fillMaxWidth().clip(CardShape).background(Brush.horizontalGradient(
                    listOf(MediaSelection, MediaTile)
                )).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                MediaArtwork(track, Modifier.size(coverSize).clip(CardShape), expanded = true)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(track.title, color = MediaText, fontWeight = FontWeight.Bold, fontSize = 32.sp,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 35.sp)
                            val details = listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · ")
                            if (details.isNotBlank()) Text(details, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        CarIcon(if (favorited) "Favoriden çıkar" else "Favoriye ekle",
                            if (favorited) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            { onFavorite(track) }, prominent = favorited, accent = MediaAction)
                    }
                    MusicSeekBar(controller, player)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        ShuffleControl(player.shuffled, onToggleShuffle)
                        CarIcon("Önceki parça", Icons.Rounded.SkipPrevious, { controller?.seekToPreviousMediaItem() }, player.previous)
                        CarIcon(if (player.playing) "Duraklat" else "Oynat",
                            if (player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, onToggle,
                            prominent = true, accent = MediaAction, size = 60.dp)
                        CarIcon("Sonraki parça", Icons.Rounded.SkipNext, { controller?.seekToNextMediaItem() }, player.next)
                        val repeatLabel = when (player.repeat) {
                            Player.REPEAT_MODE_ALL -> "Tümünü tekrarla"
                            Player.REPEAT_MODE_ONE -> "Parçayı tekrarla"
                            else -> "Tekrar kapalı"
                        }
                        CarIcon(repeatLabel,
                            if (player.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            {
                                controller?.repeatMode = when (player.repeat) {
                                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                    else -> Player.REPEAT_MODE_OFF
                                }
                            }, prominent = player.repeat != Player.REPEAT_MODE_OFF, accent = MediaAction)
                        MuteControl(player.muted, onToggleMute)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ShuffleControl(checked: Boolean, onToggle: () -> Unit) {
    IconToggleButton(
        checked = checked,
        onCheckedChange = { onToggle() },
        modifier = Modifier.size(48.dp).semantics { contentDescription = "Karışık çal" },
        colors = IconButtonDefaults.iconToggleButtonColors(
            contentColor = MediaMuted, checkedContainerColor = MediaAction, checkedContentColor = MediaText,
        ),
    ) {
        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(24.dp))
    }
}

@Composable
internal fun MuteControl(muted: Boolean, onToggle: () -> Unit) {
    val label = if (muted) "Sesi aç" else "Sessize al"
    IconToggleButton(
        checked = muted,
        onCheckedChange = { onToggle() },
        modifier = Modifier.size(48.dp).semantics { contentDescription = label },
        colors = IconButtonDefaults.iconToggleButtonColors(
            contentColor = MediaMuted, checkedContainerColor = MediaAction, checkedContentColor = MediaText,
        ),
    ) {
        Icon(if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null,
            modifier = Modifier.size(24.dp))
    }
}

@Composable
internal fun MusicSeekBar(controller: MediaController?, player: PlayerView) {
    val progress = playbackProgress(controller, player.playing)
    var dragPosition by remember(player.track?.uri) { mutableStateOf<Float?>(null) }
    val fraction = if (progress.duration > 0) {
        (progress.position.toDouble() / progress.duration).toFloat().coerceIn(0f, 1f)
    } else 0f
    Column {
        Slider(
            value = dragPosition ?: fraction, enabled = progress.duration > 0,
            onValueChange = { dragPosition = it },
            onValueChangeFinished = {
                dragPosition?.let { controller?.seekTo((it.toDouble() * progress.duration).toLong()) }
                dragPosition = null
            },
            colors = SliderDefaults.colors(thumbColor = MediaAccent, activeTrackColor = MediaAccent,
                inactiveTrackColor = MediaLine),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val timeStyle = TextStyle(fontFeatureSettings = "tnum")
            Text(durationLabel(progress.position), color = MediaMuted, style = timeStyle)
            Text(durationLabel(progress.duration), color = MediaMuted, style = timeStyle)
        }
    }
}

