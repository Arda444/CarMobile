package com.carmobile.app

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.graphics.Cap
import org.mapsforge.core.graphics.Join
import org.mapsforge.core.graphics.Paint
import org.mapsforge.core.graphics.Style
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Dimension
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.LatLongUtils
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.rendertheme.AssetsRenderTheme
import org.mapsforge.map.android.util.AndroidUtil
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.reader.MapFile
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.overlay.FixedPixelCircle
import org.mapsforge.map.layer.overlay.Polyline

@Composable
internal fun OfflineMapScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val maps = remember(context) { TurkeyMapPackage(context.applicationContext) }
    var refresh by remember { mutableIntStateOf(0) }
    var mapState by remember { mutableStateOf<TurkeyMapState>(TurkeyMapState.Checking) }
    var view by remember { mutableStateOf<MapView?>(null) }
    val directions = remember { DirectionsState() }
    var overlays by remember { mutableStateOf<DirectionsLayers?>(null) }

    LaunchedEffect(maps, refresh) {
        do {
            val current = withContext(Dispatchers.IO) { maps.status() }
            mapState = current
            if (current is TurkeyMapState.Downloading) delay(650)
        } while (current is TurkeyMapState.Downloading)
    }

    LaunchedEffect(view, directions.route) {
        val map = view ?: return@LaunchedEffect
        val route = directions.route ?: return@LaunchedEffect
        map.showRoute(route)
    }
    LaunchedEffect(view, directions.navigating) {
        if (directions.navigating) view?.setZoomLevel(15)
    }
    LaunchedEffect(view, directions.navigating, directions.location) {
        if (directions.navigating) directions.location?.let { view?.setCenter(it) }
    }

    Column(Modifier.fillMaxSize().background(MediaBackground)) {
        Row(Modifier.fillMaxWidth().background(MediaTile).padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            PageHeading("Haritalar", Modifier.weight(1f), onBack = onBack)
            if (mapState is TurkeyMapState.Ready) {
                Text("Çevrimdışı", color = MediaAccent, modifier = Modifier.padding(end = 12.dp))
                val colors = ButtonDefaults.textButtonColors(contentColor = MediaAccent)
                TextButton(onClick = { view?.centerOnTurkey() }, colors = colors) { Text("Türkiye") }
                TextButton(onClick = { directions.visible = true }, colors = colors) { Text("Yol tarifi") }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
            when (val state = mapState) {
                TurkeyMapState.Ready -> {
                    AndroidView(
                        factory = { mapContext ->
                            AndroidGraphicFactory.createInstance(mapContext.applicationContext)
                            MapView(mapContext).apply {
                                try {
                                    val data = MapFile(maps.file)
                                    val model = this.model
                                    val tiles = AndroidUtil.createTileCache(mapContext, "turkey-driving",
                                        model.displayModel.tileSize, 1f, model.frameBufferModel.overdrawFactor)
                                    val layer = AndroidUtil.createTileRendererLayer(
                                        tiles, model.mapViewPosition, data,
                                        AssetsRenderTheme(mapContext.assets, "", "turkiye-surus.xml"),
                                    )
                                    layerManager.layers.add(layer)
                                    overlays = DirectionsLayers(this, directions::choose)
                                    mapScaleBar.isVisible = true
                                    centerOnTurkey()
                                    view = this
                                } catch (_: RuntimeException) {
                                    mapState = TurkeyMapState.Failed
                                }
                            }
                        },
                        update = { overlays?.update(directions) },
                        onRelease = { it.destroyAll(); overlays = null; view = null },
                        modifier = Modifier.fillMaxSize(),
                    )
                    Column(Modifier.align(Alignment.CenterEnd).padding(14.dp)
                        .background(MediaTile, CardShape).padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        CarIcon("Yakınlaştır", Icons.Rounded.Add, { view?.stepZoom(1) })
                        CarIcon("Uzaklaştır", Icons.Rounded.Remove, { view?.stepZoom(-1) })
                    }
                    Text("© OpenStreetMap contributors · openstreetmap.org/copyright",
                        color = MediaText, style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.align(Alignment.BottomEnd).background(MediaTile).padding(6.dp))
                    if (directions.visible) DirectionsPanel(directions,
                        Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 16.dp, end = 64.dp))
                }
                TurkeyMapState.Checking -> CircularProgressIndicator(color = MediaAccent)
                else -> Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.Map, null, tint = MediaAccent, modifier = Modifier.size(45.dp))
                    Text("Çevrimdışı Türkiye haritası", color = MediaText, style = MaterialTheme.typography.titleLarge)
                    if (state is TurkeyMapState.Downloading) {
                        if (state.percent == null) LinearProgressIndicator(Modifier.width(235.dp))
                        else LinearProgressIndicator(progress = { state.percent / 100f }, Modifier.width(235.dp))
                        Text(state.percent?.let { "İndiriliyor · %$it" } ?: "İndirme hazırlanıyor", color = MediaMuted)
                    } else {
                        val failed = state == TurkeyMapState.Failed
                        Text(if (failed) "Harita hazırlanamadı. İnternet bağlantısını ve boş alanı kontrol edin."
                            else "Türkiye haritasını bir kez indirip internet olmadan açabilirsin. Yaklaşık 614 MB.",
                            color = MediaMuted)
                        MediaButton(if (failed) "Yeniden indir" else "Türkiye haritasını indir", Icons.Rounded.Download, {
                            if (runCatching { maps.download() }.isSuccess) {
                                mapState = TurkeyMapState.Checking
                                refresh++
                            } else mapState = TurkeyMapState.Failed
                        })
                    }
                }
            }
        }
    }
}

