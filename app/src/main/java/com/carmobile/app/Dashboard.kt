package com.carmobile.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.media3.session.MediaController

internal val Backdrop = Color(0xFF101519)
internal val Panel = Color(0xFF182125)
internal val Tile = Color(0xFF223034)
internal val Mint = Color(0xFF9EF2CB)
internal val Muted = Color(0xFFACBDBB)
internal val Ivory = Color(0xFFF1F8F5)
internal val CardShape = RoundedCornerShape(20.dp)
internal val MediaBackground = Color(0xFF121316)
internal val MediaTile = Color(0xFF1D1E23)
internal val MediaAccent = Color(0xFFFF919F)
internal val MediaAction = Color(0xFF862541)
internal val MediaText = Color(0xFFF8F4F5)
internal val MediaMuted = Color(0xFFB9B4B9)
internal val MediaLine = Color(0xFF393940)
internal val MediaSelection = Color(0xFF3D222D)

@Composable
internal fun MediaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = MediaAction, onPrimary = MediaText, background = MediaBackground, onBackground = MediaText,
            surface = MediaTile, onSurface = MediaText, onSurfaceVariant = MediaMuted,
            surfaceVariant = MediaSelection, secondaryContainer = MediaSelection, onSecondaryContainer = MediaAccent,
            outline = MediaLine,
        ),
        content = content,
    )
}

@Composable
internal fun CarMobileTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Mint, onPrimary = Color(0xFF102820),
            secondaryContainer = Color(0xFF25483C), onSecondaryContainer = Ivory,
            background = Backdrop, onBackground = Ivory, surface = Panel,
            onSurface = Ivory, onSurfaceVariant = Muted, surfaceVariant = Tile,
            outline = Color(0xFF627471),
        ),
        content = content,
    )
}

@Composable
internal fun Dashboard(
    section: Section,
    onHome: () -> Unit,
    mediaSearch: String,
    onSearch: (String) -> Unit,
    player: PlayerView,
    controller: MediaController?,
    controllerFailed: Boolean,
    onReconnect: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier.fillMaxSize().background(MediaBackground.copy(alpha = .76f))) {
        MediaHeader(section, mediaSearch, onSearch, onHome)
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        if (controllerFailed) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Oynatıcıya bağlanılamadı.", color = Muted, modifier = Modifier.weight(1f))
                TextButton(onClick = onReconnect) { Text("Yeniden bağlan") }
            }
        }
        val showMiniPlayer = when (section) {
            Section.VIDEOS -> player.track?.video == true
            Section.LISTS -> player.track != null
            else -> false
        }
        if (showMiniPlayer) {
            val progress = playbackProgress(controller, player.playing)
            MiniPlayer(player, onPlayPause, onPrevious, onNext,
                Modifier.padding(horizontal = 18.dp, vertical = 8.dp), onOpenPlayer, progress)
        }
    }
}

@Composable
private fun MediaHeader(section: Section, search: String, onSearch: (String) -> Unit, onHome: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().background(MediaTile.copy(alpha = .88f))) {
        val compact = maxWidth < 610.dp
        val horizontalPadding = if (compact) 12.dp else 24.dp
        val videos = section == Section.VIDEOS
        val iconSize = if (compact) 30.dp else 37.dp
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = horizontalPadding, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CarIcon("Saat ekranı", Icons.AutoMirrored.Rounded.ArrowBack, onHome)
                if (videos) Icon(Icons.Rounded.SmartDisplay, null, Modifier.size(iconSize), MediaAccent)
                else VinylIcon(Modifier.size(iconSize))
                Text(if (videos) "Videolar" else "Müzik", color = MediaText,
                    fontSize = if (compact) 20.sp else 26.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                if (!compact && section != Section.LISTS) {
                    MediaSearch(search, onSearch, Modifier.width(260.dp))
                }
            }
            if (compact && section != Section.LISTS) {
                MediaSearch(search, onSearch, Modifier.fillMaxWidth()
                    .padding(start = horizontalPadding, end = horizontalPadding, bottom = 8.dp))
            }
            HorizontalDivider(color = MediaLine)
        }
    }
}

@Composable
internal fun VinylIcon(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val radius = size.minDimension * .47f
        drawCircle(Color(0xFF151519), radius)
        drawCircle(Color(0xFF5D5963), radius, style = Stroke(radius * .045f))
        listOf(.54f, .67f, .80f).forEach { groove ->
            drawCircle(Color(0xFF4D4952), radius * groove, style = Stroke(radius * .022f))
        }
        drawCircle(MediaAction, radius * .38f)
        drawCircle(MediaAccent, radius * .28f, style = Stroke(radius * .025f))
        drawCircle(Color(0xFFF4E7EB), radius * .075f)
    }
}

