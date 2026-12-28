package com.carmobile.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.session.MediaController
import java.text.Collator

private enum class LibraryFilter(val label: String) {
    ALL("Tümü"), ALBUM("Albümler"), ARTIST("Sanatçılar"), FOLDER("Klasörler"), FAVORITES("Favoriler")
}

@Composable
internal fun LibraryScreen(
    video: Boolean, tracks: List<Track>, favorites: Set<String>, search: String,
    granted: Boolean, partial: Boolean, scanning: Boolean, player: PlayerView, controller: MediaController?,
    openingUri: String?,
    onPermission: () -> Unit, onImport: () -> Unit, onPlay: (List<Track>, Int) -> Unit,
    onShuffle: (List<Track>) -> Unit,
    musicShuffled: Boolean, onToggleShuffle: () -> Unit,
    musicMuted: Boolean, onToggleMute: () -> Unit,
    onToggle: () -> Unit, onOpenPlayer: () -> Unit,
    onFavorite: (Track) -> Unit, onPlayNext: (Track) -> Unit, onAdd: (Track) -> Unit,
) {
    var filter by rememberSaveable(video) { mutableStateOf(LibraryFilter.ALL) }
    var group by rememberSaveable(video) { mutableStateOf<String?>(null) }
    val visible = remember(tracks, search, filter, favorites) {
        val query = search.trim().lowercase(Turkish)
        tracks.filter { track ->
            (filter != LibraryFilter.FAVORITES || track.uri in favorites) &&
                (query.isEmpty() || listOf(track.title, track.album, track.artist, track.folder)
                    .any { query in it.lowercase(Turkish) })
        }
    }
    val grouped = remember(visible, filter) {
        when (filter) {
            LibraryFilter.ALBUM -> visible.groupBy { it.album.ifBlank { "Bilinmeyen albüm" } }
            LibraryFilter.ARTIST -> visible.groupBy { it.artist.ifBlank { "Bilinmeyen sanatçı" } }
            LibraryFilter.FOLDER -> visible.groupBy { it.folder.ifBlank { "Diğer dosyalar" } }
            else -> null
        }
    }
    val showing = group?.let { grouped?.get(it).orEmpty() } ?: visible
    val filters = if (video) listOf(LibraryFilter.ALL, LibraryFilter.FOLDER, LibraryFilter.FAVORITES)
    else LibraryFilter.entries

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 820.dp && maxHeight >= 360.dp
        val padding = if (maxWidth >= 940.dp) 28.dp else 15.dp
        val showMusicFeature = !video && wide && search.isBlank() && filter == LibraryFilter.ALL && showing.isNotEmpty()
        Column(Modifier.fillMaxSize().padding(horizontal = padding)) {
            LibraryToolbar(
                title = group?.let { if (filter == LibraryFilter.FOLDER) it.substringAfterLast('/') else it }
                    ?: if (video) "Video kitaplığı" else "Müzik kitaplığı",
                count = if (grouped != null && group == null) "${grouped.size} grup"
                else "${showing.size} ${if (video) "video" else "parça"}",
                filters = filters, selected = filter,
                onFiltersBack = if (group == null) null else { { group = null } },
                onFilter = { filter = it; group = null },
                wide = wide,
                action = when {
                    !showMusicFeature && (video || player.track?.video != false) &&
                        showing.isNotEmpty() && (grouped == null || group != null) -> {
                        { MediaButton("Karışık çal", Icons.Rounded.Shuffle, { onShuffle(showing) }) }
                    }
                    else -> null
                },
            )
            if ((!granted || partial) && showing.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (partial) "Seçili videolar gösteriliyor." else "Cihaz kitaplığı için erişim verin.",
                        color = MediaMuted, modifier = Modifier.weight(1f))
                    TextButton(onClick = onPermission) {
                        Text(if (partial) "Seçimi düzenle" else "Erişim ver", color = MediaAccent)
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    scanning && tracks.isEmpty() -> LinearProgressIndicator(
                        Modifier.fillMaxWidth().padding(vertical = 12.dp), color = MediaAccent,
                    )
                    showing.isEmpty() -> Box(Modifier.fillMaxSize().padding(bottom = 14.dp),
                        contentAlignment = Alignment.Center) {
                        LibraryEmpty(
                            icon = when {
                                search.isNotBlank() -> Icons.Rounded.Search
                                filter == LibraryFilter.FAVORITES -> Icons.Rounded.FavoriteBorder
                                video -> Icons.Rounded.SmartDisplay
                                else -> Icons.Rounded.MusicNote
                            },
                            title = when {
                                search.isNotBlank() -> "Sonuç bulunamadı"
                                filter == LibraryFilter.FAVORITES -> "Henüz favori yok"
                                video -> "Video kitaplığı boş"
                                else -> "Müzik kitaplığı boş"
                            },
                            detail = when {
                                search.isNotBlank() -> "Başka bir ad, sanatçı veya klasörle ara."
                                filter == LibraryFilter.FAVORITES -> "Dosya menüsünden favori ekleyebilirsin."
                                !granted -> "Cihazdaki dosyaları görmek için kitaplığa erişim ver veya tek tek dosya seç."
                                else -> "Cihazından oynatmak istediğin dosyaları seç."
                            },
                            primaryLabel = when {
                                search.isNotBlank() || filter != LibraryFilter.ALL -> null
                                !granted -> "Erişim ver"
                                else -> "Dosya ekle"
                            },
                            onPrimary = if (granted) onImport else onPermission,
                            secondary = if (filter == LibraryFilter.ALL && search.isBlank() && !granted) onImport else null,
                        )
                    }
                    grouped != null && group == null -> {
                        val sort = remember { Collator.getInstance(Turkish) }
                        LazyVerticalGrid(
                            GridCells.Adaptive(235.dp),
                            contentPadding = PaddingValues(bottom = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val names = grouped.keys.sortedWith { left, right -> sort.compare(left, right) }
                            val duplicateFolderNames = names.groupingBy { it.substringAfterLast('/') }.eachCount()
                            gridItemsIndexed(names, key = { _, name -> name }) { _, name ->
                                val label = if (filter == LibraryFilter.FOLDER) name.substringAfterLast('/') else name
                                val count = "${grouped.getValue(name).size} dosya"
                                val detail = if (filter == LibraryFilter.FOLDER && duplicateFolderNames[label] != 1) {
                                    "$count · ${name.substringBeforeLast('/', name)}"
                                } else count
                                ShortcutTile(
                                    label, detail,
                                    if (filter == LibraryFilter.FOLDER) Icons.Rounded.Folder else Icons.Rounded.Album,
                                    Modifier.fillMaxWidth(),
                                ) { group = name }
                            }
                        }
                    }
                    video -> LazyVerticalGrid(
                        GridCells.Adaptive(266.dp), contentPadding = PaddingValues(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(15.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        gridItemsIndexed(showing, key = { _, track -> track.uri }) { index, track ->
                            VideoCard(track, onPlay = { onPlay(showing, index) }) {
                                TrackMenu(track, track.uri in favorites, onFavorite, onPlayNext, onAdd)
                            }
                        }
                    }
                    else -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        if (showMusicFeature) {
                            val featured = showing.firstOrNull { it.uri == player.track?.uri } ?: showing.first()
                            MusicFeature(featured, player, controller,
                                onToggle = {
                                    if (player.track?.video == false) onToggle()
                                    else onPlay(showing, if (musicShuffled) showing.indices.random() else 0)
                                },
                                onOpenPlayer = onOpenPlayer, shuffled = musicShuffled, onToggleShuffle = onToggleShuffle,
                                muted = musicMuted, onToggleMute = onToggleMute,
                                modifier = Modifier.weight(.36f),
                            )
                        }
                        val listFrame = if (showMusicFeature) {
                            Modifier.padding(bottom = 14.dp).clip(CardShape)
                                .background(MediaTile.copy(alpha = .56f)).border(1.dp, MediaLine, CardShape)
                        } else Modifier
                        LazyColumn(
                            Modifier.weight(.64f).fillMaxHeight().then(listFrame),
                            contentPadding = if (showMusicFeature) PaddingValues(8.dp) else PaddingValues(bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            itemsIndexed(showing, key = { _, track -> track.uri }) { index, track ->
                            TrackRow(track, { onPlay(showing, index) }, track.uri == player.track?.uri, player.playing,
                                opening = track.uri == openingUri) {
                                    TrackMenu(track, track.uri in favorites, onFavorite, onPlayNext, onAdd)
                                }
                            }
                        }
                    }
                }
            }
            if (!showMusicFeature && !video && player.track?.video == false) {
                MiniPlayer(
                    player, onToggle, { controller?.seekToPreviousMediaItem() }, { controller?.seekToNextMediaItem() },
                    Modifier.padding(vertical = 8.dp), onOpenPlayer, playbackProgress(controller, player.playing),
                    onToggleShuffle = onToggleShuffle,
                    onToggleMute = onToggleMute,
                )
            }
        }
    }
}

@Composable
private fun LibraryToolbar(
    title: String, count: String, filters: List<LibraryFilter>, selected: LibraryFilter,
    onFiltersBack: (() -> Unit)?, onFilter: (LibraryFilter) -> Unit, wide: Boolean,
    action: (@Composable () -> Unit)?,
) {
    Column(Modifier.fillMaxWidth().padding(top = 11.dp, bottom = 9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onFiltersBack != null) CarIcon("Gruplara dön", Icons.AutoMirrored.Rounded.ArrowBack, onFiltersBack)
            Column(Modifier.weight(1f)) {
                Text(title, color = MediaText, fontWeight = FontWeight.Bold, fontSize = if (wide) 33.sp else 24.sp,
                    letterSpacing = (-0.7).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(count, color = MediaMuted, fontSize = 13.sp)
            }
            if (wide) LibraryFilters(filters, selected, onFilter, Modifier.widthIn(max = 450.dp))
            if (action != null) {
                Spacer(Modifier.width(8.dp))
                action()
            }
        }
        if (!wide) LibraryFilters(filters, selected, onFilter, Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun LibraryFilters(filters: List<LibraryFilter>, selected: LibraryFilter,
                           onFilter: (LibraryFilter) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        filters.forEach { option ->
            val active = selected == option
            Surface(
                selected = active, onClick = { onFilter(option) }, shape = RoundedCornerShape(10.dp),
                modifier = Modifier.heightIn(min = 46.dp),
                color = if (active) MediaSelection else Color.Transparent,
            ) {
                Box(Modifier.padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
                    Text(option.label, color = if (active) MediaAccent else MediaMuted,
                        fontSize = 13.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun VideoCard(track: Track, onPlay: () -> Unit, actions: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        VideoArt(track, Modifier.fillMaxWidth().aspectRatio(16f / 9), onPlay)
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).clickable(onClickLabel = "Oynat", onClick = onPlay).padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(track.title, color = MediaText, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp)
                val detail = track.libraryDetail()
                if (detail.isNotBlank()) Text(detail, color = MediaMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            actions()
        }
    }
}

@Composable
private fun VideoArt(track: Track, modifier: Modifier, onPlay: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(modifier.clip(shape).clickable(onClickLabel = "Oynat", onClick = onPlay).border(1.dp, MediaLine, shape)) {
        MediaArtwork(track, Modifier.fillMaxSize(), expanded = true)
        if (track.duration > 0) {
            Text(durationLabel(track.duration), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.align(Alignment.BottomEnd).padding(9.dp)
                    .background(Color(0xE619181C), RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 4.dp))
        }
    }
}

@Composable
private fun MusicFeature(track: Track, player: PlayerView, controller: MediaController?, onToggle: () -> Unit,
                         onOpenPlayer: () -> Unit, shuffled: Boolean, onToggleShuffle: () -> Unit,
                         muted: Boolean, onToggleMute: () -> Unit, modifier: Modifier) {
    val current = player.track?.takeUnless { it.video }
    Column(
        modifier.fillMaxHeight().padding(bottom = 14.dp).clip(CardShape)
            .background(MediaTile).border(1.dp, MediaLine, CardShape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Column measures the controls first, leaving only the available height for the cover.
        BoxWithConstraints(Modifier.weight(1f, fill = false).fillMaxWidth(), contentAlignment = Alignment.Center) {
            MediaArtwork(track, Modifier.size(minOf(maxWidth, maxHeight)).clip(RoundedCornerShape(14.dp)),
                expanded = true)
        }
        if (current != null) {
            HorizontalDivider(color = MediaLine)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(
                onClickLabel = "Oynatıcıyı aç", onClick = onOpenPlayer,
            ).padding(vertical = 5.dp)) {
                Text(current.title, color = MediaText, fontWeight = FontWeight.Bold, fontSize = 19.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (current.artist.isNotBlank()) Text(current.artist, color = MediaMuted, fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            MusicSeekBar(controller, player)
        }
        val playing = current != null && player.playing
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically) {
            ShuffleControl(shuffled, onToggleShuffle)
            CarIcon("Önceki parça", Icons.Rounded.SkipPrevious, { controller?.seekToPreviousMediaItem() }, current != null && player.previous)
            CarIcon(if (playing) "Duraklat" else "Oynat", if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                onToggle, prominent = true, accent = MediaAction, size = 55.dp)
            CarIcon("Sonraki parça", Icons.Rounded.SkipNext, { controller?.seekToNextMediaItem() }, current != null && player.next)
            MuteControl(muted, onToggleMute)
        }
    }
}

@Composable
private fun LibraryEmpty(icon: ImageVector, title: String, detail: String, primaryLabel: String?,
                         onPrimary: () -> Unit, secondary: (() -> Unit)? = null) {
    Column(
        Modifier.widthIn(max = 500.dp).fillMaxWidth().verticalScroll(rememberScrollState())
            .background(MediaTile, CardShape).border(1.dp, MediaLine, CardShape).padding(21.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(52.dp).background(MediaSelection, RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MediaAccent, modifier = Modifier.size(27.dp))
        }
        Text(title, color = MediaText, fontWeight = FontWeight.Bold, fontSize = 23.sp, textAlign = TextAlign.Center)
        Text(detail, color = MediaMuted, textAlign = TextAlign.Center)
        if (primaryLabel != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            MediaButton(primaryLabel, null, onPrimary)
            if (secondary != null) TextButton(onClick = secondary) { Text("Dosya ekle", color = MediaAccent) }
        }
    }
}

@Composable
internal fun MediaButton(label: String, icon: ImageVector?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick, shape = RoundedCornerShape(12.dp), modifier = modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MediaAction, contentColor = MediaText),
    ) {
        if (icon != null) {
            Icon(icon, null, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private fun Track.libraryDetail(): String = listOf(artist, album).filter { it.isNotBlank() }.joinToString(" · ")
    .ifBlank { folder.trimEnd('/').substringAfterLast('/') }


@Composable
private fun TrackRow(track: Track, onClick: () -> Unit, current: Boolean = false, playing: Boolean = false, opening: Boolean = false,
                     actions: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(if (current || opening) MediaSelection else MediaTile)
        .padding(start = 8.dp, end = 3.dp, top = 3.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clickable(onClick = onClick).heightIn(min = 59.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(49.dp).clip(RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                MediaArtwork(track, Modifier.fillMaxSize())
                if (opening) {
                    CircularProgressIndicator(Modifier.size(27.dp), color = MediaAccent, strokeWidth = 2.dp)
                } else if (current) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f)), contentAlignment = Alignment.Center) {
                        Icon(if (playing) Icons.Rounded.GraphicEq else Icons.Rounded.Pause,
                            contentDescription = if (playing) "Şimdi çalıyor" else "Duraklatıldı",
                            tint = MediaAccent, modifier = Modifier.size(22.dp))
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Text(track.title, color = if (current) MediaAccent else MediaText, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                val subtitle = track.libraryDetail()
                if (subtitle.isNotBlank()) Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MediaMuted, fontSize = 13.sp)
            }
            if (track.duration > 0) Text(durationLabel(track.duration), color = MediaMuted, fontSize = 13.sp,
                style = TextStyle(fontFeatureSettings = "tnum"))
        }
        actions()
    }
}

@Composable
private fun TrackMenu(track: Track, favorite: Boolean, onFavorite: (Track) -> Unit,
                      onPlayNext: (Track) -> Unit, onAdd: (Track) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        CarIcon("Dosya seçenekleri", Icons.Rounded.MoreVert, { expanded = true })
        DropdownMenu(expanded, { expanded = false }) {
            if (!track.video) DropdownMenuItem(
                text = { Text("Sırada Çal") }, onClick = { expanded = false; onPlayNext(track) },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null) },
            )
            DropdownMenuItem(text = { Text("Listeye ekle") }, onClick = { expanded = false; onAdd(track) },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) })
            DropdownMenuItem(text = { Text(if (favorite) "Favoriden çıkar" else "Favoriye ekle") },
                onClick = { expanded = false; onFavorite(track) },
                leadingIcon = { Icon(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null) })
        }
    }
}

@Composable
internal fun ListsScreen(lists: List<PlaylistContents>, pins: Set<Long>, onOpen: (PlaylistContents) -> Unit,
                         onCreate: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageHeading("Oynatma listeleri") {
            MediaButton("Yeni liste", Icons.Rounded.Add, onCreate)
        }
        if (lists.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                LibraryEmpty(Icons.AutoMirrored.Rounded.QueueMusic, "İlk listeni oluştur",
                    "Müzik veya video dosyalarını daha sonra listene ekleyebilirsin.", "Yeni liste", onCreate)
            }
        } else {
            LazyVerticalGrid(
                GridCells.Adaptive(238.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                gridItemsIndexed(lists, key = { _, list -> list.list.id }) { _, list ->
                    val detail = if (list.list.video) "${list.entries.size} video" else "${list.entries.size} parça"
                    val icon = when {
                        list.list.id in pins -> Icons.Rounded.PushPin
                        list.list.video -> Icons.Rounded.VideoLibrary
                        else -> Icons.AutoMirrored.Rounded.QueueMusic
                    }
                    ShortcutTile(list.list.name, detail, icon, Modifier.fillMaxWidth()) { onOpen(list) }
                }
            }
        }
    }
}

@Composable
internal fun PlaylistScreen(
    list: PlaylistContents, pinned: Boolean, onBack: () -> Unit, onPlay: (Int) -> Unit, onShuffle: () -> Unit,
    onRename: () -> Unit, onPin: () -> Unit, onEntry: (Track, Int?) -> Unit,
) {
    val tracks = list.tracks
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            PageHeading(list.list.name, onBack = onBack) {
                if (!list.list.video) CarIcon(
                    if (pinned) "Saat ekranından kaldır" else "Saat ekranına sabitle",
                    Icons.Rounded.PushPin, onPin, prominent = pinned,
                )
                CarIcon("Listeyi düzenle", Icons.Rounded.Edit, onRename)
            }
        }
        if (tracks.isEmpty()) item {
            EmptyPanel("Liste henüz boş", "Kitaplıktaki dosya menüsünden bu listeye ekleme yapabilirsiniz.")
        } else item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!list.list.video) MediaButton("Oynat", Icons.Rounded.PlayArrow, { onPlay(0) })
                MediaButton("Karışık çal", Icons.Rounded.Shuffle, onShuffle)
            }
        }
        items(tracks, key = { it.uri }) { track ->
            val index = tracks.indexOfFirst { it.uri == track.uri }
            TrackRow(track, { onPlay(index) }) {
                var expanded by remember { mutableStateOf(false) }
                Box {
                    CarIcon("Liste öğesi seçenekleri", Icons.Rounded.MoreVert, { expanded = true })
                    DropdownMenu(expanded, { expanded = false }) {
                        DropdownMenuItem(text = { Text("Yukarı taşı") }, enabled = index > 0,
                            onClick = { expanded = false; onEntry(track, -1) })
                        DropdownMenuItem(text = { Text("Aşağı taşı") }, enabled = index < tracks.lastIndex,
                            onClick = { expanded = false; onEntry(track, 1) })
                        DropdownMenuItem(text = { Text("Listeden çıkar") },
                            onClick = { expanded = false; onEntry(track, null) })
                    }
                }
            }
        }
    }
}

