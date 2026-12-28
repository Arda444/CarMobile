package com.carmobile.app

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import com.graphhopper.GHRequest
import com.graphhopper.GraphHopper
import com.graphhopper.config.Profile
import com.graphhopper.util.Instruction
import com.graphhopper.util.RoundaboutInstruction
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.mapsforge.core.model.LatLong
import kotlin.math.cos
import kotlin.math.hypot

private const val DEGREES_TO_METERS = 111_195.0
private const val CAR_PROFILE = "car"

internal data class RouteTurn(val metersFromStart: Double, val instruction: String)

internal class DrivingRoute(
    val points: List<LatLong>, val turns: List<RouteTurn>, val meters: Double, val durationMs: Long,
) {
    private val cumulative = cumulativeDistance(points)

    fun match(position: LatLong, minimumProgress: Double): RoutePosition {
        val longitudeScale = DEGREES_TO_METERS * cos(Math.toRadians(position.latitude))
        var nearest = Double.POSITIVE_INFINITY
        var progress = minimumProgress
        for (index in 1 until points.size) {
            if (cumulative[index] < minimumProgress - 45) continue
            val a = points[index - 1]
            val b = points[index]
            val x = (a.longitude - position.longitude) * longitudeScale
            val y = (a.latitude - position.latitude) * DEGREES_TO_METERS
            val dx = (b.longitude - a.longitude) * longitudeScale
            val dy = (b.latitude - a.latitude) * DEGREES_TO_METERS
            val squared = dx * dx + dy * dy
            val fraction = if (squared == 0.0) 0.0 else (-(x * dx + y * dy) / squared).coerceIn(0.0, 1.0)
            val distance = hypot(x + dx * fraction, y + dy * fraction)
            if (distance < nearest) {
                nearest = distance
                progress = cumulative[index - 1] + (cumulative[index] - cumulative[index - 1]) * fraction
            }
        }
        return RoutePosition(nearest, maxOf(progress, minimumProgress), cumulative.last())
    }
}

internal data class RoutePosition(val distanceFromRoute: Double, val metersFromStart: Double, val routeLength: Double)

private fun distanceMeters(a: LatLong, b: LatLong): Double = hypot(
    (b.latitude - a.latitude) * DEGREES_TO_METERS,
    (b.longitude - a.longitude) * DEGREES_TO_METERS * cos(Math.toRadians((a.latitude + b.latitude) / 2)),
)

private fun cumulativeDistance(points: List<LatLong>) = DoubleArray(points.size).also { meters ->
    for (index in 1 until points.size) {
        meters[index] = meters[index - 1] + distanceMeters(points[index - 1], points[index])
    }
}

private fun Instruction.turkishDescription(): String {
    val direction = when (sign) {
        Instruction.CONTINUE_ON_STREET -> "Düz devam et"
        Instruction.KEEP_LEFT -> "Solda kal"
        Instruction.KEEP_RIGHT -> "Sağda kal"
        Instruction.TURN_LEFT -> "Sola dön"
        Instruction.TURN_RIGHT -> "Sağa dön"
        Instruction.TURN_SLIGHT_LEFT -> "Hafif sola dön"
        Instruction.TURN_SLIGHT_RIGHT -> "Hafif sağa dön"
        Instruction.TURN_SHARP_LEFT -> "Keskin sola dön"
        Instruction.TURN_SHARP_RIGHT -> "Keskin sağa dön"
        Instruction.U_TURN_LEFT, Instruction.U_TURN_RIGHT, Instruction.U_TURN_UNKNOWN -> "U dönüşü yap"
        Instruction.USE_ROUNDABOUT, Instruction.LEAVE_ROUNDABOUT -> {
            val exit = (this as? RoundaboutInstruction)?.exitNumber?.takeIf { it > 0 }
            if (exit == null) "Dönel kavşaktan devam et" else "Dönel kavşakta $exit. çıkışı kullan"
        }
        Instruction.FINISH -> return "Hedefe varış"
        Instruction.REACHED_VIA -> return "Ara noktaya varış"
        else -> "Rotayı takip et"
    }
    return if (name.isNullOrBlank()) direction else "$direction · $name"
}

