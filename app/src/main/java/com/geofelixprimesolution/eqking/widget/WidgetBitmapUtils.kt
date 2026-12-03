package com.geofelixprimesolution.eqking.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.view.WindowManager
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.graphics.toColorInt
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Memory-safe bitmap sizing & downsampling helpers for Jetpack Glance / RemoteViews widgets,
 * enforcing the Android 17 RemoteViews bitmap IPC memory cap (6 * displayWidth * displayHeight bytes).
 */
object WidgetBitmapUtils {

    /**
     * Pure formula for the Android 17 RemoteViews bitmap IPC memory cap:
     * `6 * displayWidth * displayHeight` bytes.
     */
    fun computeMemoryCapBytes(displayWidthPx: Int, displayHeightPx: Int): Long {
        if (displayWidthPx <= 0 || displayHeightPx <= 0) return 0L
        return 6L * displayWidthPx.toLong() * displayHeightPx.toLong()
    }

    /**
     * Scales pixel dimensions down proportionally if `w * h * bytesPerPixel` exceeds
     * `capBytes / max(1, distinctImageCount)`.
     */
    fun scaleDimensionsToBudget(
        widthPx: Int,
        heightPx: Int,
        capBytes: Long,
        bytesPerPixel: Long = 4L,
        distinctImageCount: Int = 1
    ): Pair<Int, Int> {
        var w = max(1, widthPx)
        var h = max(1, heightPx)
        val perImageCap = capBytes / max(1, distinctImageCount)
        val estimatedBytes = w.toLong() * h.toLong() * max(1L, bytesPerPixel)
        if (estimatedBytes > perImageCap && perImageCap > 0L) {
            val scale = sqrt(perImageCap.toDouble() / estimatedBytes.toDouble())
            w = max(1, (w * scale).toInt())
            h = max(1, (h * scale).toInt())
        }
        return w to h
    }

    /**
     * Estimates the RemoteViews IPC bitmap cap (`6 * width * height` bytes) from
     * `WindowManager.currentWindowMetrics` on API 30+ (with displayMetrics fallback).
     */
    fun calculateWidgetMemoryCapBytes(context: Context): Long {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = context.getSystemService(WindowManager::class.java)
                ?.currentWindowMetrics?.bounds
            if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                return computeMemoryCapBytes(bounds.width(), bounds.height())
            }
        }
        val dm = context.resources.displayMetrics
        return computeMemoryCapBytes(dm.widthPixels, dm.heightPixels)
    }

    /**
     * Computes target pixel dimensions bounded by both widget dp dimensions and
     * the per-image byte ceiling (`cap / distinctImageCount`).
     */
    fun computeBoundedPixelSize(
        context: Context,
        maxWidthDp: Int,
        maxHeightDp: Int,
        bytesPerPixel: Long = 4L,
        distinctImageCount: Int = 1
    ): Pair<Int, Int> {
        val density = context.resources.displayMetrics.density
        val rawW = max(1, (maxWidthDp * density).toInt())
        val rawH = max(1, (maxHeightDp * density).toInt())
        return scaleDimensionsToBudget(
            widthPx = rawW,
            heightPx = rawH,
            capBytes = calculateWidgetMemoryCapBytes(context),
            bytesPerPixel = bytesPerPixel,
            distinctImageCount = distinctImageCount
        )
    }

    /**
     * Renders an EQ waveform bitmap capped to both the widget's target dp dimensions and the
     * RemoteViews memory budget. Call once in `provideGlance` before `provideContent` so
     * RemoteViews deduplicates the bitmap across `SizeMode.Responsive` buckets.
     */
    fun createBoundedEqWaveform(
        context: Context,
        bands: List<Float>,
        maxWidthDp: Int,
        maxHeightDp: Int,
        accentColor: Int = WidgetUtils.ACCENT_COLOR,
        distinctImageCount: Int = 1
    ): Bitmap {
        val (w, h) = computeBoundedPixelSize(
            context = context,
            maxWidthDp = maxWidthDp,
            maxHeightDp = maxHeightDp,
            bytesPerPixel = 4L,
            distinctImageCount = distinctImageCount
        )
        return WidgetUtils.drawEqWaveform(
            bands = bands,
            width = w.coerceIn(160, 720),
            height = h.coerceIn(48, 320),
            accentColor = accentColor
        )
    }

    /**
     * Safely downsamples and rounds album art for the Now Playing Glance widget,
     * falling back to a compact placeholder bitmap if no valid album art is present.
     */
    fun createBoundedAlbumArt(
        context: Context,
        source: Bitmap?,
        maxSizeDp: Int = 72,
        distinctImageCount: Int = 1
    ): Bitmap {
        val (w, h) = computeBoundedPixelSize(
            context = context,
            maxWidthDp = maxSizeDp,
            maxHeightDp = maxSizeDp,
            bytesPerPixel = 4L,
            distinctImageCount = distinctImageCount
        )
        val sizePx = min(w, h).coerceIn(64, 192)
        val cornerPx = sizePx * 0.16f

        val validSrc = source?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }
        return if (validSrc != null) {
            val scaled = validSrc.scale(sizePx, sizePx)
            val rounded = roundBitmap(scaled, cornerPx)
            if (scaled !== validSrc && !scaled.isRecycled) {
                scaled.recycle()
            }
            rounded
        } else {
            val placeholder = createPlaceholderArt(sizePx)
            val rounded = roundBitmap(placeholder, cornerPx)
            if (!placeholder.isRecycled) placeholder.recycle()
            rounded
        }
    }

    private fun createPlaceholderArt(size: Int): Bitmap {
        val bmp = createBitmap(size, size)
        val canvas = Canvas(bmp)
        canvas.drawColor("#241914".toColorInt())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#B3FF7011".toColorInt()
            textSize = size * 0.42f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("♪", size / 2f, size / 2f + paint.textSize / 3f, paint)
        return bmp
    }

    private fun roundBitmap(src: Bitmap, cornerPx: Float): Bitmap {
        val out = createBitmap(src.width, src.height)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(
            RectF(0f, 0f, src.width.toFloat(), src.height.toFloat()),
            cornerPx,
            cornerPx,
            paint
        )
        return out
    }
}
