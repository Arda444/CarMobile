package com.carmobile.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GpsNotFixed
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val FIX_LIFETIME_MS = 15_000L

internal class Journey {
    var startedAt by mutableStateOf<Long?>(null)
        private set
    var elapsedBeforeStart by mutableLongStateOf(0)
        private set
    var distanceMeters by mutableDoubleStateOf(0.0)
        private set
    var fix by mutableStateOf<Location?>(null)
        private set

    private var previous: Location? = null

    fun start() {
        startedAt = SystemClock.elapsedRealtime()
    }

    fun pause() {
        elapsedBeforeStart = elapsedAt(SystemClock.elapsedRealtime())
        startedAt = null
        previous = null
    }

    fun reset() {
        elapsedBeforeStart = 0
        startedAt = null
        previous = null
        distanceMeters = 0.0
    }

    fun elapsedAt(now: Long): Long = elapsedBeforeStart + (startedAt?.let { (now - it).coerceAtLeast(0) } ?: 0)

    fun clearFix() {
        fix = null
        previous = null
    }

    fun update(location: Location) {
        if (!location.hasAccuracy() || location.accuracy > 35f) return

        val sampleTime = location.sampleTime
        if (SystemClock.elapsedRealtime() - sampleTime > FIX_LIFETIME_MS ||
            sampleTime <= (fix?.sampleTime ?: 0L)
        ) return

        fix = location
        if (sampleTime < (startedAt ?: return)) return
        val last = previous
        if (last == null || sampleTime - last.sampleTime > FIX_LIFETIME_MS) {
            previous = location
            return
        }
        val stepMeters = last.distanceTo(location)
        val minimumStep = maxOf(6f, (last.accuracy + location.accuracy) / 2)
        if (stepMeters >= minimumStep) {
            distanceMeters += stepMeters
            previous = location
        }
    }
}

private val Location.sampleTime: Long
    get() = elapsedRealtimeNanos / 1_000_000L

internal data class JourneyPanel(
    val journey: Journey,
    val hasGps: Boolean,
    val hasPermission: Boolean,
    val gpsEnabled: Boolean,
    val requestPermission: () -> Unit,
    val openSettings: () -> Unit,
)

@SuppressLint("MissingPermission")
@Composable
internal fun rememberJourney(activity: MainActivity, visible: Boolean): JourneyPanel {
    val journey = remember { Journey() }
    val manager = remember(activity) { activity.getSystemService(LocationManager::class.java) }
    val hasGps = remember(activity) { activity.packageManager.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS) }
    var permission by remember(activity, activity.resumes) {
        mutableStateOf(activity.allowed(Manifest.permission.ACCESS_FINE_LOCATION))
    }
    val permissionPicker = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permission = activity.allowed(Manifest.permission.ACCESS_FINE_LOCATION)
    }
    var enabled by remember { mutableStateOf(false) }
    val listening = activity.foreground && hasGps && permission && (visible || journey.startedAt != null)

    LaunchedEffect(activity.foreground) {
        if (!activity.foreground) journey.pause()
    }

    DisposableEffect(manager, listening) {
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) = journey.update(location)
            @Suppress("OVERRIDE_DEPRECATION")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) {
                enabled = true
            }
            override fun onProviderDisabled(provider: String) {
                enabled = false
                journey.clearFix()
            }
        }
        if (listening) {
            try {
                enabled = manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper())
            } catch (_: SecurityException) {
                permission = false
            }
        }
        onDispose {
            if (listening) {
                manager.removeUpdates(listener)
                journey.clearFix()
            }
        }
    }

    return JourneyPanel(journey, hasGps, permission, enabled,
        requestPermission = {
            permissionPicker.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        },
        openSettings = { activity.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
    )
}