internal fun calculateDrivingRoute(directory: File, origin: LatLong, destination: LatLong): DrivingRoute {
    val hopper = GraphHopper().forMobile().setAllowWrites(false)
    try {
        hopper.setProfiles(Profile(CAR_PROFILE).setVehicle("car").setWeighting("fastest").setTurnCosts(true))
        check(hopper.load(directory.absolutePath))
        val request = GHRequest(origin.latitude, origin.longitude, destination.latitude, destination.longitude)
            .setProfile(CAR_PROFILE).setLocale(Turkish)
        val response = hopper.route(request)
        check(!response.hasErrors()) { response.errors.joinToString() }
        val path = response.best
        val result = path.points
        val points = List(result.size()) { LatLong(result.getLat(it), result.getLon(it)) }
        check(points.size > 1)
        val along = cumulativeDistance(points)
        var pointIndex = 0
        val turns = path.instructions.map {
            val turn = RouteTurn(along[pointIndex.coerceAtMost(points.lastIndex)], it.turkishDescription())
            pointIndex += it.length
            turn
        }
        return DrivingRoute(points, turns, path.distance, path.time)
    } finally {
        hopper.close()
    }
}

internal sealed interface RouteDataState {
    data object Missing : RouteDataState
    data object Ready : RouteDataState
    data object Failed : RouteDataState
    data class Downloading(val percent: Int?) : RouteDataState
}

internal class TurkeyRoutingPackage(private val context: Context) {
    private val base = context.getExternalFilesDir(null) ?: context.filesDir
    val directory = File(base, "maps/turkey-routing")
    private val archive = File(base, "maps/turkey-routing.zip.download")
    private val staging = File(base, "maps/turkey-routing.unpacking")
    private val prefs = context.getSharedPreferences("offline_routing", Context.MODE_PRIVATE)
    private val manager = context.getSystemService(DownloadManager::class.java)
    private val requestId get() = prefs.getLong("id", -1)

    fun download() {
        check(requestId == -1L && (archive.parentFile!!.isDirectory || archive.parentFile!!.mkdirs()))
        if (archive.exists()) check(archive.delete())
        val request = DownloadManager.Request(Uri.parse(
            "https://ftp-stud.hs-esslingen.de/pub/Mirrors/download.mapsforge.org/graphs/europe/turkey.zip",
        )).setTitle("Kara Şimşek · Türkiye navigasyon paketi")
            .setMimeType("application/zip").setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationInExternalFilesDir(context, null, "maps/turkey-routing.zip.download")
        prefs.edit().putLong("id", manager.enqueue(request)).apply()
    }

    suspend fun status(): RouteDataState {
        if (requiredFiles.all { File(directory, it).length() > 0 }) return RouteDataState.Ready
        val id = requestId
        if (id == -1L) return RouteDataState.Missing
        var downloaded = false
        manager.query(DownloadManager.Query().setFilterById(id))?.use { cursor ->
            if (cursor.moveToFirst()) when (cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                DownloadManager.STATUS_SUCCESSFUL -> downloaded = true
                DownloadManager.STATUS_FAILED -> Unit
                else -> {
                    val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    val count = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    return RouteDataState.Downloading(if (total > 0) (100 * count / total).toInt().coerceIn(0, 100) else null)
                }
            }
        }
        val ready = if (!downloaded) false else try {
            unpack()
            true
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
        manager.remove(id)
        prefs.edit().remove("id").apply()
        return if (ready) RouteDataState.Ready else RouteDataState.Failed
    }

    private suspend fun unpack() {
        check(staging.isDirectory || staging.mkdirs())
        graphFiles.forEach { File(staging, it).delete() }
        var extracted = 0L
        val buffer = ByteArray(128 * 1024)
        ZipInputStream(archive.inputStream().buffered()).use { zip ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val entry = zip.nextEntry ?: break
                val name = entry.name.removePrefix("turkey/")
                if (!entry.isDirectory && name in graphFiles) {
                    FileOutputStream(File(staging, name)).buffered().use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = zip.read(buffer)
                            if (count < 0) break
                            extracted += count
                            check(extracted <= 800_000_000L)
                            output.write(buffer, 0, count)
                        }
                    }
                }
                zip.closeEntry()
            }
        }
        check(requiredFiles.all { File(staging, it).length() > 0 })
        check(directory.isDirectory || directory.mkdirs())
        for (name in graphFiles - "properties") {
            val part = File(staging, name)
            if (part.isFile) check(part.renameTo(File(directory, name)))
        }
        check(File(staging, "properties").renameTo(File(directory, "properties")))
        staging.delete()
    }

    private companion object {
        val requiredFiles = setOf("properties", "location_index", "geometry", "string_index_keys",
            "string_index_vals", "edges", "nodes", "turn_costs")
        val graphFiles = requiredFiles + setOf("nodes_ch_car", "shortcuts_car")
    }
}
