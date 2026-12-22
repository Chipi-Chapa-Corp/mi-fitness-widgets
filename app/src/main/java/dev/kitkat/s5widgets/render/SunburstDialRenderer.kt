package dev.kitkat.s5widgets.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import dev.kitkat.s5widgets.model.HealthSnapshot
import dev.kitkat.s5widgets.model.ResolvedColors
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object SunburstDialRenderer {

    fun render(
        widthPx: Int,
        heightPx: Int,
        snapshot: HealthSnapshot,
        colors: ResolvedColors
    ): Bitmap {
        val size = min(widthPx, heightPx).coerceAtLeast(180)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val cx = size / 2f
        val cy = size / 2f
        val scale = size / 240f

        val rCore = 72f * scale
        val rStickStart = 78f * scale
        val maxStickLen = 34f * scale
        val minStickLen = 8f * scale

        val maxBucket = snapshot.hourlySteps.maxOfOrNull { it.steps }?.coerceAtLeast(800L) ?: 1000L
        val stickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.stepAccent
            style = Paint.Style.STROKE
            strokeWidth = 4.4f * scale
            strokeCap = Paint.Cap.ROUND
        }

        for (bucket in snapshot.hourlySteps) {
            val angleDeg = bucket.hourFloat * 15f - 90f
            val rad = Math.toRadians(angleDeg.toDouble())
            val ratio = (bucket.steps.toFloat() / maxBucket.toFloat()).coerceIn(0f, 1f)
            val len = minStickLen + ratio * (maxStickLen - minStickLen)
            val x1 = cx + rStickStart * cos(rad).toFloat()
            val y1 = cy + rStickStart * sin(rad).toFloat()
            val x2 = cx + (rStickStart + len) * cos(rad).toFloat()
            val y2 = cy + (rStickStart + len) * sin(rad).toFloat()
            canvas.drawLine(x1, y1, x2, y2, stickPaint)
        }

        val sleepStart = snapshot.lastNightSleepStartHour
        val sleepEnd = snapshot.lastNightSleepEndHour
        if (sleepStart != null && sleepEnd != null && sleepEnd > sleepStart) {
            val rSleep = 80f * scale
            val arcRect = RectF(cx - rSleep, cy - rSleep, cx + rSleep, cy + rSleep)
            val startDeg = sleepStart * 15f - 90f
            val sweepDeg = ((sleepEnd - sleepStart) * 15f).coerceIn(10f, 210f)
            val sleepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.sleepAccent
                style = Paint.Style.STROKE
                strokeWidth = 7.6f * scale
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawArc(arcRect, startDeg, sweepDeg, false, sleepPaint)
        }

        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.surface
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, rCore, corePaint)

        val hourPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.textMuted
            textSize = 9.2f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        Glyphs.drawCenteredText(canvas, "00", cx, cy - 56f * scale, hourPaint)
        Glyphs.drawCenteredText(canvas, "06", cx + 56f * scale, cy, hourPaint)
        Glyphs.drawCenteredText(canvas, "12", cx, cy + 56f * scale, hourPaint)
        Glyphs.drawCenteredText(canvas, "18", cx - 56f * scale, cy, hourPaint)

        if (sleepStart != null && sleepEnd != null) {
            val midHour = (sleepStart + sleepEnd) / 2f
            val midRad = Math.toRadians((midHour * 15f - 90f).toDouble())
            val mx = cx + 52f * scale * cos(midRad).toFloat()
            val my = cy + 52f * scale * sin(midRad).toFloat()
            Glyphs.drawCrescentMoon(canvas, mx, my, 4.8f * scale, colors.sleepAccent)
        }

        Glyphs.drawFootsteps(canvas, cx, cy - 22f * scale, 17f * scale, colors.stepAccent)

        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.textPrimary
            textSize = 29f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            letterSpacing = -0.03f
        }
        Glyphs.drawCenteredText(canvas, Glyphs.formatSteps(snapshot.todaySteps), cx, cy + 7f * scale, numPaint)

        return bitmap
    }
}
