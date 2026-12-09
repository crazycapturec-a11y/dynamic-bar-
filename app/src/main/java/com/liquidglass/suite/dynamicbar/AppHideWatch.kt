package com.liquidglass.suite.dynamicbar

import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.MediaStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Pure auto-hide rules so they can be unit tested without Android APIs. */
internal object AppHideRules {

    private val KnownCameraPackages = setOf(
        "com.android.camera",
        "com.android.camera2",
        "com.google.android.GoogleCamera",
        "com.sec.android.app.camera",
        "com.oplus.camera",
        "com.oneplus.camera",
        "com.miui.camera",
        "com.huawei.camera",
        "com.sonyericsson.android.camera",
        "com.motorola.camera3",
        "com.motorola.camera2",
        "org.lineageos.aperture",
        "net.sourceforge.opencamera",
    )

    fun isCameraPackage(packageName: String?, resolvedCameras: Set<String> = emptySet()): Boolean {
        if (packageName.isNullOrBlank()) return false
        return packageName in resolvedCameras || packageName in KnownCameraPackages ||
            packageName.endsWith(".camera")
    }

    fun shouldHide(
        foregroundPkg: String?,
        ownPackage: String,
        hiddenApps: Set<String>,
        hideInCamera: Boolean,
        cameraBusy: Boolean,
        torchOn: Boolean,
        inCall: Boolean,
        resolvedCameras: Set<String> = emptySet(),
        keyguardLocked: Boolean = false,
    ): Boolean {
        if (foregroundPkg == ownPackage) return false
        if (foregroundPkg != null && foregroundPkg in hiddenApps) return true
        if (!hideInCamera) return false
        if (isCameraPackage(foregroundPkg, resolvedCameras)) return true
        // When foreground package isn't known (no helper / no usage access), fall back to active camera sensor
        // unless we're in a call, holding the torch, or on the lock screen (Face Unlock).
        return cameraBusy && !torchOn && !inCall && !keyguardLocked
    }
}

/**
 * Temporarily hides the visual Dynamic Island while the Camera viewfinder or any
 * user-selected app is in front, so the pill never covers camera shutter controls,
 * fullscreen videos, or chosen apps.
 */
object AppHideWatch {

    private const val POLL_MS = 2_000L

    private val _hidden = MutableStateFlow(false)
    val hidden: StateFlow<Boolean> = _hidden.asStateFlow()

    private val handler = Handler(Looper.getMainLooper())
    private val busyCameras = mutableSetOf<String>()
    private var appContext: Context? = null
    private var cameraCallback: CameraManager.AvailabilityCallback? = null
    private var scope: CoroutineScope? = null
    private var resolvedCameraPackages: Set<String> = emptySet()
    private val latestForegroundPkg = MutableStateFlow<String?>(null)
    private var lastQuery = 0L
    private var started = false

    private val pollUsage = object : Runnable {
        override fun run() {
            if (!started) return
            val ctx = appContext
            if (ctx != null && GameMode.hasUsageAccess(ctx)) {
                val power = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
                if (power?.isInteractive != false) {
                    queryUsageForeground(ctx)?.let { latestForegroundPkg.value = it }
                }
            }
            handler.postDelayed(this, POLL_MS)
        }
    }

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        appContext = app
        resolvedCameraPackages = findCameraPackages(app)
        latestForegroundPkg.value = ForegroundApp.pkg.value

        val cameras = app.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        if (cameras != null) {
            val cb = object : CameraManager.AvailabilityCallback() {
                override fun onCameraUnavailable(cameraId: String) {
                    busyCameras += cameraId
                    evaluate()
                }

                override fun onCameraAvailable(cameraId: String) {
                    busyCameras -= cameraId
                    evaluate()
                }
            }
            runCatching { cameras.registerAvailabilityCallback(cb, handler) }
                .onSuccess { cameraCallback = cb }
        }

        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = s
        s.launch {
            ForegroundApp.pkg.collect { pkg ->
                if (pkg != null) latestForegroundPkg.value = pkg
            }
        }
        s.launch {
            combine(
                latestForegroundPkg,
                IslandPrefs.hiddenApps,
                IslandPrefs.hideInCamera,
                IslandController.callNow,
            ) { _, _, _, _ -> Unit }.collect { evaluate() }
        }
        handler.post(pollUsage)
        evaluate()
    }

    fun stop(context: Context) {
        if (!started) return
        started = false
        handler.removeCallbacks(pollUsage)
        cameraCallback?.let { cb ->
            runCatching {
                (context.applicationContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager)
                    ?.unregisterAvailabilityCallback(cb)
            }
        }
        cameraCallback = null
        busyCameras.clear()
        scope?.cancel()
        scope = null
        appContext = null
        latestForegroundPkg.value = null
        _hidden.value = false
    }

    private fun evaluate() {
        val ctx = appContext ?: return
        val front = latestForegroundPkg.value
        val inCall = IslandController.callNow.value != null
        val keyguardLocked = (ctx.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)
            ?.isKeyguardLocked == true
        _hidden.value = AppHideRules.shouldHide(
            foregroundPkg = front,
            ownPackage = ctx.packageName,
            hiddenApps = IslandPrefs.hiddenApps.value,
            hideInCamera = IslandPrefs.hideInCamera.value,
            cameraBusy = busyCameras.isNotEmpty(),
            torchOn = QuickSettings.isTorchOn,
            inCall = inCall,
            resolvedCameras = resolvedCameraPackages,
            keyguardLocked = keyguardLocked,
        )
    }

    private fun queryUsageForeground(context: Context): String? = runCatching {
        val usage = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val from = if (lastQuery == 0L) now - 60_000L else lastQuery - 2_000L
        lastQuery = now
        val events = usage.queryEvents(from, now)
        val event = UsageEvents.Event()
        var newest: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            @Suppress("DEPRECATION")
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) newest = event.packageName
        }
        newest
    }.getOrNull()

    private fun findCameraPackages(context: Context): Set<String> = runCatching {
        val pm = context.packageManager
        val pkgs = mutableSetOf<String>()
        listOf(
            Intent(MediaStore.ACTION_IMAGE_CAPTURE),
            Intent(MediaStore.ACTION_VIDEO_CAPTURE),
        ).forEach { intent ->
            pm.queryIntentActivities(intent, 0).forEach { info ->
                info.activityInfo?.packageName?.let { pkgs += it }
            }
        }
        pkgs - context.packageName
    }.getOrDefault(emptySet())
}
