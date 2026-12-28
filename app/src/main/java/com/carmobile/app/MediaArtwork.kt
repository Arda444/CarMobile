package com.carmobile.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private val thumbnails = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
}
private val thumbnailWorkers = Semaphore(3)

@Composable
internal fun MediaArtwork(track: Track?, modifier: Modifier = Modifier, expanded: Boolean = false) {
    val context = LocalContext.current.applicationContext
    val bitmap by produceState<Bitmap?>(null, track?.uri) {
        value = null
        value = track?.let { loadArtwork(context, it) }
    }
    Box(modifier.background(Tile), contentAlignment = Alignment.Center) {
        val artwork = bitmap
        if (artwork == null) {
            val tint = if (expanded) CoverBackdrop(track) else Mint
            Icon(if (track?.video == true) Icons.Rounded.PlayCircle else Icons.Rounded.MusicNote,
                contentDescription = null, tint = tint, modifier = Modifier.size(if (expanded) 43.dp else 26.dp))
        } else {
            Image(artwork.asImageBitmap(), contentDescription = null,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

private val coverTints = listOf(Color(0xFFA9C9BC), Color(0xFFE9AC97), Color(0xFFDDB78A), Color(0xFFB5C4DF))

@Composable
private fun CoverBackdrop(track: Track?): Color {
    val tint = coverTints[Math.floorMod(track?.uri.hashCode(), coverTints.size)]
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Brush.linearGradient(listOf(tint.copy(alpha = .35f), MediaBackground)))
        val radius = size.minDimension * .16f
        for (ring in 1..6) {
            drawCircle(
                color = tint.copy(alpha = .24f - ring * .023f),
                radius = radius * ring,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
        drawCircle(color = Color(0x70201928), radius = radius * 1.48f)
    }
    return tint
}

private suspend fun loadArtwork(context: Context, track: Track): Bitmap? =
    withContext(Dispatchers.IO) {
        thumbnailWorkers.withPermit {
            thumbnails.get(track.uri)?.let { return@withPermit it }
            val uri = Uri.parse(track.uri)
            val bitmap = if (track.video && Build.VERSION.SDK_INT >= 29) {
                runCatching { context.contentResolver.loadThumbnail(uri, Size(480, 270), null) }.getOrNull()
            } else null
            val artwork = bitmap ?: runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    if (track.video) {
                        retriever.getScaledFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 480, 270)
                    } else {
                        retriever.embeddedPicture?.let { bytes ->
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                            val sampleSize = (maxOf(bounds.outHeight, bounds.outWidth) / 280).coerceAtLeast(1)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
                                inSampleSize = Integer.highestOneBit(sampleSize)
                            })
                        }
                    }
                } finally {
                    retriever.release()
                }
            }.getOrNull()
            artwork?.also { thumbnails.put(track.uri, it) }
        }
    }

