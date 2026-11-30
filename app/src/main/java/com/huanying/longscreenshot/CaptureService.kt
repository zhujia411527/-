package com.huanying.longscreenshot

import android.app.*
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.provider.MediaStore
import android.content.ContentValues
import java.io.OutputStream
import java.nio.ByteBuffer

/**
 * MVP capture engine. Captures several viewport frames while AccessibilityService scrolls.
 * Production stitching should align overlapping frames before composing; this starter stores
 * each frame independently to avoid pretending a basic vertical concat is seam-free.
 */
class CaptureService : Service() {
    companion object {
        const val ACTION_PAUSE = "com.huanying.longscreenshot.PAUSE"
        const val ACTION_RESUME = "com.huanying.longscreenshot.RESUME"
        const val ACTION_STOP = "com.huanying.longscreenshot.STOP"
    }
    @Volatile private var paused = false
    @Volatile private var stopping = false
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null
    private lateinit var worker: Handler
    private var frames = 0
    private val maxFrames = 8
    private val bitmaps = mutableListOf<Bitmap>()

    override fun onCreate() {
        super.onCreate()
        val thread = HandlerThread("capture-worker").apply { start() }
        worker = Handler(thread.looper)
        val channel = "longshot_capture"
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(channel, "长截图捕获", NotificationManager.IMPORTANCE_LOW))
        }
        val notification = Notification.Builder(this, channel)
            .setContentTitle("幻影长截图正在运行")
            .setContentText("正在捕获屏幕画面")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .build()
        startForeground(9, notification)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> { paused = true; return START_NOT_STICKY }
            ACTION_RESUME -> { paused = false; if (frames < maxFrames) captureFrame(); return START_NOT_STICKY }
            ACTION_STOP -> { stopping = true; saveFrames(); stopSelf(); return START_NOT_STICKY }
        }
        val code = intent?.getIntExtra("resultCode", Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data = intent?.getParcelableExtra<Intent>("projectionData")
        if (data == null || code != Activity.RESULT_OK) { stopSelf(); return START_NOT_STICKY }
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = manager.getMediaProjection(code, data)
        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopSelf() }
        }, worker)
        val metrics = resources.displayMetrics
        reader = ImageReader.newInstance(metrics.widthPixels, metrics.heightPixels, PixelFormat.RGBA_8888, 2)
        display = projection?.createVirtualDisplay("HuanYingCapture", metrics.widthPixels, metrics.heightPixels,
            metrics.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader?.surface, null, worker)
        captureFrame()
        return START_NOT_STICKY
    }

    private fun captureFrame() {
        if (stopping || paused) return
        worker.postDelayed({
            if (stopping || paused) return@postDelayed
            val image = reader?.acquireLatestImage()
            if (image != null) {
                image.use { bitmaps.add(imageToBitmap(it)) }
                frames++
            }
            if (frames >= maxFrames) {
                saveFrames()
                stopSelf()
            } else {
                ScrollAccessibilityService.instance?.scrollOnePage {
                    if (!paused && !stopping) captureFrame()
                } ?: run { if (!paused && !stopping) captureFrame() }
            }
        }, 500)
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val buffer: ByteBuffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * image.width
        val padded = Bitmap.createBitmap(image.width + rowPadding / pixelStride, image.height, Bitmap.Config.ARGB_8888)
        padded.copyPixelsFromBuffer(buffer)
        return Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
    }

    private fun saveFrames() {
        if (bitmaps.isEmpty()) return
        val stitched = try {
            LongImageStitcher.stitch(bitmaps).bitmap
        } catch (_: Exception) {
            bitmaps.first().copy(Bitmap.Config.ARGB_8888, false)
        }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "HuanYing_Long_${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/HuanYingLongScreenshot")
        }
        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        if (uri != null) contentResolver.openOutputStream(uri)?.use { out ->
            stitched.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        stitched.recycle()
        bitmaps.forEach { if (!it.isRecycled) it.recycle() }
        bitmaps.clear()
    }

    override fun onDestroy() {
        display?.release(); reader?.close(); projection?.stop()
        bitmaps.forEach { if (!it.isRecycled) it.recycle() }
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