@Composable
private fun MediaSearch(search: String, onSearch: (String) -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(13.dp)
    BasicTextField(
        value = search, onValueChange = onSearch, singleLine = true,
        modifier = modifier.onFocusChanged { focused = it.isFocused },
        textStyle = TextStyle(color = MediaText, fontSize = 15.sp),
        cursorBrush = SolidColor(MediaAccent),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).background(MediaBackground, shape)
                    .border(1.dp, if (focused) MediaAccent else MediaLine, shape).padding(start = 12.dp, end = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = MediaMuted, modifier = Modifier.size(19.dp))
                Box(Modifier.weight(1f)) {
                    if (search.isEmpty()) Text("Kitaplıkta ara", color = MediaMuted, fontSize = 14.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    field()
                }
                if (search.isNotEmpty()) IconButton(onClick = { onSearch("") }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Rounded.Close, "Aramayı temizle", tint = MediaMuted, modifier = Modifier.size(19.dp))
                }
            }
        },
    )
}


@Composable
internal fun ShortcutTile(label: String, detail: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, shape = CardShape, color = colors.surface, modifier = modifier.heightIn(min = 61.dp)) {
        Row(Modifier.padding(horizontal = 13.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(37.dp).clip(RoundedCornerShape(11.dp)).background(colors.surfaceVariant), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = colors.primary, modifier = Modifier.size(20.dp))
            }
            Column {
                Text(label, color = colors.onSurface, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail.isNotBlank()) Text(detail, color = colors.onSurfaceVariant, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun MiniPlayer(player: PlayerView, onToggle: () -> Unit, onPrevious: () -> Unit,
                        onNext: () -> Unit, modifier: Modifier = Modifier, onOpen: (() -> Unit)? = null,
                        progress: Progress? = null, openLabel: String = "Oynatıcıyı aç",
                        artSize: Dp = 42.dp, controlsSize: Dp = 48.dp, onToggleShuffle: (() -> Unit)? = null,
                        onToggleMute: (() -> Unit)? = null) {
    val track = player.track ?: return
    val media = progress != null
    val accent = if (media) MediaAccent else Mint
    Column(modifier.fillMaxWidth().clip(CardShape).background(if (media) MediaTile else Panel)
        .then(if (media) Modifier.border(1.dp, MediaLine, CardShape) else Modifier)) {
      if (progress != null && progress.duration > 0) {
          LinearProgressIndicator(
              progress = { (progress.position.toDouble() / progress.duration).toFloat().coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(3.dp), color = accent, trackColor = MediaLine,
              gapSize = 0.dp, drawStopIndicator = {},
          )
      }
      val large = artSize >= 60.dp
      Row(Modifier.fillMaxWidth().padding(horizontal = if (large) 14.dp else 8.dp, vertical = if (large) 9.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).then(if (onOpen == null) Modifier else Modifier.clickable(
                onClickLabel = openLabel, onClick = onOpen,
            )),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (large) 13.dp else 8.dp),
        ) {
            MediaArtwork(track, Modifier.size(artSize).clip(RoundedCornerShape(if (large) 15.dp else 10.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (large) 4.dp else 1.dp)) {
                Text(track.title, color = Ivory, fontWeight = FontWeight.SemiBold,
                    fontSize = if (large) 21.sp else 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val detail = track.artist.ifBlank { if (track.video) "Video" else "Yerel müzik" }
                Text(detail, color = Muted, fontSize = if (large) 15.sp else 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onToggleShuffle != null) ShuffleControl(player.shuffled, onToggleShuffle)
        if (!track.video) CarIcon("Önceki parça", Icons.Rounded.SkipPrevious, onPrevious,
            enabled = player.previous, size = controlsSize)
        CarIcon(
            if (track.video) "Videoya dön" else if (player.playing) "Duraklat" else "Oynat",
            if (player.playing && !track.video) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            onToggle, prominent = true,
            accent = if (media) MediaAction else accent, size = controlsSize,
        )
        if (!track.video) CarIcon("Sonraki parça", Icons.Rounded.SkipNext, onNext,
            enabled = player.next, size = controlsSize)
        if (onToggleMute != null) MuteControl(player.muted, onToggleMute)
      }
    }
}

@Composable
internal fun CarIcon(label: String, icon: ImageVector, onClick: () -> Unit,
                     enabled: Boolean = true, prominent: Boolean = false,
                     accent: Color = Mint, size: Dp = 48.dp) {
    IconButton(
        onClick = onClick, enabled = enabled, modifier = Modifier.size(size),
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = if (prominent && accent != MediaAction) Color(0xFF171719) else Ivory,
            containerColor = if (prominent) accent else Color.Transparent,
            disabledContentColor = Muted.copy(alpha = 0.42f),
        ),
    ) { Icon(icon, label, modifier = Modifier.size(if (prominent) size * .58f else 24.dp)) }
}

@Composable
internal fun PageHeading(title: String, modifier: Modifier = Modifier, onBack: (() -> Unit)? = null,
                         actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) CarIcon("Geri", Icons.AutoMirrored.Rounded.ArrowBack, onBack)
        Text(title, fontSize = 25.sp, color = Ivory, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
internal fun EmptyPanel(title: String, detail: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().clip(CardShape).background(colors.surface).padding(19.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, color = colors.onSurface, fontWeight = FontWeight.SemiBold)
        Text(detail, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

