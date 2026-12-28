package com.carmobile.app

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun ClockMusicCard(
    player: PlayerView,
    wallpaper: Painter,
    viewport: Size,
    night: Boolean,
    compact: Boolean,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpen: () -> Unit,
) {
    val track = player.track ?: return
    val cardShape = RoundedCornerShape(if (compact) 23.dp else 30.dp)
    val coverShape = RoundedCornerShape(if (compact) 13.dp else 18.dp)
    val coverSize = if (compact) 56.dp else 82.dp
    val sideControlSize = if (compact) 48.dp else 55.dp
    val playSize = if (compact) 48.dp else 64.dp
    val rim = Brush.verticalGradient(listOf(Color(0x9CE8FAFF), Color(0x30D9ECF4), Color(0x50CFDCE6)))
    val tint = Brush.verticalGradient(listOf(Color(0x9B16232B), Color(0xCF0A141B)))
    var position by remember { mutableStateOf<Offset?>(null) }

    Box(
        Modifier.widthIn(max = if (compact) 630.dp else 760.dp).fillMaxWidth()
            .clip(cardShape).border(1.dp, rim, cardShape)
            .onGloballyPositioned { position = it.positionInRoot() },
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Canvas(Modifier.matchParentSize().blur(18.dp, BlurredEdgeTreatment.Unbounded)) {
                val origin = position ?: return@Canvas
                val source = wallpaper.intrinsicSize
                val scale = ContentScale.Crop.computeScaleFactor(source, viewport)
                val cropped = Size(source.width * scale.scaleX, source.height * scale.scaleY)
                // Draw the same crop as the clock wallpaper, shifted to the card's position.
                translate((viewport.width - cropped.width) / 2f - origin.x,
                    (viewport.height - cropped.height) / 2f - origin.y) {
                    with(wallpaper) { draw(cropped) }
                }
            }
        }
        Box(Modifier.matchParentSize().background(tint))
        if (night) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = .28f)))

        Row(
            Modifier.fillMaxWidth().padding(horizontal = if (compact) 8.dp else 12.dp, vertical = if (compact) 8.dp else 10.dp),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).clip(coverShape).clickable(onClickLabel = "Müzik kitaplığını aç", onClick = onOpen),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 15.dp),
            ) {
                MediaArtwork(
                    track, Modifier.size(coverSize).clip(coverShape)
                        .border(1.dp, Color.White.copy(alpha = .24f), coverShape),
                    expanded = !compact,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        track.title, color = Ivory, fontWeight = FontWeight.SemiBold,
                        fontSize = if (compact) 16.sp else 23.sp, lineHeight = if (compact) 19.sp else 26.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        track.artist.ifBlank { "Yerel müzik" }, color = Color(0xFFD0DDE4),
                        fontSize = if (compact) 12.sp else 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                Modifier.clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(Color(0x30E6F7FF), Color(0x20101C24))))
                    .border(1.dp, Color.White.copy(alpha = .23f), CircleShape).padding(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CarIcon("Önceki parça", Icons.Rounded.SkipPrevious, onPrevious, player.previous, size = sideControlSize)
                IconButton(
                    onClick = onToggle,
                    modifier = Modifier.size(playSize).clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(Color(0xFFF7FBFC), Color(0xAC9DBFCD))))
                        .border(1.dp, Color.White.copy(alpha = .65f), CircleShape),
                ) {
                    Icon(
                        if (player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (player.playing) "Duraklat" else "Oynat",
                        tint = Color(0xFF132832), modifier = Modifier.size(playSize * .54f),
                    )
                }
                CarIcon("Sonraki parça", Icons.Rounded.SkipNext, onNext, player.next, size = sideControlSize)
            }
        }
    }
}
