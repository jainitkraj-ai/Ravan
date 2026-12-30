package com.example.screen

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Privacy-first Foreground Service for real MediaProjection live screen sharing.
 * - Explicit foregroundServiceType="mediaProjection" (Android 14+/Play Policy compliant).
 * - Persistent visible notification with one-tap Stop Sharing button.
 * - Auto-stops immediately when screen turns off (Master Rule A & D).
 * - Never writes screenshots to disk and never restarts by itself.
 */
class RavanScreenShareService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private var stopReceiverRegistered = false
    private var isStopping = false
    private var lastFrameFingerprint: Long = Long.MIN_VALUE
    private val ocrInFlight = AtomicBoolean(false)
    private var ocrScope: CoroutineScope? = null

    private val autoCaptureRunnable = object : Runnable {
        override fun run() {
            if (isStopping || mediaProjection == null) return
            if (ScreenShareStateHolder.state.value.autoCaptureEnabled) {
                captureSnapshotInternal(forceOcr = false)
            }
            captureHandler?.postDelayed(this, AUTO_CAPTURE_INTERVAL_MS)
        }
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                stopSharingAndSelf("Stopped automatically because screen turned off.")
            }
        }
    }

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopSharingAndSelf("Screen sharing ended.")
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSharingAndSelf("Screen sharing stopped.")
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_STOP -> {
                stopSharingAndSelf("Screen sharing stopped by you.")
                return START_NOT_STICKY
            }
            ACTION_START -> {
                isStopping = false
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    ScreenShareStateHolder.markStopped("Screen capture permission was not granted.")
                    stopSelf(startId)
                    return START_NOT_STICKY
                }

                startForegroundWithNotification()
                registerScreenOffWatcher()
                beginProjection(resultCode, resultData)
            }
            else -> {
                stopSharingAndSelf("Screen sharing stopped.")
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSharingAndSelf("Screen sharing paused due to Android background limit.")
    }

    private fun startForegroundWithNotification() {
        ensureNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun beginProjection(resultCode: Int, resultData: Intent) {
        try {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mgr.getMediaProjection(resultCode, resultData)
                ?: run {
                    stopSharingAndSelf("Unable to acquire MediaProjection session.")
                    return
                }

            val metrics = resources.displayMetrics
            // Downscale to max 720px wide for RAM safety (4 GB device / <= 1 GB RAVAN target)
            val scale = (720f / metrics.widthPixels.coerceAtLeast(1)).coerceAtMost(1f)
            val width = (metrics.widthPixels * scale).toInt().coerceAtLeast(2)
            val height = (metrics.heightPixels * scale).toInt().coerceAtLeast(2)
            val densityDpi = metrics.densityDpi

            captureThread = HandlerThread("RavanScreenCapture").apply { start() }
            captureHandler = Handler(captureThread!!.looper)

            projection.registerCallback(projectionCallback, captureHandler)
            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            val display = projection.createVirtualDisplay(
                "RavanLiveView",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                captureHandler
            )

            mediaProjection = projection
            imageReader = reader
            virtualDisplay = display

            lastFrameFingerprint = Long.MIN_VALUE
            ocrScope?.cancel()
            ocrScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

            ScreenShareStateHolder.registerCaptureCallback { captureSnapshotNow() }
            ScreenShareStateHolder.markStarted(width, height)
            // Kick off the automatic 2-second capture + offline OCR loop shortly after VirtualDisplay warms up.
            captureHandler?.postDelayed(autoCaptureRunnable, INITIAL_CAPTURE_DELAY_MS)
        } catch (e: Exception) {
            stopSharingAndSelf("Screen share failed: ${e.localizedMessage ?: "unknown error"}")
        }
    }

    private fun captureSnapshotNow() {
        val handler = captureHandler ?: return
        handler.post { captureSnapshotInternal(forceOcr = true) }
    }

    private fun captureSnapshotInternal(forceOcr: Boolean) {
        if (isStopping) return
        try {
            val image = imageReader?.acquireLatestImage() ?: return
            val cropped = try {
                val plane = image.planes[0]
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * image.width
                val paddedWidth = image.width + rowPadding / pixelStride
                val rawBmp = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
                rawBmp.copyPixelsFromBuffer(buffer)
                val out = Bitmap.createBitmap(rawBmp, 0, 0, image.width, image.height)
                if (out !== rawBmp) rawBmp.recycle()
                out
            } finally {
                image.close()
            }

            val fingerprint = computeFrameFingerprint(cropped)
            val changed = fingerprint != lastFrameFingerprint
            lastFrameFingerprint = fingerprint

            if (forceOcr || changed) {
                ScreenShareStateHolder.updateSnapshot(cropped)
                if (ocrInFlight.compareAndSet(false, true)) {
                    ScreenShareStateHolder.setOcrRunning(true)
                    val scope = ocrScope
                    if (scope != null) {
                        scope.launch {
                            try {
                                val ocrRes = OfflineScreenOcr.recognizeMaskedText(cropped)
                                val labelRes = OfflineImageLabeler.labelImage(cropped)
                                if (!isStopping) {
                                    val prev = ScreenShareStateHolder.state.value
                                    val maskedText = ocrRes.getOrElse { prev.lastOcrText }
                                    val labels = labelRes.getOrElse { prev.lastImageLabels }
                                    ScreenShareStateHolder.updateVisionResult(
                                        maskedText = maskedText,
                                        ocrError = ocrRes.exceptionOrNull()?.localizedMessage ?: ocrRes.exceptionOrNull()?.let { "OCR failed." },
                                        labels = labels,
                                        labelError = labelRes.exceptionOrNull()?.localizedMessage ?: labelRes.exceptionOrNull()?.let { "Image labeling failed." },
                                        timestampMs = System.currentTimeMillis()
                                    )
                                }
                            } finally {
                                ocrInFlight.set(false)
                            }
                        }
                    } else {
                        ocrInFlight.set(false)
                        ScreenShareStateHolder.setOcrRunning(false)
                    }
                }
            } else {
                // Frame is unchanged; recycle immediately so idle screens hold zero extra bitmap RAM.
                cropped.recycle()
            }
        } catch (_: Exception) {
        }
    }

    /** Fast 8×8 pixel sample hash (zero allocations) to skip redundant OCR on static screens. */
    private fun computeFrameFingerprint(bitmap: Bitmap): Long {
        val stepX = (bitmap.width / 8).coerceAtLeast(1)
        val stepY = (bitmap.height / 8).coerceAtLeast(1)
        var hash = 1125899906842597L
        var y = stepY / 2
        while (y < bitmap.height) {
            var x = stepX / 2
            while (x < bitmap.width) {
                hash = 31L * hash + bitmap.getPixel(x, y).toLong()
                x += stepX
            }
            y += stepY
        }
        return hash
    }

    private fun registerScreenOffWatcher() {
        if (stopReceiverRegistered) return
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenOffReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenOffReceiver, filter)
        }
        stopReceiverRegistered = true
    }

    private fun stopSharingAndSelf(reason: String, callStopSelf: Boolean = true) {
        if (isStopping) return
        isStopping = true
        captureHandler?.removeCallbacks(autoCaptureRunnable)
        ScreenShareStateHolder.registerCaptureCallback(null)
        ocrScope?.cancel()
        ocrScope = null
        OfflineScreenOcr.close()
        OfflineImageLabeler.close()
        ocrInFlight.set(false)
        try {
            if (stopReceiverRegistered) {
                unregisterReceiver(screenOffReceiver)
                stopReceiverRegistered = false
            }
        } catch (_: Exception) {
        }
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null
        try {
            imageReader?.close()
        } catch (_: Exception) {
        }
        imageReader = null
        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null
        try {
            captureThread?.quitSafely()
        } catch (_: Exception) {
        }
        captureThread = null
        captureHandler = null
        ScreenShareStateHolder.markStopped(reason)
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (callStopSelf) stopSelf()
    }

    override fun onDestroy() {
        stopSharingAndSelf("Screen sharing stopped.", callStopSelf = false)
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "RAVAN Live Screen Share",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Visible indicator while RAVAN views your shared screen"
            }
            mgr?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = Intent(this, RavanScreenShareService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("RAVAN is viewing your screen")
            .setContentText("In-memory only • Stops on screen off or tap Stop")
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(0, "Stop Sharing", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "ravan_screen_share_channel"
        private const val NOTIFICATION_ID = 4401
        private const val INITIAL_CAPTURE_DELAY_MS = 650L
        private const val AUTO_CAPTURE_INTERVAL_MS = 2_000L
        const val ACTION_START = "com.example.screen.ACTION_START"
        const val ACTION_STOP = "com.example.screen.ACTION_STOP"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, RavanScreenShareService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, RavanScreenShareService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
