package com.carmobile.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioAttributes
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.mapsforge.core.model.LatLong
import kotlin.math.roundToInt

internal class DirectionsState {
    var visible by mutableStateOf(false)
    var origin by mutableStateOf<LatLong?>(null)
    var destination by mutableStateOf<LatLong?>(null)
    var route by mutableStateOf<DrivingRoute?>(null)
    var busy by mutableStateOf(false)
    var navigating by mutableStateOf(false)
    var location by mutableStateOf<LatLong?>(null)
    var instruction by mutableStateOf<String?>(null)
    var message by mutableStateOf<String?>(null)
    var picking by mutableStateOf(false)

    fun choose(point: LatLong): Boolean {
        if (!picking || !visible || busy || navigating || route != null) return false
        if (origin == null) origin = point else destination = point
        message = null
        return true
    }

    fun reset() {
        origin = null
        destination = null
        route = null
        busy = false
        navigating = false
        instruction = null
        message = null
        picking = false
    }
}

@Composable
internal fun DirectionsPanel(state: DirectionsState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val data = remember(context) { TurkeyRoutingPackage(context.applicationContext) }
    var pack by remember { mutableStateOf<RouteDataState?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var request by remember { mutableIntStateOf(0) }
    var showSteps by remember { mutableStateOf(false) }
    var gpsAction by remember { mutableStateOf<GpsAction?>(null) }
    var requestedPermissionAction by remember { mutableStateOf<GpsAction?>(null) }
    var location by remember { mutableStateOf<Location?>(null) }
    var progress by remember { mutableDoubleStateOf(0.0) }
    var spoken by remember { mutableIntStateOf(-1) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }

    fun requestGps(action: GpsAction) {
        if (!context.getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            state.message = "GPS kapalı. Cihaz ayarlarından konumu aç."
            return
        }
        state.message = null
        gpsAction = action
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            requestedPermissionAction?.let(::requestGps)
        } else {
            gpsAction = null
            state.message = "Canlı navigasyon için hassas konum izni gerekiyor."
        }
        requestedPermissionAction = null
    }
    fun useGps(action: GpsAction) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            requestGps(action)
        } else {
            requestedPermissionAction = action
            permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    LaunchedEffect(data, refresh) {
        do {
            val current = withContext(Dispatchers.IO) { data.status() }
            pack = current
            state.picking = current == RouteDataState.Ready
            if (current is RouteDataState.Downloading) delay(700)
        } while (current is RouteDataState.Downloading)
    }

    LaunchedEffect(request) {
        if (request == 0) return@LaunchedEffect
        val start = state.origin ?: return@LaunchedEffect
        val end = state.destination ?: return@LaunchedEffect
        state.busy = true
        state.message = null
        try {
            state.route = withContext(Dispatchers.IO) { calculateDrivingRoute(data.directory, start, end) }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("KaraSimsek", "Çevrimdışı rota hesaplanamadı", error)
            state.message = "Bu iki nokta arasında araç rotası bulunamadı. Yol üzerindeki iki nokta seç."
        } finally {
            state.busy = false
        }
    }

    GpsUpdates(gpsAction != null || state.navigating) { location = it }
    LaunchedEffect(gpsAction, location) {
        val current = location ?: return@LaunchedEffect
        if (!current.recentEnough()) return@LaunchedEffect
        val point = LatLong(current.latitude, current.longitude)
        state.location = point
        when (gpsAction) {
            GpsAction.ORIGIN -> {
                state.origin = point
                gpsAction = null
            }
            GpsAction.NAVIGATE -> {
                progress = 0.0
                spoken = -1
                state.navigating = true
                gpsAction = null
            }
            null -> Unit
        }
    }

    DisposableEffect(state.navigating) {
        if (state.navigating) {
            val engine = TextToSpeech(context) { result ->
                if (result == TextToSpeech.SUCCESS) {
                    val voice = tts?.voices?.firstOrNull { it.locale.language == "tr" && !it.isNetworkConnectionRequired }
                    if (voice != null) {
                        tts?.voice = voice
                        ttsReady = true
                    }
                }
            }
            engine.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            tts = engine
        }
        onDispose {
            tts?.shutdown()
            tts = null
            ttsReady = false
        }
    }

    LaunchedEffect(state.location, state.navigating, state.route, ttsReady) {
        val route = state.route ?: return@LaunchedEffect
        val fix = state.location ?: return@LaunchedEffect
        if (!state.navigating) return@LaunchedEffect
        val match = route.match(fix, progress)
        if (match.distanceFromRoute > 85) {
            state.instruction = "Rotanın dışındasın"
            return@LaunchedEffect
        }
        progress = match.metersFromStart
        if (match.routeLength - progress <= 25) {
            state.instruction = "Hedefe vardın"
        } else {
            val next = route.turns.indexOfFirst { it.metersFromStart > progress + 12 }
            if (next >= 0) {
                val step = route.turns[next]
                val remaining = step.metersFromStart - progress
                val callout = "${distanceText(remaining)} sonra ${step.instruction}"
                state.instruction = callout
                if (remaining <= 175 && spoken != next && ttsReady) {
                    tts?.speak(callout, TextToSpeech.QUEUE_FLUSH, null, "turn-$next")
                    spoken = next
                }
            }
        }
    }

    DisposableEffect(state) { onDispose { state.picking = false } }

    Column(modifier.widthIn(max = 500.dp).clip(CardShape).background(MediaTile)
        .padding(horizontal = 15.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (state.navigating) "Navigasyon" else "Yol tarifi", fontWeight = FontWeight.Bold,
                color = MediaText, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            CarIcon("Yol tarifini kapat", Icons.Rounded.Close, {
                state.reset()
                state.visible = false
            })
        }
        when (val status = pack) {
            null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            RouteDataState.Missing, RouteDataState.Failed -> {
                Text(if (status == RouteDataState.Failed) "Navigasyon paketi hazırlanamadı."
                    else "Çevrimdışı yol tarifi için Türkiye navigasyon verisini indir. Yaklaşık 357 MB.", color = MediaMuted)
                MediaButton("Navigasyon verisini indir", Icons.Rounded.Download, {
                    if (runCatching { data.download() }.isSuccess) {
                        pack = null
                        refresh++
                    } else pack = RouteDataState.Failed
                })
            }
            is RouteDataState.Downloading -> {
                if (status.percent == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else LinearProgressIndicator(progress = { status.percent / 100f }, modifier = Modifier.fillMaxWidth())
                Text(status.percent?.let { "İndiriliyor · %$it" } ?: "İndirme hazırlanıyor", color = MediaMuted)
            }
            RouteDataState.Ready -> {
                val route = state.route
                when {
                    state.busy -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text("Rota hesaplanıyor…", color = MediaMuted)
                    }
                    state.navigating -> {
                        Text(state.instruction ?: "GPS konumu bekleniyor…", color = MediaText,
                            style = MaterialTheme.typography.titleLarge)
                        if (state.instruction == "Rotanın dışındasın") {
                            MediaButton("Rotayı yenile", null, {
                                state.origin = state.location
                                state.navigating = false
                                state.route = null
                                request++
                            })
                        }
                    }
                    route != null -> {
                        Text("${distanceText(route.meters)} · ${durationText(route.durationMs)}", color = MediaText,
                            style = MaterialTheme.typography.titleLarge)
                        if (showSteps) LazyColumn(Modifier.fillMaxWidth().heightIn(max = 155.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(route.turns) { turn ->
                                Text(turn.instruction, color = MediaText)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            MediaButton("Navigasyonu başlat", Icons.AutoMirrored.Rounded.ArrowForward,
                                { useGps(GpsAction.NAVIGATE) })
                            TextButton(onClick = { showSteps = !showSteps }) { Text(if (showSteps) "Adımları gizle" else "Adımlar") }
                        }
                    }
                    else -> {
                        val ready = state.origin != null && state.destination != null
                        Text(when {
                            state.origin == null -> "Başlangıç için haritaya basılı tut veya konumunu kullan."
                            state.destination == null -> "Hedef için haritaya basılı tut."
                            else -> "Başlangıç ve hedef seçildi."
                        }, color = MediaMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (ready) MediaButton("Rotayı hesapla", Icons.AutoMirrored.Rounded.ArrowForward, { request++ })
                            else MediaButton("Konumumu kullan", Icons.Rounded.MyLocation, { useGps(GpsAction.ORIGIN) })
                            if (state.origin != null) TextButton(onClick = {
                                state.reset()
                                state.picking = true
                                gpsAction = null
                            }) { Text("Temizle") }
                        }
                    }
                }
                if (gpsAction != null) Text("Hassas GPS konumu bekleniyor…", color = MediaMuted)
                state.message?.let { Text(it, color = MediaAccent) }
            }
        }
    }
}

private enum class GpsAction { ORIGIN, NAVIGATE }

private fun Location.recentEnough(): Boolean =
    hasAccuracy() && accuracy <= 65f && SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos < 15_000_000_000L

@Composable
@SuppressLint("MissingPermission")
private fun GpsUpdates(enabled: Boolean, onLocation: (Location) -> Unit) {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onLocation)
    DisposableEffect(context, enabled) {
        val manager = context.getSystemService(LocationManager::class.java)
        val listener = LocationListener { latest(it) }
        if (enabled && ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            runCatching {
                manager.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.takeIf { it.recentEnough() }?.let(latest)
                manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 2f, listener, Looper.getMainLooper())
            }
        }
        onDispose { manager.removeUpdates(listener) }
    }
}

private fun distanceText(meters: Double): String =
    if (meters < 1000) "${meters.roundToInt()} m" else String.format(Turkish, "%.1f km", meters / 1000)

private fun durationText(milliseconds: Long): String {
    val minutes = (milliseconds / 60_000).coerceAtLeast(1)
    return if (minutes < 60) "$minutes dk" else "${minutes / 60} sa ${minutes % 60} dk"
}
