package com.carmobile.app

import android.media.AudioManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

internal enum class ClockWallpaper(val image: Int) {
    C200_LAKE(R.drawable.c200_lake),
    C200_COAST(R.drawable.c200_coast),
    C200_FOREST(R.drawable.c200_forest),
    C200_SNOW(R.drawable.c200_snow),
    C200_CAPPADOCIA(R.drawable.c200_cappadocia),
    C200_BOSPHORUS(R.drawable.c200_bosphorus),
    C200_MEDITERRANEAN(R.drawable.c200_mediterranean),
    C200_LAVENDER(R.drawable.c200_lavender),
    C200_MEADOW(R.drawable.c200_meadow),
    C200_SANDSTONE(R.drawable.c200_sandstone),
    C200_WHEAT(R.drawable.c200_wheat),
    C200_RESERVOIR(R.drawable.c200_reservoir),
    C200_SALT_LAKE(R.drawable.c200_salt_lake),
    C200_OLIVE_GROVE(R.drawable.c200_olive_grove),
    C200_LIGHTHOUSE(R.drawable.c200_lighthouse),
    C200_AUTUMN(R.drawable.c200_autumn),
    C200_PLATEAU(R.drawable.c200_plateau),
    C200_FJORD(R.drawable.c200_fjord),
    C200_WATERFALL(R.drawable.c200_waterfall),
    C200_DUNES(R.drawable.c200_dunes),
}

@Composable
internal fun ClockScreen(
    now: ZonedDateTime,
    night: Boolean, player: PlayerView,
    onNightToggle: () -> Unit, onOpenPanel: (Section) -> Unit,
    onToggle: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit,
    onPlayer: () -> Unit,
    pinned: List<PlaylistContents>,
    onPlayList: (PlaylistContents) -> Unit,
    onResume: () -> Unit,
    resumeTrack: Track?,
    wallpaper: ClockWallpaper,
    onChangeWallpaper: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = compactClockDock(maxWidth, maxHeight)
        val padding = clockDockPadding(compact)
        val clockSize = minOf(maxHeight.value * .34f, maxWidth.value * .36f, 258f).sp
        val backdrop = painterResource(wallpaper.image)
        val viewport = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        Image(backdrop, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color(0x99041117), 0.45f to Color.Transparent, 1f to Color(0xE5081014))))
        if (night) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.43f)))
        val buttonSize = if (compact) 48.dp else 58.dp
        val iconSize = if (compact) 23.dp else 26.dp
        Row(Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(padding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onChangeWallpaper, modifier = Modifier.size(buttonSize),
                colors = IconButtonDefaults.iconButtonColors(containerColor = Color(0xB818252D), contentColor = Ivory),
            ) {
                Icon(Icons.Rounded.Wallpaper, "Arka planı değiştir", modifier = Modifier.size(iconSize))
            }
            IconButton(onClick = onNightToggle, modifier = Modifier.size(buttonSize),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = if (night) Color(0xFF384852) else Color(0xB818252D), contentColor = Ivory,
                ),
            ) {
                Icon(Icons.Rounded.DarkMode, if (night) "Normal parlaklık" else "Ekranı loşlaştır",
                    modifier = Modifier.size(iconSize))
            }
        }

        val textColor = if (night) Color(0xFFC5D7D3) else Ivory
        Column(
            Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = if (compact) 33.dp else 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Turkish)).replaceFirstChar {
                if (it.isLowerCase()) it.titlecase(Turkish) else it.toString()
            }, color = textColor, fontSize = if (compact) 19.sp else 30.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(
                now.format(DateTimeFormatter.ofPattern("HH:mm", Turkish)),
                style = TextStyle(
                    brush = Brush.verticalGradient(listOf(textColor, textColor.copy(alpha = .74f))),
                    fontFamily = ClockFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = clockSize,
                    lineHeight = clockSize,
                    fontFeatureSettings = "tnum",
                    shadow = Shadow(Color(0x58050A0C), blurRadius = 10f),
                ),
                maxLines = 1,
            )
        }
        ClockDock(compact, onOpenPanel,
            Modifier.align(Alignment.CenterStart).safeDrawingPadding().padding(padding))
        Column(
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().fillMaxWidth()
                .padding(padding).padding(start = if (compact) 66.dp else 96.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 12.dp),
        ) {
            val hasMusic = player.track?.video == false
            val music = if (hasMusic) player else PlayerView(track = resumeTrack)
            ClockMusicCard(
                music, backdrop, viewport, night, compact,
                if (hasMusic) onToggle else onResume, onPrevious, onNext, onPlayer,
            )
            if (pinned.isNotEmpty()) {
                Row(Modifier.widthIn(max = 560.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    pinned.forEach { list ->
                        ShortcutTile(list.list.name, "${list.entries.size} parça", Icons.Rounded.Shuffle,
                            Modifier.weight(1f)) { onPlayList(list) }
                    }
                }
            }
        }
    }
}