@Composable
internal fun JourneyScreen(panel: JourneyPanel, onBack: () -> Unit) {
    val journey = panel.journey
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(journey) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(1000L)
        }
    }
    val fix = journey.fix?.takeIf {
        panel.gpsEnabled && now - it.sampleTime <= FIX_LIFETIME_MS
    }
    val speed = fix?.takeIf { it.hasSpeed() }?.let { (it.speed * 3.6f).roundToInt() }
    val running = journey.startedAt != null
    val hasJourney = running || journey.elapsedBeforeStart > 0
    val elapsed = journey.elapsedAt(now) / 1000
    val status = when {
        !panel.hasGps -> "Cihazda GPS alıcısı bulunamadı"
        !panel.hasPermission -> "GPS için kesin konum izni gerekli"
        !panel.gpsEnabled -> "Cihaz konumu kapalı"
        fix == null -> "GPS sinyali bekleniyor"
        else -> "GPS bağlantısı etkin"
    }

    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xED21282B), Color(0xF5101416)))),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val statusWidth = minOf(260.dp, maxWidth * .62f)
            PageHeading("GPS", Modifier.padding(start = 10.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), onBack) {
                JourneySignal(status, connected = fix != null, modifier = Modifier.widthIn(max = statusWidth))
            }
        }
        HorizontalDivider(color = Color.White.copy(alpha = .10f))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 560.dp
            val padding = if (maxHeight < 400.dp) 12.dp else 24.dp
            val gaugeSize = minOf(
                if (wide) minOf(maxWidth * .51f, maxWidth - padding * 4 - 240.dp) else maxWidth * .80f,
                if (wide) maxHeight - padding * 2 else maxHeight * .66f,
                430.dp,
            ).coerceAtLeast(160.dp)

            val metrics: @Composable () -> Unit = {
                JourneyMetrics(
                    elapsed = String.format(Turkish, "%02d:%02d:%02d", elapsed / 3600, elapsed / 60 % 60, elapsed % 60),
                    distance = String.format(Turkish, "%.2f km", journey.distanceMeters / 1000),
                    wide = wide,
                    actions = {
                        when {
                            !panel.hasGps -> Unit
                            !panel.hasPermission -> JourneyAction("Konum izni ver", Icons.Rounded.GpsNotFixed, panel.requestPermission)
                            !panel.gpsEnabled && !running -> JourneyAction("Konumu aç", Icons.Rounded.GpsFixed, panel.openSettings)
                            running -> JourneyAction("Duraklat", Icons.Rounded.Pause, journey::pause)
                            else -> JourneyAction(if (hasJourney) "Devam et" else "Başlat", Icons.Rounded.PlayArrow, journey::start)
                        }
                        if (hasJourney) {
                            OutlinedButton(
                                onClick = journey::reset,
                                modifier = Modifier.heightIn(min = 48.dp),
                                border = BorderStroke(1.dp, Color(0xFF525B5C)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Ivory),
                            ) {
                                Icon(Icons.Rounded.RestartAlt, null, Modifier.size(19.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sıfırla")
                            }
                        }
                    },
                )
            }

            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = padding, vertical = padding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            ) {
                if (wide) {
                    Row(
                        Modifier.widthIn(max = 915.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(padding * 2, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        JourneySpeedometer(speed, gaugeSize)
                        Box(Modifier.weight(1f)) { metrics() }
                    }
                } else {
                    JourneySpeedometer(speed, gaugeSize)
                    metrics()
                }
            }
        }
    }
}

@Composable
private fun JourneySignal(status: String, connected: Boolean, modifier: Modifier) {
    val tint = if (connected) Mint else Color(0xFFF2C58A)
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = tint.copy(alpha = .09f),
        border = BorderStroke(1.dp, tint.copy(alpha = .24f)),
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (connected) Icons.Rounded.GpsFixed else Icons.Rounded.GpsNotFixed, null,
                Modifier.size(16.dp), tint)
            Text(status, color = tint, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun JourneyMetrics(elapsed: String, distance: String, wide: Boolean, actions: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (wide) {
            JourneyMetric("Yolculuk süresi", elapsed, Icons.Rounded.Timer, Modifier.fillMaxWidth())
            JourneyMetric("Mesafe", distance, Icons.Rounded.Route, Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                JourneyMetric("Yolculuk süresi", elapsed, Icons.Rounded.Timer, Modifier.weight(1f))
                JourneyMetric("Mesafe", distance, Icons.Rounded.Route, Modifier.weight(1f))
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, if (wide) Alignment.Start else Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) { actions() }
    }
}

@Composable
private fun JourneyMetric(label: String, value: String, icon: ImageVector, modifier: Modifier) {
    Surface(
        modifier, shape = CardShape, color = Color(0xFF191F22),
        border = BorderStroke(1.dp, Color(0xFF3B4548)),
    ) {
        Column(Modifier.padding(horizontal = 13.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(17.dp), Color(0xFFCF9A63))
                Text(label, color = Muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(value, color = Ivory, style = TextStyle(
                fontSize = 27.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum",
            ), maxLines = 1)
        }
    }
}

@Composable
private fun JourneyAction(label: String, icon: ImageVector, onClick: () -> Unit) {
    Button(
        onClick = onClick, modifier = Modifier.heightIn(min = 48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF1BA7C), contentColor = Color(0xFF2C1A0C)),
    ) {
        Icon(icon, null, Modifier.size(19.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, fontWeight = FontWeight.SemiBold)
    }
}
