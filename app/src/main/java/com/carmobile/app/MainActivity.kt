package com.carmobile.app

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

@UnstableApi
class MainActivity : ComponentActivity() {
    private lateinit var connection: ListenableFuture<MediaController>
    internal var controller by mutableStateOf<MediaController?>(null)
        private set
    internal var controllerFailed by mutableStateOf(false)
        private set
    internal var foreground by mutableStateOf(false)
        private set
    internal var interaction by mutableLongStateOf(0)
        private set
    internal var resumes by mutableLongStateOf(0)
        private set
    private var immersive = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val insets = WindowCompat.getInsetsController(window, window.decorView)
        insets.isAppearanceLightStatusBars = false
        insets.isAppearanceLightNavigationBars = false
        insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        connectPlayer()
        setContent { CarMobileTheme { CarMobile(this) } }
    }

    internal fun connectPlayer() {
        if (::connection.isInitialized) MediaController.releaseFuture(connection)
        controllerFailed = false
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val pending = MediaController.Builder(this, token).buildAsync()
        connection = pending
        pending.addListener({
            if (isDestroyed || pending != connection) return@addListener
            controller = runCatching { pending.get() }.getOrNull()
            controllerFailed = controller == null
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onResume() {
        super.onResume()
        resumes++
        touch()
        foreground = true
    }

    override fun onPause() {
        foreground = false
        controller?.let { if (it.currentMediaItem?.isVideo == true) it.pause() }
        super.onPause()
    }

    override fun onDestroy() {
        MediaController.releaseFuture(connection)
        super.onDestroy()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN || event.actionMasked == MotionEvent.ACTION_UP) touch()
        return super.dispatchTouchEvent(event)
    }

    internal fun touch() { interaction = SystemClock.elapsedRealtime() }

    internal fun display(keepAwake: Boolean, fullScreen: Boolean, dimClock: Boolean) {
        if (keepAwake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val brightness = if (dimClock) 0.18f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (window.attributes.screenBrightness != brightness) {
            window.attributes = window.attributes.apply { screenBrightness = brightness }
        }
        if (immersive != fullScreen) {
            immersive = fullScreen
            val insets = WindowCompat.getInsetsController(window, window.decorView)
            if (fullScreen) insets.hide(WindowInsetsCompat.Type.systemBars())
            else insets.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

internal fun MainActivity.mediaPermissions(video: Boolean): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 && video ->
        arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    Build.VERSION.SDK_INT >= 33 ->
        arrayOf(if (video) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_MEDIA_AUDIO)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

internal fun MainActivity.allowed(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

