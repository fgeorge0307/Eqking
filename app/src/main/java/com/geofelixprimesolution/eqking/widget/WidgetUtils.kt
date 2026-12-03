package com.geofelixprimesolution.eqking.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt

/**
 * Shared utility for drawing EQ waveforms into a Bitmap for use in RemoteViews widgets.
 */
object WidgetUtils {

    /** Orange accent color matching the app theme (#FF7011) */
    val ACCENT_COLOR = "#FFFF7011".toColorInt()

    /**
     * Renders an 8-band EQ waveform into a Bitmap.
     * @param bands  List of 8 float values in range [-1, 1]
     * @param width  Bitmap width in pixels
     * @param height Bitmap height in pixels
     * @param accentColor Line + fill top color
     */
    fun drawEqWaveform(
        bands: List<Float>,
        width: Int,
        height: Int,
        accentColor: Int = ACCENT_COLOR
    ): Bitmap {
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)

        val paddingH = width * 0.04f
        val paddingV = height * 0.1f
        val activeWidth = width - paddingH * 2
        val activeHeight = height - paddingV * 2
        val centerY = height / 2f

        // Center dashed line
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(40, 255, 255, 255)
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
        }
        val dashInterval = 12f
        var x = paddingH
        while (x < width - paddingH) {
            canvas.drawLine(x, centerY, (x + dashInterval / 2).coerceAtMost(width - paddingH), centerY, dashPaint)
            x += dashInterval
        }

        val size = bands.size
        val stepX = if (size > 1) activeWidth / (size - 1) else activeWidth

        // Build smooth cubic bezier path
        val linePath = Path()
        val fillPath = Path()

        for (i in bands.indices) {
            val bx = paddingH + i * stepX
            val by = centerY - (bands[i] * (activeHeight / 2f))

            if (i == 0) {
                linePath.moveTo(bx, by)
                fillPath.moveTo(bx, by)
            } else {
                val prevX = paddingH + (i - 1) * stepX
                val prevY = centerY - (bands[i - 1] * (activeHeight / 2f))
                val cpX = prevX + (bx - prevX) / 2f
                linePath.cubicTo(cpX, prevY, cpX, by, bx, by)
                fillPath.cubicTo(cpX, prevY, cpX, by, bx, by)
            }
        }

        fillPath.lineTo(paddingH + (size - 1) * stepX, height.toFloat())
        fillPath.lineTo(paddingH, height.toFloat())
        fillPath.close()

        // Fill gradient
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(
                0f, paddingV,
                0f, height.toFloat(),
                intArrayOf(
                    Color.argb(100, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                    Color.argb(0, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
                ),
                null,
                android.graphics.Shader.TileMode.CLAMP
            )
            style = Paint.Style.FILL
        }
        canvas.drawPath(fillPath, fillPaint)

        // Line stroke
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            strokeWidth = height * 0.055f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(linePath, linePaint)

        // Control dot per band
        val dotOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = "#14131A".toColorInt()
            style = Paint.Style.FILL
        }
        val dotInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.FILL
        }
        val outerR = height * 0.07f
        val innerR = height * 0.04f
        for (i in bands.indices) {
            val bx = paddingH + i * stepX
            val by = centerY - (bands[i] * (activeHeight / 2f))
            canvas.drawCircle(bx, by, outerR, dotOuterPaint)
            canvas.drawCircle(bx, by, innerR, dotInnerPaint)
        }

        return bitmap
    }
}
