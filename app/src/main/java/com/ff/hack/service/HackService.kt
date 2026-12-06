package com.ff.hack.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.ff.hack.overlay.EspOverlay
import com.ff.hack.vision.EnemyDetector
import kotlinx.coroutines.*

class HackService : Service() {

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        var espEnabled   = true
        var aimbotEnabled = true
        var sensitivity  = 50

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, HackService::class.java).apply {
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, HackService::class.java))
        }
    }

    private val CHANNEL_ID = "ff_hack_ch"
    private val NOTIF_ID   = 42

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var espOverlay: EspOverlay? = null

    private var screenW = 0
    private var screenH = 0
    private var screenDpi = 0

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIF_ID, buildNotification())
        espOverlay = EspOverlay(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, -1) ?: -1
        val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        else
            @Suppress("DEPRECATION") intent?.getParcelableExtra(EXTRA_RESULT_DATA)

        if (resultCode != -1 && resultData != null) {
            startCapture(resultCode, resultData)
        }
        return START_STICKY
    }

    // ─────────────── MediaProjection ───────────────

    private fun startCapture(resultCode: Int, data: Intent) {
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjection = mpm.getMediaProjection(resultCode, data)

        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        screenW   = metrics.widthPixels
        screenH   = metrics.heightPixels
        screenDpi = metrics.densityDpi

        // ImageReader: formato RGBA_8888, buffer de 2 frames
        imageReader = ImageReader.newInstance(screenW, screenH, PixelFormat.RGBA_8888, 2)

        virtualDisplay = mediaProjection!!.createVirtualDisplay(
            "ff_capture",
            screenW, screenH, screenDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader!!.surface,
            null, null
        )

        espOverlay?.show()
        startProcessingLoop()
    }

    // ─────────────── Loop de detecção ───────────────

    private fun startProcessingLoop() {
        scope.launch {
            while (isActive) {
                processFrame()
                delay(50) // ~20fps — suficiente, minimiza bateria
            }
        }
    }

    private fun processFrame() {
        val reader = imageReader ?: return
        val image  = reader.acquireLatestImage() ?: return

        try {
            val plane  = image.planes[0]
            val buffer = plane.buffer
            val pw     = plane.rowStride / plane.pixelStride
            val bitmap = Bitmap.createBitmap(pw, screenH, Bitmap.Config.ARGB_8888)
            bitmap.copyPixelsFromBuffer(buffer)

            // recortar se rowStride > width
            val frame = if (pw != screenW)
                Bitmap.createBitmap(bitmap, 0, 0, screenW, screenH)
            else bitmap

            val enemies = EnemyDetector.detect(frame, sensitivity)

            // ESP
            if (espEnabled) {
                espOverlay?.update(enemies)
            } else {
                espOverlay?.update(emptyList())
            }

            // Aimbot
            if (aimbotEnabled && enemies.isNotEmpty()) {
                val target = EnemyDetector.closestToCenter(enemies, screenW, screenH, aimAtHead = true)
                target?.let { AimAccessibility.aimAt(it, screenW, screenH) }
            }

            if (pw != screenW) frame.recycle()
            bitmap.recycle()

        } catch (e: Exception) {
            // frame inválido — ignora
        } finally {
            image.close()
        }
    }

    // ─────────────── Limpeza ───────────────

    override fun onDestroy() {
        scope.cancel()
        espOverlay?.hide()
        virtualDisplay?.release()
        mediaProjection?.stop()
        imageReader?.close()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ─────────────── Notificação ───────────────

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "Sistema", NotificationManager.IMPORTANCE_MIN)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Serviços do Sistema")
            .setContentText("Em execução")
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
}