@Composable
internal fun ChooseListDialog(lists: List<PlaylistContents>, onDismiss: () -> Unit,
                              onCreate: () -> Unit, onChoose: (Long) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Listeye ekle") },
        text = {
            if (lists.isEmpty()) Text("Bu dosya türü için henüz bir listen yok.")
            else LazyColumn(Modifier.heightIn(max = 170.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(lists, key = { it.list.id }) { list ->
                    ShortcutTile(list.list.name, "", Icons.AutoMirrored.Rounded.PlaylistAdd, Modifier.fillMaxWidth()) {
                        onChoose(list.list.id)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onCreate) { Text("Yeni liste") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
internal fun EditListDialog(editor: ListEditor, onDismiss: () -> Unit, onSave: (String, Boolean) -> Unit,
                            onDelete: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(editor.list?.name.orEmpty()) }
    var video by rememberSaveable { mutableStateOf(editor.list?.video ?: editor.initialTrack?.video ?: false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    if (confirmDelete) {
        AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Liste silinsin mi?") },
            text = { Text("Müzik ve video dosyaların cihazda kalır.") },
            confirmButton = { TextButton(onClick = onDelete) { Text("Listeyi sil") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") } },
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(if (editor.list == null) "Yeni liste" else "Listeyi düzenle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    OutlinedTextField(name, { if (it.length <= 80) name = it }, singleLine = true,
                        label = { Text("Liste adı") })
                    if (editor.list == null && editor.initialTrack == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !video, onClick = { video = false }, label = { Text("Müzik") })
                        FilterChip(selected = video, onClick = { video = true }, label = { Text("Video") })
                    }
                    if (editor.list != null) TextButton(onClick = { confirmDelete = true }) { Text("Listeyi sil") }
                }
            },
            confirmButton = {
                TextButton(onClick = { onSave(name.trim(), video) }, enabled = name.isNotBlank()) { Text("Kaydet") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
        )
    }
}

internal fun durationLabel(milliseconds: Long): String {
    val total = milliseconds.coerceAtLeast(0) / 1000
    val hours = total / 3600
    val minutes = (total / 60) % 60
    val seconds = total % 60
    return if (hours > 0) "%d:%02d:%02d".format(Turkish, hours, minutes, seconds)
    else "%d:%02d".format(Turkish, minutes, seconds)
}

