package com.carmobile.app

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

val Turkish = Locale.forLanguageTag("tr-TR")

data class Track(
    val uri: String,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val folder: String = "",
    val duration: Long = 0,
    val video: Boolean = false,
) {
    fun mediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(uri)
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist.ifBlank { null })
                .setAlbumTitle(album.ifBlank { null })
                .setMediaType(if (video) MediaMetadata.MEDIA_TYPE_VIDEO else MediaMetadata.MEDIA_TYPE_MUSIC)
                .build()
        ).build()

    companion object {
        fun fromItem(item: MediaItem) = Track(
            uri = item.mediaId,
            title = item.mediaMetadata.title?.toString() ?: "Bilinmeyen dosya",
            artist = item.mediaMetadata.artist?.toString().orEmpty(),
            album = item.mediaMetadata.albumTitle?.toString().orEmpty(),
            video = item.isVideo,
        )
    }
}

val MediaItem.isVideo: Boolean
    get() = mediaMetadata.mediaType == MediaMetadata.MEDIA_TYPE_VIDEO

@Entity(tableName = "imports")
data class ImportedTrack(@PrimaryKey val id: String, @Embedded val track: Track)

@Entity(tableName = "playlists")
data class Playlist(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val video: Boolean)

@Entity(
    tableName = "playlist_entries",
    primaryKeys = ["playlistId", "uri"],
    foreignKeys = [ForeignKey(entity = Playlist::class, parentColumns = ["id"], childColumns = ["playlistId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("playlistId")],
)
data class PlaylistEntry(val playlistId: Long, val position: Int, @Embedded val track: Track)

data class PlaylistContents(
    @Embedded val list: Playlist,
    @Relation(parentColumn = "id", entityColumn = "playlistId") val entries: List<PlaylistEntry>,
) {
    val tracks get() = entries.sortedBy { it.position }.map { it.track }
}

@Entity(tableName = "favorites")
data class FavoriteTrack(@PrimaryKey val id: String, @Embedded val track: Track)

@Entity(tableName = "pinned_lists", foreignKeys = [
    ForeignKey(entity = Playlist::class, parentColumns = ["id"], childColumns = ["id"], onDelete = ForeignKey.CASCADE)
])
data class PinnedList(@PrimaryKey val id: Long)

@Entity(tableName = "playback")
data class PlaybackState(
    @PrimaryKey val id: Int = 1,
    val queue: String,
    val index: Int,
    val position: Long,
    val repeatMode: Int,
    val shuffled: Boolean,
) {
    fun items(): List<Track> = runCatching {
        val array = JSONArray(queue)
        List(array.length()) { index ->
            val item = array.getJSONObject(index)
            Track(item.getString("uri"), item.getString("title"), item.optString("artist"), item.optString("album"))
        }
    }.getOrDefault(emptyList())

    companion object {
        fun encode(items: List<MediaItem>): String = JSONArray().apply {
            items.map(Track::fromItem).forEach { track ->
                put(JSONObject().put("uri", track.uri).put("title", track.title)
                    .put("artist", track.artist).put("album", track.album))
            }
        }.toString()
    }
}

@Entity(tableName = "video_positions")
data class VideoPosition(@PrimaryKey val uri: String, val position: Long)

@Dao
abstract class LibraryDao {
    @Query("SELECT * FROM imports") abstract fun imports(): Flow<List<ImportedTrack>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun importTracks(tracks: List<ImportedTrack>)
    @Transaction
    @Query("SELECT * FROM playlists ORDER BY id")
    abstract fun playlists(): Flow<List<PlaylistContents>>
    @Insert abstract suspend fun create(list: Playlist): Long
    @Query("UPDATE playlists SET name = :name WHERE id = :id") abstract suspend fun rename(id: Long, name: String)
    @Query("DELETE FROM playlists WHERE id = :id") abstract suspend fun delete(id: Long)
    @Query("SELECT * FROM playlist_entries WHERE playlistId = :id ORDER BY position")
    abstract suspend fun entries(id: Long): List<PlaylistEntry>
    @Query("DELETE FROM playlist_entries WHERE playlistId = :id") abstract suspend fun clearEntries(id: Long)
    @Insert abstract suspend fun insertEntries(entries: List<PlaylistEntry>)
    @Query("SELECT * FROM playlists WHERE id = :id") abstract suspend fun playlist(id: Long): Playlist?

    @Transaction
    open suspend fun addToList(id: Long, track: Track) {
        val list = playlist(id) ?: return
        val entries = entries(id)
        if (list.video == track.video && entries.none { it.track.uri == track.uri }) {
            insertEntries(listOf(PlaylistEntry(id, (entries.lastOrNull()?.position ?: -1) + 1, track)))
        }
    }

    @Transaction
    open suspend fun changeEntry(id: Long, uri: String, step: Int?) {
        val entries = entries(id).toMutableList()
        val index = entries.indexOfFirst { it.track.uri == uri }
        if (index < 0) return
        val destination = step?.let { index + it }
        if (destination != null && destination !in entries.indices) return
        val entry = entries.removeAt(index)
        if (destination != null) entries.add(destination, entry)
        clearEntries(id)
        insertEntries(entries.mapIndexed { position, item -> item.copy(position = position) })
    }

    @Query("SELECT * FROM favorites") abstract fun favorites(): Flow<List<FavoriteTrack>>
    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE id = :id)") abstract suspend fun isFavorite(id: String): Boolean
    @Insert abstract suspend fun insertFavorite(track: FavoriteTrack)
    @Query("DELETE FROM favorites WHERE id = :id") abstract suspend fun removeFavorite(id: String)

    @Transaction
    open suspend fun toggleFavorite(track: Track) {
        if (isFavorite(track.uri)) removeFavorite(track.uri)
        else insertFavorite(FavoriteTrack(track.uri, track))
    }

    @Query("SELECT * FROM pinned_lists ORDER BY id") abstract fun pins(): Flow<List<PinnedList>>
    @Query("SELECT * FROM pinned_lists ORDER BY id") abstract suspend fun currentPins(): List<PinnedList>
    @Insert abstract suspend fun insertPin(pin: PinnedList)
    @Query("DELETE FROM pinned_lists WHERE id = :id") abstract suspend fun removePin(id: Long)

    @Transaction
    open suspend fun togglePin(id: Long): Boolean {
        val pins = currentPins()
        if (pins.any { it.id == id }) {
            removePin(id)
            return true
        }
        if (pins.size >= 2 || playlist(id)?.video != false) return false
        insertPin(PinnedList(id))
        return true
    }

    @Query("SELECT * FROM playback WHERE id = 1") abstract fun playback(): Flow<PlaybackState?>
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun savePlayback(state: PlaybackState)
    @Query("SELECT position FROM video_positions WHERE uri = :uri") abstract suspend fun videoPosition(uri: String): Long?
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun saveVideo(position: VideoPosition)
}

@Database(
    entities = [ImportedTrack::class, Playlist::class, PlaylistEntry::class, FavoriteTrack::class,
        PinnedList::class, PlaybackState::class, VideoPosition::class],
    version = 1,
    exportSchema = false,
)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun library(): LibraryDao
}

class CarMobileApplication : android.app.Application() {
    val database by lazy { Room.databaseBuilder(this, LibraryDatabase::class.java, "carmobile.db").build() }
}

class MediaCatalog(private val context: Context) {
    @Suppress("InlinedApi")
    suspend fun scan(): List<Track> = withContext(Dispatchers.IO) {
        val volumes = if (Build.VERSION.SDK_INT >= 29) MediaStore.getExternalVolumeNames(context)
        else setOf("external")
        volumes.flatMap { volume ->
            read(MediaStore.Audio.Media.getContentUri(volume), false) +
                read(MediaStore.Video.Media.getContentUri(volume), true)
        }
    }

    private fun read(collection: Uri, video: Boolean): List<Track> = runCatching {
        val folderColumn = if (Build.VERSION.SDK_INT >= 29) "relative_path" else "_data"
        val columns = mutableListOf("_id", "title", "_display_name", "duration", folderColumn)
        if (!video) columns += listOf("artist", "album")
        val resolver = context.contentResolver
        resolver.query(collection, columns.toTypedArray(), null, null, null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val folder = cursor.getString(4).orEmpty()
                    add(Track(
                        uri = ContentUris.withAppendedId(collection, id).toString(),
                        title = cursor.getString(1)?.takeIf { it.isNotBlank() }
                            ?: cursor.getString(2) ?: "Bilinmeyen dosya",
                        artist = if (video) "" else cursor.getString(5).mediaLabel(),
                        album = if (video) "" else cursor.getString(6).mediaLabel(),
                        folder = if (Build.VERSION.SDK_INT >= 29) folder.trimEnd('/') else folder.substringBeforeLast('/', ""),
                        duration = cursor.getLong(3),
                        video = video,
                    ))
                }
            }
        }.orEmpty()
    }.getOrDefault(emptyList())

    suspend fun import(files: List<Uri>): List<ImportedTrack> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        files.distinct().mapNotNull { uri ->
            runCatching {
                val mime = resolver.getType(uri).orEmpty()
                val video = mime.startsWith("video/")
                if (!video && !mime.startsWith("audio/")) return@runCatching null
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val name = resolver.query(uri, arrayOf("_display_name"), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                }
                val retriever = MediaMetadataRetriever()
                val track = try {
                    runCatching { retriever.setDataSource(context, uri) }
                    fun metadata(key: Int) = runCatching { retriever.extractMetadata(key) }.getOrNull()
                    Track(
                        uri = uri.toString(),
                        title = metadata(MediaMetadataRetriever.METADATA_KEY_TITLE).mediaLabel()
                            .ifBlank { name ?: "Bilinmeyen dosya" },
                        artist = metadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).mediaLabel(),
                        album = metadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).mediaLabel(),
                        folder = "Eklenen dosyalar",
                        duration = metadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0,
                        video = video,
                    )
                } finally {
                    runCatching { retriever.release() }
                }
                ImportedTrack(track.uri, track)
            }.getOrNull()
        }
    }

    suspend fun available(tracks: List<Track>): List<Track> = withContext(Dispatchers.IO) {
        tracks.filter { track ->
            ensureActive()
            canRead(track)
        }
    }

    suspend fun firstAvailable(tracks: List<Track>): Track? = withContext(Dispatchers.IO) {
        tracks.firstOrNull { track ->
            ensureActive()
            canRead(track)
        }
    }

    private fun canRead(track: Track): Boolean = runCatching {
        context.contentResolver.openFileDescriptor(Uri.parse(track.uri), "r")?.use { true } ?: false
    }.getOrDefault(false)
}

private fun String?.mediaLabel() = this?.takeUnless { it == "<unknown>" }.orEmpty()

