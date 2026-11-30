package com.example.hardware

import android.content.Context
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
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "JarvisScreenShareMgr"

object JarvisScreenShareManager {

    private val _isSharing = MutableStateFlow(false)
    val isSharing: StateFlow<Boolean> = _isSharing.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    @Volatile
    private var pendingResultCode: Int? = null

    @Volatile
    private var pendingData: Intent? = null

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    @Volatile
    private var latestBitmap: Bitmap? = null

    @Volatile
    private var lastFrameTimestampMs: Long = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.d(TAG, "MediaProjection stopped by system/user")
            tearDownProjectionOnly()
        }
    }

    fun createCaptureIntent(context: Context): Intent {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        return mpm.createScreenCaptureIntent()
    }

    fun startSharing(context: Context, resultCode: Int, data: Intent) {
        _lastError.value = null
        pendingResultCode = resultCode
        pendingData = data

        val serviceIntent = Intent(context, JarvisScreenShareService::class.java).apply {
            action = JarvisScreenShareService.ACTION_START_SCREEN_SHARE
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start screen share foreground service", e)
            _lastError.value = "Could not start Screen Share service: ${e.localizedMessage}"
            _isSharing.value = false
        }
    }

    fun initializeProjectionAfterForeground(context: Context) {
        val code = pendingResultCode
        val data = pendingData
        pendingResultCode = null
        pendingData = null

        if (code == null || data == null) {
            Log.w(TAG, "Missing pending projection token")
            return
        }

        tearDownProjectionOnly()

        try {
            val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mpm.getMediaProjection(code, data)
            if (projection == null) {
                _lastError.value = "Screen share permission was not granted."
                _isSharing.value = false
                return
            }

            val thread = HandlerThread("JarvisScreenShareThread").apply { start() }
            val handler = Handler(thread.looper)
            captureThread = thread
            captureHandler = handler

            val metrics = context.resources.displayMetrics
            val rawW = metrics.widthPixels.coerceAtLeast(720)
            val rawH = metrics.heightPixels.coerceAtLeast(1280)
            val scale = minOf(1f, 1080f / maxOf(rawW, rawH))
            val width = (rawW * scale).toInt().coerceAtLeast(360)
            val height = (rawH * scale).toInt().coerceAtLeast(640)
            val density = metrics.densityDpi.coerceAtLeast(160)

            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            reader.setOnImageAvailableListener({ ir ->
                var image: Image? = null
                try {
                    image = ir.acquireLatestImage() ?: return@setOnImageAvailableListener
                    val now = System.currentTimeMillis()
                    if (latestBitmap != null && now - lastFrameTimestampMs < 350L) {
                        return@setOnImageAvailableListener
                    }
                    val converted = convertImageToBitmap(image, width, height)
                    if (converted != null) {
                        latestBitmap = converted
                        lastFrameTimestampMs = now
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Frame capture warning", e)
                } finally {
                    try {
                        image?.close()
                    } catch (_: Exception) {}
                }
            }, handler)

            projection.registerCallback(projectionCallback, handler)

            val vd = projection.createVirtualDisplay(
                "JarvisScreenShareDisplay",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )

            mediaProjection = projection
            imageReader = reader
            virtualDisplay = vd
            _isSharing.value = true
            _lastError.value = null
            Log.i(TAG, "Screen sharing active (${width}x$height)")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize MediaProjection", e)
            _lastError.value = "Screen capture failed: ${e.localizedMessage}"
            tearDownProjectionOnly()
        }
    }

    fun captureScreenBitmap(): Bitmap? {
        if (!_isSharing.value) return null
        // Try pulling freshest frame directly if cached frame is stale or null
        try {
            val ir = imageReader
            if (ir != null) {
                val image = ir.acquireLatestImage()
                if (image != null) {
                    try {
                        val fresh = convertImageToBitmap(image, ir.width, ir.height)
                        if (fresh != null) {
                            latestBitmap = fresh
                            lastFrameTimestampMs = System.currentTimeMillis()
                        }
                    } finally {
                        image.close()
                    }
                }
            }
        } catch (_: Exception) {}

        val bmp = latestBitmap ?: return null
        return try {
            if (bmp.isRecycled) null else bmp.copy(Bitmap.Config.ARGB_8888, false)
        } catch (_: Exception) {
            null
        }
    }

    fun stopSharing(context: Context? = null) {
        tearDownProjectionOnly()
        context?.let {
            try {
                val stopIntent = Intent(it, JarvisScreenShareService::class.java).apply {
                    action = JarvisScreenShareService.ACTION_STOP_SCREEN_SHARE
                }
                it.startService(stopIntent)
            } catch (_: Exception) {
                try {
                    it.stopService(Intent(it, JarvisScreenShareService::class.java))
                } catch (_: Exception) {}
            }
        }
    }

    private fun tearDownProjectionOnly() {
        _isSharing.value = false
        latestBitmap = null
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {}
        virtualDisplay = null

        try {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
        } catch (_: Exception) {}
        imageReader = null

        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {}
        mediaProjection = null

        try {
            captureThread?.quitSafely()
        } catch (_: Exception) {}
        captureThread = null
        captureHandler = null
    }

    private fun convertImageToBitmap(image: Image, width: Int, height: Int): Bitmap? {
        return try {
            val planes = image.planes
            if (planes.isEmpty()) return null
            val buffer = planes[0].buffer ?: return null
            val pixelStride = planes[0].pixelStride
            val rowStride = planes[0].rowStride
            if (pixelStride <= 0 || width <= 0 || height <= 0) return null

            buffer.rewind()
            val paddedWidth = rowStride / pixelStride
            val expectedPaddedBytes = paddedWidth * height * 4

            if (paddedWidth == width && buffer.remaining() >= width * height * 4) {
                val directBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                directBmp.copyPixelsFromBuffer(buffer)
                return directBmp
            }

            // Safe direct buffer with padding to prevent IllegalArgumentException when last row has no padding
            val safeBuf = java.nio.ByteBuffer.allocateDirect(expectedPaddedBytes)
            val bytesToCopy = minOf(buffer.remaining(), expectedPaddedBytes)
            val tempBytes = ByteArray(minOf(bytesToCopy, 64 * 1024))
            var copied = 0
            while (copied < bytesToCopy) {
                val chunkSize = minOf(tempBytes.size, bytesToCopy - copied)
                buffer.get(tempBytes, 0, chunkSize)
                safeBuf.put(tempBytes, 0, chunkSize)
                copied += chunkSize
            }
            safeBuf.rewind()

            val paddedBitmap = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
            paddedBitmap.copyPixelsFromBuffer(safeBuf)

            if (paddedWidth == width) {
                paddedBitmap
            } else {
                val cropped = Bitmap.createBitmap(paddedBitmap, 0, 0, width, height)
                paddedBitmap.recycle()
                cropped
            }
        } catch (e: Exception) {
            Log.e(TAG, "Frame conversion error, falling back to pixel array", e)
            try {
                val planes = image.planes
                val buffer = planes[0].buffer ?: return null
                val pixelStride = planes[0].pixelStride
                val rowStride = planes[0].rowStride
                buffer.rewind()
                val pixels = IntArray(width * height)
                val rowBytes = ByteArray(rowStride)
                var pIdx = 0
                for (row in 0 until height) {
                    val available = minOf(rowStride, buffer.remaining())
                    if (available <= 0) break
                    buffer.get(rowBytes, 0, available)
                    for (col in 0 until width) {
                        val offset = col * pixelStride
                        if (offset + 3 < available) {
                            val r = rowBytes[offset].toInt() and 0xFF
                            val g = rowBytes[offset + 1].toInt() and 0xFF
                            val b = rowBytes[offset + 2].toInt() and 0xFF
                            val a = rowBytes[offset + 3].toInt() and 0xFF
                            pixels[pIdx++] = (a shl 24) or (r shl 16) or (g shl 8) or b
                        } else if (pIdx < pixels.size) {
                            pIdx++
                        }
                    }
                }
                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                bmp.setPixels(pixels, 0, width, 0, 0, width, height)
                bmp
            } catch (ex: Exception) {
                Log.e(TAG, "All frame conversion methods failed", ex)
                null
            }
        }
    }
}