private class DirectionsLayers(private val view: MapView, onSelect: (LatLong) -> Boolean) {
    private val graphic = AndroidGraphicFactory.INSTANCE
    private val outline = Polyline(paint(0xFF173029.toInt(), 11f), graphic)
    private val line = Polyline(paint(0xFF51E6AF.toInt(), 6f), graphic)
    private val origin = dot(0xFF1666D9.toInt())
    private val destination = dot(0xFFB9384F.toInt())
    private val location = dot(0xFF1377F7.toInt())
    private var lastRoute: DrivingRoute? = null

    init {
        listOf(outline, line, origin, destination, location).forEach { view.layerManager.layers.add(it) }
        view.layerManager.layers.add(object : Layer() {
            override fun draw(boundingBox: BoundingBox, zoomLevel: Byte, canvas: Canvas, topLeftPoint: Point, rotation: Rotation) = Unit

            override fun onLongPress(tapLatLong: LatLong, layerXY: Point?, tapXY: Point): Boolean =
                onSelect(tapLatLong)
        })
    }

    fun update(state: DirectionsState) {
        if (lastRoute !== state.route) {
            lastRoute = state.route
            outline.setPoints(state.route?.points.orEmpty())
            line.setPoints(state.route?.points.orEmpty())
        }
        origin.place(state.origin)
        destination.place(state.destination)
        location.place(state.location.takeIf { state.navigating })
        line.requestRedraw()
    }

    private fun dot(color: Int) = FixedPixelCircle(
        LatLong(0.0, 0.0), 8f, paint(color), paint(0xFFFFFFFF.toInt(), 2f),
    ).apply { setVisible(false) }

    private fun FixedPixelCircle.place(point: LatLong?) {
        if (point != null) setLatLong(point)
        setVisible(point != null, false)
    }

    private fun paint(color: Int, width: Float = 0f): Paint = graphic.createPaint().apply {
        setColor(color)
        setStyle(if (width == 0f) Style.FILL else Style.STROKE)
        if (width > 0f) {
            setStrokeWidth(width)
            setStrokeCap(Cap.ROUND)
            setStrokeJoin(Join.ROUND)
        }
    }
}

private fun MapView.showRoute(route: DrivingRoute) {
    val bounds = BoundingBox(route.points)
    setCenter(bounds.centerPoint)
    val area = Dimension(max(width - 140, 100), max(height - 245, 100))
    val zoom = LatLongUtils.zoomForBounds(area, bounds, model.displayModel.tileSize)
    setZoomLevel(zoom.toInt().coerceIn(3, 17).toByte())
}

private fun MapView.centerOnTurkey() {
    setCenter(LatLong(39.1, 35.2))
    setZoomLevel(6)
}

private fun MapView.stepZoom(step: Int) {
    setZoomLevel((model.mapViewPosition.zoomLevel + step).coerceIn(3, 20).toByte())
}

private sealed interface TurkeyMapState {
    data object Checking : TurkeyMapState
    data object Missing : TurkeyMapState
    data object Ready : TurkeyMapState
    data object Failed : TurkeyMapState
    data class Downloading(val percent: Int?) : TurkeyMapState
}

private class TurkeyMapPackage(private val context: Context) {
    private val manager = context.getSystemService(DownloadManager::class.java)
    private val preferences = context.getSharedPreferences("offline_map", Context.MODE_PRIVATE)
    private val mapDirectory = File(context.getExternalFilesDir(null) ?: context.filesDir, "maps")
    val file = File(mapDirectory, "turkey.map")
    private val partial = File(mapDirectory, "turkey.map.download")
    private val downloadId get() = preferences.getLong("downloadId", -1L)

    fun download() {
        check(downloadId == -1L)
        check(mapDirectory.isDirectory || mapDirectory.mkdirs())
        if (file.exists()) check(file.delete())
        if (partial.exists()) check(partial.delete())
        val request = DownloadManager.Request(
            Uri.parse("https://ftp-stud.hs-esslingen.de/pub/Mirrors/download.mapsforge.org/maps/v5/europe/turkey.map"),
        )
            .setTitle("Kara Şimşek · Türkiye haritası")
            .setMimeType("application/octet-stream")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationInExternalFilesDir(context, null, "maps/turkey.map.download")
        preferences.edit().putLong("downloadId", manager.enqueue(request)).apply()
    }

    fun status(): TurkeyMapState {
        val id = downloadId
        if (id == -1L) return if (file.isFile) TurkeyMapState.Ready else TurkeyMapState.Missing
        val query = DownloadManager.Query().setFilterById(id)
        manager.query(query)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        val opened = runCatching {
                            val data = MapFile(partial)
                            data.close()
                        }.isSuccess
                        if (opened && partial.renameTo(file)) {
                            preferences.edit().remove("downloadId").apply()
                            return TurkeyMapState.Ready
                        }
                    }
                    DownloadManager.STATUS_FAILED -> Unit
                    else -> {
                        val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        val percent = if (total > 0) (100 * downloaded / total).toInt().coerceIn(0, 100) else null
                        return TurkeyMapState.Downloading(percent)
                    }
                }
            }
        }
        manager.remove(id)
        preferences.edit().remove("downloadId").apply()
        return TurkeyMapState.Failed
    }
}
