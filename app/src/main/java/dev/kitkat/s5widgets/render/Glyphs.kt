package dev.kitkat.s5widgets.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.util.Locale

object Glyphs {

    fun formatSteps(steps: Long): String {
        val raw = steps.coerceAtLeast(0L).toString()
        val sb = StringBuilder()
        for (i in raw.indices) {
            if (i > 0 && (raw.length - i) % 3 == 0) sb.append(' ')
            sb.append(raw[i])
        }
        return sb.toString()
    }

    fun formatSleepMinutes(minutes: Int): String {
        val safe = minutes.coerceAtLeast(0)
        val h = safe / 60
        val m = safe % 60
        return "${h}h ${m}m"
    }

    fun formatSleepCompact(minutes: Int): String {
        val safe = minutes.coerceAtLeast(0)
        val h = safe / 60
        val m = safe % 60
        return when {
            h == 0 -> "${m}m"
            m == 0 -> "${h}h"
            else -> "${h}h ${m}m"
        }
    }

    fun formatHourClock(hourFromMidnight: Float): String {
        val totalMins = ((hourFromMidnight * 60f).toInt() % 1440 + 1440) % 1440
        return String.format(Locale.US, "%02d:%02d", totalMins / 60, totalMins % 60)
    }

    fun formatDuration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val s = safe % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
    }

    fun drawFootsteps(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        val rx = size * 0.17f
        val ry = size * 0.28f

        canvas.save()
        canvas.translate(cx - size * 0.22f, cy - size * 0.10f)
        canvas.rotate(-12f)
        canvas.drawOval(RectF(-rx, -ry, rx, ry), paint)
        canvas.restore()

        canvas.save()
        canvas.translate(cx + size * 0.22f, cy + size * 0.12f)
        canvas.rotate(10f)
        canvas.drawOval(RectF(-rx, -ry, rx, ry), paint)
        canvas.restore()
    }

    fun drawCrescentMoon(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        val outer = Path().apply {
            addCircle(cx, cy, radius, Path.Direction.CW)
        }
        val cutout = Path().apply {
            addCircle(cx + radius * 0.48f, cy - radius * 0.36f, radius * 0.86f, Path.Direction.CW)
        }
        outer.op(cutout, Path.Op.DIFFERENCE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        canvas.drawPath(outer, paint)
    }

    fun drawRunner(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = size * 0.125f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val s = size / 24f
        val ox = cx - size / 2f
        val oy = cy - size / 2f

        canvas.drawCircle(ox + 14.5f * s, oy + 4.5f * s, 2.2f * s, fill)

        val arms = Path().apply {
            moveTo(ox + 9.2f * s, oy + 10.6f * s)
            lineTo(ox + 12.5f * s, oy + 8.5f * s)
            lineTo(ox + 15.6f * s, oy + 10.6f * s)
            lineTo(ox + 18.2f * s, oy + 9.4f * s)
        }
        canvas.drawPath(arms, stroke)

        val bodyAndLegs = Path().apply {
            moveTo(ox + 12.5f * s, oy + 8.5f * s)
            lineTo(ox + 10.5f * s, oy + 14.2f * s)
            lineTo(ox + 14.5f * s, oy + 16.6f * s)
            lineTo(ox + 13.5f * s, oy + 21.0f * s)
            moveTo(ox + 10.5f * s, oy + 14.2f * s)
            lineTo(ox + 7.0f * s, oy + 17.6f * s)
        }
        canvas.drawPath(bodyAndLegs, stroke)
    }

    fun drawCenteredText(canvas: Canvas, text: String, cx: Float, cy: Float, paint: Paint) {
        val fm = paint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, cx, baseline, paint)
    }
}