private val ClockFont = FontFamily(Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold))

private fun compactClockDock(width: Dp, height: Dp) =
    height < 430.dp || width < 690.dp

private fun clockDockPadding(compact: Boolean) = if (compact) 12.dp else 25.dp

@Composable
internal fun MediaDockLayout(onOpenPanel: (Section) -> Unit,
                             wallpaper: ClockWallpaper? = null,
                             content: @Composable () -> Unit) {
    MediaTheme {
        BoxWithConstraints(Modifier.fillMaxSize().background(MediaBackground)) {
            val compact = compactClockDock(maxWidth, maxHeight)
            if (wallpaper != null) {
                Image(painterResource(wallpaper.image), null,
                    Modifier.fillMaxSize().blur(24.dp), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Color(0xA016181C)))
            }
            Row(Modifier.fillMaxSize().safeDrawingPadding(), verticalAlignment = Alignment.CenterVertically) {
                ClockDock(compact, onOpenPanel,
                    Modifier.padding(clockDockPadding(compact)))
                val panel = if (wallpaper == null) Modifier else {
                    val margin = clockDockPadding(compact)
                    Modifier.padding(top = margin, end = margin, bottom = margin)
                        .clip(CardShape).border(1.dp, Color.White.copy(alpha = .14f), CardShape)
                }
                Box(Modifier.weight(1f).fillMaxHeight().then(panel)) { content() }
            }
        }
    }
}

@Composable
private fun ClockDock(compact: Boolean, onOpenPanel: (Section) -> Unit, modifier: Modifier) {
    val dockShape = RoundedCornerShape(if (compact) 18.dp else 25.dp)
    val slotHeight = if (compact) 66.dp else 96.dp
    val audio = LocalContext.current.getSystemService(AudioManager::class.java)
    Surface(shape = dockShape, color = Color(0xCE142129), modifier = modifier) {
        val spacing = if (compact) 2.dp else 5.dp
        Column(
            Modifier.padding(horizontal = if (compact) 3.dp else 6.dp, vertical = if (compact) 4.dp else 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            DockVolumeButton("Medya sesini artır", Icons.AutoMirrored.Rounded.VolumeUp, Icons.Rounded.Add, compact) {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            }
            Column(
                Modifier.weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing),
            ) {
                DockApp("Müzik", Icons.Rounded.Album, Color(0xFF31313A), MediaAccent, compact,
                    slotHeight, artwork = { size -> VinylIcon(Modifier.size(size * .83f)) }) {
                    onOpenPanel(Section.MUSIC)
                }
                DockApp("Videolar", Icons.Rounded.SmartDisplay, Color(0xFF472831), MediaAccent, compact, slotHeight) {
                    onOpenPanel(Section.VIDEOS)
                }
                DockApp("GPS", Icons.Rounded.Speed, Color(0xFF204139), Mint, compact, slotHeight) {
                    onOpenPanel(Section.GPS)
                }
            }
            DockVolumeButton("Medya sesini azalt", Icons.AutoMirrored.Rounded.VolumeDown, Icons.Rounded.Remove, compact) {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            }
        }
    }
}

@Composable
private fun DockVolumeButton(label: String, speaker: ImageVector, action: ImageVector, compact: Boolean,
                             onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(width = if (compact) 61.dp else 88.dp, height = 48.dp)
            .semantics { contentDescription = label },
        shape = RoundedCornerShape(if (compact) 12.dp else 15.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, Color(0x4DB4CDD5)),
    ) {
        Row(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF3D505C), Color(0xFF23313A)))),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(speaker, null, tint = Color(0xFFC9D9DF), modifier = Modifier.size(if (compact) 17.dp else 21.dp))
            Icon(action, null, tint = Ivory, modifier = Modifier.size(if (compact) 20.dp else 25.dp))
        }
    }
}

@Composable
private fun DockApp(label: String, icon: ImageVector, tile: Color, tint: Color, compact: Boolean, slotHeight: Dp,
                    artwork: (@Composable (Dp) -> Unit)? = null, onClick: () -> Unit) {
    val tileSize = if (compact) 46.dp else 74.dp
    Column(
        Modifier.width(if (compact) 61.dp else 88.dp).height(slotHeight)
            .clip(RoundedCornerShape(13.dp)).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(Modifier.size(tileSize).clip(RoundedCornerShape(if (compact) 14.dp else 22.dp))
            .background(tile),
            contentAlignment = Alignment.Center) {
            if (artwork != null) artwork(tileSize)
            else Icon(icon, null, Modifier.size(tileSize * .63f), tint)
        }
        Text(label, color = Ivory, fontWeight = FontWeight.Medium,
            fontSize = if (compact) 10.sp else 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
