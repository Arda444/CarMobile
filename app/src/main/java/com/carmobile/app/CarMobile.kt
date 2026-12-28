package com.carmobile.app

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.Collator
import java.time.ZonedDateTime

internal enum class Section { HOME, MUSIC, VIDEOS, LISTS, MAP, GPS }

internal data class PlayerView(
    val track: Track? = null,
    val playing: Boolean = false,
    val previous: Boolean = false,
    val next: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val shuffled: Boolean = false,
    val muted: Boolean = false,
)

@Composable
@UnstableApi
internal fun CarMobile(activity: MainActivity) {
    val app = activity.application as CarMobileApplication
    val dao = remember { app.database.library() }
    val catalog = remember { MediaCatalog(app) }
    val preferences = remember { app.getSharedPreferences("panel", 0) }
    val controller = activity.controller
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var section by rememberSaveable { mutableStateOf(Section.HOME) }
    var mediaSearch by rememberSaveable { mutableStateOf("") }
    var selectedList by rememberSaveable { mutableStateOf<Long?>(null) }
    val clock = section == Section.HOME || section == Section.MAP
    var videoOpen by rememberSaveable { mutableStateOf(false) }
    var musicOpen by rememberSaveable { mutableStateOf(false) }
    var night by rememberSaveable { mutableStateOf(preferences.getBoolean("night", false)) }
    var wallpaper by remember {
        val saved = preferences.getString("clockWallpaper", null)
        mutableStateOf(ClockWallpaper.entries.firstOrNull { it.name == saved } ?: ClockWallpaper.C200_LAKE)
    }
    var refresh by remember { mutableIntStateOf(0) }
    var scanned by remember { mutableStateOf<List<Track>>(emptyList()) }
    var scanning by remember { mutableStateOf(true) }
    var editingList by remember { mutableStateOf<ListEditor?>(null) }
    var addingToList by remember { mutableStateOf<Track?>(null) }
    var playJob by remember { mutableStateOf<Job?>(null) }
    var playbackRequest by remember { mutableLongStateOf(0) }
    var openingTrack by remember { mutableStateOf<Track?>(null) }
    var idleMusicShuffle by rememberSaveable { mutableStateOf(false) }
    var videoShuffle by rememberSaveable { mutableStateOf(false) }
    var idleMusicMuted by rememberSaveable { mutableStateOf(false) }
    var audibleMusicVolume by rememberSaveable { mutableFloatStateOf(1f) }

    val imported by remember { dao.imports() }.collectAsStateWithLifecycle(emptyList())
    val lists by remember { dao.playlists() }.collectAsStateWithLifecycle(emptyList())
    val favorites by remember { dao.favorites() }.collectAsStateWithLifecycle(emptyList())
    val pins by remember { dao.pins() }.collectAsStateWithLifecycle(emptyList())
    val lastPlayback by remember { dao.playback() }.collectAsStateWithLifecycle(null)
    val savedTrack = remember(lastPlayback?.queue, lastPlayback?.index) {
        lastPlayback?.let { saved -> saved.items().getOrNull(saved.index) }
    }
    var canResume by remember { mutableStateOf(false) }
    val favoritesById = remember(favorites) { favorites.mapTo(mutableSetOf()) { it.id } }
    val selected = lists.firstOrNull { it.list.id == selectedList }
    val pinned = pins.mapNotNull { pin -> lists.firstOrNull { it.list.id == pin.id } }
    val tracks = remember(scanned, imported) {
        val sort = Collator.getInstance(Turkish)
        (scanned + imported.map { it.track }).distinctBy { it.uri }
            .sortedWith { a, b -> sort.compare(a.title, b.title) }
    }
    fun tell(message: String) {
        scope.launch { snackbar.showSnackbar(message, withDismissAction = true) }
    }

    val permissionPicker = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        if (files.isNotEmpty()) scope.launch {
            val added = catalog.import(files)
            dao.importTracks(added)
            when {
                added.isEmpty() -> tell("Seçilen dosyalar eklenemedi.")
                added.size < files.size -> tell("${added.size} dosya eklendi. Bazı dosyalar açılamadı.")
                else -> tell("${added.size} dosya eklendi.")
            }
        }
    }

    LaunchedEffect(activity.resumes, refresh) {
        scanning = true
        scanned = catalog.scan()
        scanning = false
    }
    LaunchedEffect(savedTrack, activity.resumes, refresh, clock) {
        canResume = clock && savedTrack != null && catalog.available(listOf(savedTrack)).isNotEmpty()
    }

    val panelVisible = activity.foreground && clock

    fun nextWallpaper() {
        val wallpapers = ClockWallpaper.entries
        wallpaper = wallpapers[(wallpaper.ordinal + 1) % wallpapers.size]
        preferences.edit().putString("clockWallpaper", wallpaper.name).apply()
    }

    LaunchedEffect(panelVisible, wallpaper) {
        if (panelVisible) {
            delay(30_000L)
            nextWallpaper()
        }
    }

    var player by remember(controller) { mutableStateOf(controller.view()) }
    val currentTell by rememberUpdatedState<(String) -> Unit>(::tell)
    DisposableEffect(controller) {
        val listener = object : Player.Listener {
            override fun onEvents(playerInstance: Player, events: Player.Events) {
                player = controller.view()
                if (openingTrack?.uri == playerInstance.currentMediaItem?.mediaId &&
                    playerInstance.playbackState == Player.STATE_READY
                ) openingTrack = null
            }

            override fun onPlayerError(error: PlaybackException) {
                if (openingTrack?.uri == controller?.currentMediaItem?.mediaId) openingTrack = null
                currentTell("Dosya oynatılamadı. Erişimi ve dosya biçimini kontrol edin.")
            }
        }
        controller?.addListener(listener)
        player = controller.view()
        onDispose { controller?.removeListener(listener) }
    }

    fun togglePlayback() {
        controller?.let {
            when {
                it.playerError != null -> { it.prepare(); it.play() }
                it.playbackState == Player.STATE_ENDED -> { it.seekToDefaultPosition(); it.play() }
                it.playWhenReady -> it.pause()
                else -> it.play()
            }
        }
    }

    fun toggleMusicShuffle() {
        if (controller?.currentMediaItem?.isVideo == false) {
            val enabled = !controller.shuffleModeEnabled
            controller.shuffleModeEnabled = enabled
            idleMusicShuffle = enabled
        } else {
            idleMusicShuffle = !idleMusicShuffle
        }
    }

    fun toggleMusicMute() {
        val playback = controller ?: return
        val currentIsVideo = playback.currentMediaItem?.isVideo
        val wasMuted = if (currentIsVideo == false) playback.volume == 0f else idleMusicMuted
        if (!wasMuted && currentIsVideo != true && playback.volume > 0f) audibleMusicVolume = playback.volume
        idleMusicMuted = !wasMuted
        if (currentIsVideo != true) playback.volume = if (idleMusicMuted) 0f else audibleMusicVolume
    }

    fun play(items: List<Track>, index: Int = 0, position: Long = 0,
             repeat: Int = Player.REPEAT_MODE_OFF, shuffle: Boolean? = null, randomStart: Boolean = false) {
        val playerController = controller ?: run {
            tell("Oynatıcı hazırlanıyor.")
            return
        }
        val chosen = items.getOrNull(index) ?: run { tell("Çalınacak dosya yok."); return }
        playJob?.cancel()
        val request = ++playbackRequest
        val queue = items.filter { it.video == chosen.video }
        val candidates = if (randomStart) queue.shuffled() else listOf(chosen)
        openingTrack = candidates.firstOrNull()
        playJob = scope.launch {
            var submitted = false
            val first = try {
                val start = catalog.firstAvailable(candidates)
                if (!activity.foreground) return@launch
                if (start == null) {
                    tell("Dosya bulunamadı veya erişim izni yok.")
                    return@launch
                }
                openingTrack = start
                val startPosition = when {
                    randomStart -> 0
                    start.video -> dao.videoPosition(start.uri) ?: 0
                    else -> position
                }
                if (!activity.foreground) return@launch
                videoOpen = start.video
                val currentIsVideo = playerController.currentMediaItem?.isVideo
                if (start.video && currentIsVideo != true) {
                    idleMusicMuted = playerController.volume == 0f
                    if (idleMusicMuted) playerController.volume = audibleMusicVolume
                } else if (!start.video && currentIsVideo == true && idleMusicMuted) {
                    if (playerController.volume > 0f) audibleMusicVolume = playerController.volume
                    playerController.volume = 0f
                }
                if (start.video) {
                    videoShuffle = shuffle ?: videoShuffle
                } else {
                    idleMusicShuffle = shuffle ?: if (playerController.currentMediaItem?.isVideo == false) {
                        playerController.shuffleModeEnabled
                    } else idleMusicShuffle
                }
                playerController.shuffleModeEnabled = if (start.video) videoShuffle else idleMusicShuffle
                playerController.repeatMode = if (start.video) Player.REPEAT_MODE_OFF else repeat
                playerController.setMediaItems(queue.map(Track::mediaItem), queue.indexOf(start), startPosition)
                playerController.prepare()
                playerController.play()
                activity.touch()
                submitted = true
                start
            } finally {
                if (!submitted && playbackRequest == request) openingTrack = null
            }
            if (queue.size <= 1) return@launch
            delay(650)
            val remaining = queue.filterNot { it.uri == first.uri }
            val readable = catalog.available(remaining).mapTo(hashSetOf()) { it.uri }
            val missing = remaining.mapNotNullTo(hashSetOf()) { it.uri.takeUnless(readable::contains) }
            if (missing.isEmpty() || !playerController.isConnected) return@launch
            for (itemIndex in playerController.mediaItemCount - 1 downTo 0) {
                if (itemIndex != playerController.currentMediaItemIndex &&
                    playerController.getMediaItemAt(itemIndex).mediaId in missing
                ) playerController.removeMediaItem(itemIndex)
            }
            tell("Erişilemeyen dosyalar sıradan çıkarıldı.")
        }
    }

    fun playShuffled(items: List<Track>) {
        if (items.isNotEmpty()) play(items, shuffle = true, randomStart = true)
    }

    fun resumeMusic() {
        if (player.track?.video == false) {
            if (controller?.playWhenReady == false || controller?.playbackState == Player.STATE_ENDED ||
                controller?.playerError != null
            ) togglePlayback()
            return
        }
        val saved = lastPlayback ?: return
        val items = saved.items()
        if (items.isNotEmpty()) play(items, saved.index.coerceIn(items.indices), saved.position, saved.repeatMode, saved.shuffled)
    }

    fun playNext(track: Track) {
        if (track.video) return
        val playerController = controller ?: run { tell("Oynatıcı hazırlanıyor."); return }
        if (playerController.currentMediaItem?.isVideo != false) {
            play(listOf(track))
            return
        }
        scope.launch {
            if (catalog.available(listOf(track)).isEmpty()) {
                tell("Dosya bulunamadı veya erişim izni yok.")
                return@launch
            }
            if (!activity.foreground || playerController.currentMediaItem?.isVideo != false) return@launch
            val insertAt = playerController.currentMediaItemIndex + 1
            playerController.addMediaItem(insertAt, track.mediaItem())
            tell("Sıraya eklendi.")
        }
    }

    val journey = rememberJourney(activity, section == Section.GPS)

    fun showClock() {
        if (openingTrack?.video == true) {
            playJob?.cancel()
            openingTrack = null
        }
        if (controller?.currentMediaItem?.isVideo == true) controller.pause()
        section = Section.HOME
        selectedList = null
        videoOpen = false
        musicOpen = false
    }

    LaunchedEffect(activity.foreground, activity.interaction, player.playing, player.track?.video,
        section, videoOpen, editingList, addingToList) {
        if (activity.foreground && player.playing && player.track?.video == false &&
            !clock && section != Section.GPS && !videoOpen && editingList == null && addingToList == null
        ) {
            delay((30_000L - (SystemClock.elapsedRealtime() - activity.interaction)).coerceAtLeast(0))
            showClock()
        }
    }

    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(panelVisible) {
        if (panelVisible) {
            while (true) {
                now = ZonedDateTime.now()
                delay(60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
    }

    val fullVideo = videoOpen && !clock
    SideEffect {
        activity.display(
            keepAwake = activity.foreground && (player.playing || clock || fullVideo || section == Section.GPS),
            fullScreen = true,
            dimClock = panelVisible && night,
        )
    }
    DisposableEffect(activity) { onDispose { activity.display(false, false, false) } }

    fun back() {
        when {
            videoOpen -> { controller?.pause(); videoOpen = false }
            musicOpen -> musicOpen = false
            selectedList != null -> selectedList = null
            !clock -> showClock()
        }
    }
    fun openPanel(target: Section) {
        if (section != target) {
            mediaSearch = ""
            if (openingTrack?.video == true) {
                playJob?.cancel()
                openingTrack = null
            }
        }
        section = target
        musicOpen = false
        selectedList = null
        activity.touch()
    }
    BackHandler(!clock, ::back)

    fun setNight(enabled: Boolean) {
        night = enabled
        preferences.edit().putBoolean("night", enabled).apply()
    }

    Box(Modifier.fillMaxSize().background(Backdrop)) {
        when {
            clock -> ClockScreen(
                now, night, player,
                { setNight(!night) }, ::openPanel, ::togglePlayback,
                { controller?.seekToPreviousMediaItem() }, { controller?.seekToNextMediaItem() },
                onPlayer = {
                    mediaSearch = ""
                    openPanel(Section.MUSIC)
                },
                pinned = pinned,
                onPlayList = { playShuffled(it.tracks) },
                onResume = ::resumeMusic,
                resumeTrack = savedTrack.takeIf { canResume },
                wallpaper = wallpaper,
                onChangeWallpaper = ::nextWallpaper,
            )
            fullVideo -> VideoScreen(controller, player, ::back, ::showClock, ::togglePlayback,
                onToggleShuffle = {
                    controller?.let {
                        videoShuffle = !it.shuffleModeEnabled
                        it.shuffleModeEnabled = videoShuffle
                    }
                },
            )
            musicOpen && player.track?.video == false -> MediaDockLayout(
                ::openPanel, wallpaper,
            ) {
                MusicScreen(controller, player, ::back, ::togglePlayback,
                    onToggleShuffle = ::toggleMusicShuffle,
                    onToggleMute = ::toggleMusicMute,
                    onFavorite = { scope.launch { dao.toggleFavorite(it) } },
                    favorited = player.track?.uri?.let(favoritesById::contains) == true,
                )
            }
            section == Section.GPS -> MediaDockLayout(::openPanel, wallpaper) {
                JourneyScreen(journey, ::showClock)
            }
            else -> MediaDockLayout(
                ::openPanel, wallpaper,
            ) {
                Dashboard(
                    section = section,
                    onHome = ::showClock,
                    mediaSearch = mediaSearch,
                    onSearch = { mediaSearch = it },
                    player = player,
                    controller = controller,
                    controllerFailed = activity.controllerFailed,
                    onReconnect = activity::connectPlayer,
                    onPlayPause = {
                        if (player.track?.video == true) videoOpen = true else togglePlayback()
                    },
                    onPrevious = { controller?.seekToPreviousMediaItem() },
                    onNext = { controller?.seekToNextMediaItem() },
                    onOpenPlayer = {
                        if (player.track?.video == true) videoOpen = true else musicOpen = true
                    },
                ) {
                    when (section) {
                        Section.HOME, Section.MAP, Section.GPS -> Unit
                        Section.MUSIC, Section.VIDEOS -> {
                            val video = section == Section.VIDEOS
                            val permissions = activity.mediaPermissions(video)
                            val granted = permissions.any(activity::allowed)
                            val partial = video && granted && !activity.allowed(permissions.first())
                            LibraryScreen(
                                video, tracks.filter { it.video == video }, favoritesById, mediaSearch,
                                granted, partial, scanning, player, controller, openingTrack?.uri,
                                onPermission = { permissionPicker.launch(permissions) },
                                onImport = { importPicker.launch(arrayOf(if (video) "video/*" else "audio/*")) },
                                onPlay = { queue, index -> play(queue, index) },
                                onShuffle = ::playShuffled,
                                musicShuffled = if (player.track?.video == false) player.shuffled else idleMusicShuffle,
                                onToggleShuffle = ::toggleMusicShuffle,
                                musicMuted = if (player.track?.video == false) player.muted else idleMusicMuted,
                                onToggleMute = ::toggleMusicMute,
                                onToggle = ::togglePlayback,
                                onOpenPlayer = { musicOpen = true },
                                onFavorite = { scope.launch { dao.toggleFavorite(it) } },
                                onPlayNext = ::playNext,
                                onAdd = { addingToList = it },
                            )
                        }
                        Section.LISTS -> if (selected == null) {
                            ListsScreen(lists, pins.mapTo(mutableSetOf()) { it.id },
                                onOpen = { selectedList = it.list.id },
                                onCreate = { editingList = ListEditor() },
                            )
                        } else {
                            PlaylistScreen(
                                selected, pins.any { it.id == selected.list.id }, ::back,
                                onPlay = { play(selected.tracks, it) },
                                onShuffle = { playShuffled(selected.tracks) },
                                onRename = { editingList = ListEditor(selected.list) },
                                onPin = { scope.launch {
                                    if (!dao.togglePin(selected.list.id)) tell("Saat ekranına en fazla iki müzik listesi sabitlenebilir.")
                                } },
                                onEntry = { track, step -> scope.launch { dao.changeEntry(selected.list.id, track.uri, step) } },
                            )
                        }
                    }
                }
            }
        }

        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 8.dp))
    }

    addingToList?.let { track ->
        MediaTheme { ChooseListDialog(
            lists.filter { it.list.video == track.video },
            onDismiss = { addingToList = null },
            onCreate = { addingToList = null; editingList = ListEditor(initialTrack = track) },
            onChoose = { id ->
                scope.launch { dao.addToList(id, track); tell("Listeye eklendi.") }
                addingToList = null
            },
        ) }
    }
    editingList?.let { editor ->
        MediaTheme { EditListDialog(
            editor, onDismiss = { editingList = null },
            onSave = { name, video ->
                scope.launch {
                    val list = editor.list
                    if (list != null) dao.rename(list.id, name)
                    else {
                        val id = dao.create(Playlist(name = name, video = video))
                        editor.initialTrack?.let { dao.addToList(id, it) }
                    }
                }
                editingList = null
            },
            onDelete = {
                scope.launch { editor.list?.let { dao.delete(it.id) } }
                selectedList = null
                editingList = null
            },
        ) }
    }
}

internal data class ListEditor(val list: Playlist? = null, val initialTrack: Track? = null)

private fun MediaController?.view(): PlayerView = if (this == null) PlayerView() else PlayerView(
    track = currentMediaItem?.let(Track::fromItem),
    playing = isPlaying,
    previous = hasPreviousMediaItem(),
    next = hasNextMediaItem(),
    repeat = repeatMode,
    shuffled = shuffleModeEnabled,
    muted = volume == 0f,
)

