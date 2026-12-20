package com.example.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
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
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.BrstiApplication
import com.example.MainActivity
import com.example.R
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

private const val TAG = "ScreenShareService"
private const val CHANNEL_ID = "brsti_screen_share_channel"
private const val NOTIFICATION_ID = 1002
private const val MAX_CAPTURE_DIMENSION = 768
private const val FRAME_INTERVAL_MS = 950L

class ScreenShareService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    private val isCapturing = AtomicBoolean(false)
    private val lastFrameSentMs = AtomicLong(0L)

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "MediaProjection stopped by system or user")
            stopCaptureAndSelf()
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SCREEN_SHARE -> {
                stopCaptureAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START_SCREEN_SHARE -> {
                val fgOk = startForegroundSafe()
                if (!fgOk) {
                    notifyContainerStopped()
                    stopSelf()
                    return START_NOT_STICKY
                }

                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    Log.w(TAG, "Missing valid MediaProjection consent result; stopping")
                    notifyContainerStopped()
                    stopSelf()
                    return START_NOT_STICKY
                }

                startCapture(resultCode, resultData)
                return START_NOT_STICKY
            }
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    private fun startForegroundSafe(): Boolean {
        return try {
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
            true
        } catch (se: SecurityException) {
            Log.e(TAG, "MediaProjection foreground service blocked", se)
            false
        } catch (e: Exception) {
            Log.e(TAG, "Failed entering foreground for Screen Share", e)
            false
        }
    }

    private fun startCapture(resultCode: Int, data: Intent) {
        releaseCaptureResourcesOnly()
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (manager == null) {
            notifyContainerStopped()
            stopSelf()
            return
        }

        val projection = runCatching {
            manager.getMediaProjection(resultCode, data)
        }.getOrElse { err ->
            Log.e(TAG, "getMediaProjection failed", err)
            null
        }

        if (projection == null) {
            notifyContainerStopped()
            stopSelf()
            return
        }

        val thread = HandlerThread("BrstiScreenShareThread").apply { start() }
        val handler = Handler(thread.looper)
        captureThread = thread
        captureHandler = handler
        mediaProjection = projection

        runCatching {
            projection.registerCallback(projectionCallback, handler)
        }.onFailure { err ->
            Log.w(TAG, "Failed registering MediaProjection callback", err)
        }

        val metrics = resources.displayMetrics
        val (captureW, captureH) = computeScaledDimensions(
            srcWidth = metrics.widthPixels.coerceAtLeast(360),
            srcHeight = metrics.heightPixels.coerceAtLeast(640),
            maxDim = MAX_CAPTURE_DIMENSION
        )
        val densityDpi = metrics.densityDpi.coerceAtLeast(160)

        val reader = ImageReader.newInstance(captureW, captureH, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        isCapturing.set(true)
        lastFrameSentMs.set(0L)

        val container = (application as BrstiApplication).container
        container.isScreenSharing.value = true
        container.geminiLiveManager.onScreenShareStarted()

        reader.setOnImageAvailableListener({ imgReader ->
            if (!isCapturing.get()) return@setOnImageAvailableListener
            val image = runCatching { imgReader.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            try {
                val now = System.currentTimeMillis()
                if (now - lastFrameSentMs.get() < FRAME_INTERVAL_MS) {
                    return@setOnImageAvailableListener
                }
                val plane = image.planes.firstOrNull() ?: return@setOnImageAvailableListener
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                if (pixelStride <= 0 || rowStride <= 0) return@setOnImageAvailableListener
                val rowPadding = (rowStride - pixelStride * captureW).coerceAtLeast(0)
                val paddedWidth = captureW + rowPadding / pixelStride

                val rawBitmap = Bitmap.createBitmap(paddedWidth, captureH, Bitmap.Config.ARGB_8888)
                rawBitmap.copyPixelsFromBuffer(buffer)
                val cropped = if (paddedWidth != captureW) {
                    Bitmap.createBitmap(rawBitmap, 0, 0, captureW, captureH).also {
                        rawBitmap.recycle()
                    }
                } else {
                    rawBitmap
                }

                val out = ByteArrayOutputStream()
                cropped.compress(Bitmap.CompressFormat.JPEG, 72, out)
                cropped.recycle()

                lastFrameSentMs.set(now)
                container.geminiLiveManager.sendScreenShareFrame(out.toByteArray())
            } catch (e: Exception) {
                Log.w(TAG, "Screen frame capture skipped: ${e.localizedMessage}")
            } finally {
                runCatching { image.close() }
            }
        }, handler)

        virtualDisplay = runCatching {
            projection.createVirtualDisplay(
                "BrstiScreenShare",
                captureW,
                captureH,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )
        }.getOrElse { err ->
            Log.e(TAG, "createVirtualDisplay failed", err)
            null
        }

        if (virtualDisplay == null) {
            stopCaptureAndSelf()
        } else {
            Log.i(TAG, "Live Screen Share started at ${captureW}x${captureH}")
        }
    }

    private fun stopCaptureAndSelf() {
        releaseCaptureResourcesOnly()
        notifyContainerStopped()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
        stopSelf()
    }

    private fun notifyContainerStopped() {
        val container = (application as? BrstiApplication)?.container ?: return
        if (container.isScreenSharing.getAndSetFalseCompat()) {
            container.geminiLiveManager.onScreenShareEnded()
        }
    }

    private fun kotlinx.coroutines.flow.MutableStateFlow<Boolean>.getAndSetFalseCompat(): Boolean {
        val was = value
        value = false
        return was
    }

    private fun releaseCaptureResourcesOnly() {
        isCapturing.set(false)
        runCatching { imageReader?.setOnImageAvailableListener(null, null) }
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        mediaProjection?.let { proj ->
            runCatching { proj.unregisterCallback(projectionCallback) }
            runCatching { proj.stop() }
        }
        mediaProjection = null
        runCatching { captureThread?.quitSafely() }
        captureThread = null
        captureHandler = null
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, ScreenShareService::class.java).apply { action = ACTION_STOP_SCREEN_SHARE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("স্ক্রিন শেয়ার চলছে • বৃষ্টি আপনার স্ক্রিন দেখছে ও কথা বলছে")
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "বন্ধ করুন", stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.screen_share_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.screen_share_channel_description)
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        releaseCaptureResourcesOnly()
        notifyContainerStopped()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START_SCREEN_SHARE = "com.example.action.START_SCREEN_SHARE"
        const val ACTION_STOP_SCREEN_SHARE = "com.example.action.STOP_SCREEN_SHARE"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        /**
         * Scales screen resolution cleanly so the longest edge stays <= [maxDim]
         * and dimensions are even integers for hardware-friendly PixelFormat.RGBA_8888 surfaces.
         */
        internal fun computeScaledDimensions(
            srcWidth: Int,
            srcHeight: Int,
            maxDim: Int = MAX_CAPTURE_DIMENSION
        ): Pair<Int, Int> {
            val safeW = srcWidth.coerceAtLeast(2)
            val safeH = srcHeight.coerceAtLeast(2)
            val largest = maxOf(safeW, safeH)
            val scale = if (largest > maxDim) maxDim.toFloat() / largest.toFloat() else 1f
            val scaledW = ((safeW * scale).roundToInt().coerceAtLeast(2) / 2) * 2
            val scaledH = ((safeH * scale).roundToInt().coerceAtLeast(2) / 2) * 2
            return scaledW.coerceAtLeast(2) to scaledH.coerceAtLeast(2)
        }

        fun start(context: Context, resultCode: Int, resultData: Intent) {
            val intent = Intent(context, ScreenShareService::class.java).apply {
                action = ACTION_START_SCREEN_SHARE
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, resultData)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.onFailure { err ->
                Log.e(TAG, "Failed to start ScreenShareService", err)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenShareService::class.java).apply {
                action = ACTION_STOP_SCREEN_SHARE
            }
            runCatching { context.startService(intent) }
        }
    }
}
