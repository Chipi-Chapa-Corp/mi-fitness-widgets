package dev.kitkat.s5widgets.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import dev.kitkat.s5widgets.model.HealthSnapshot
import dev.kitkat.s5widgets.model.ResolvedColors
import kotlin.math.min

object FloatingSleepRenderer {

    fun render(
        widthPx: Int,
        heightPx: Int,
        snapshot: HealthSnapshot,
        colors: ResolvedColors
    ): Bitmap {
        val w = widthPx.coerceAtLeast(240)
        val h = heightPx.coerceAtLeast(160)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val u = min(w / 320f, h / 192f)
        val contentW = 320f * u
        val contentH = 192f * u
        val ox = (w - contentW) / 2f
        val oy = (h - contentH) / 2f

        val pillH = 38f * u
        val avgText = if (snapshot.averageSleepMinutes > 0) {
            Glyphs.formatSleepMinutes(snapshot.averageSleepMinutes)
        } else {
            "—"
        }
        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.textPrimary
            textSize = 17.5f * u
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = -0.025f
        }
        val textW = numPaint.measureText(avgText)
        val pillW = (16f + 16f + 8f + 18f) * u + textW
        val pillRect = RectF(ox + 2f * u, oy, ox + 2f * u + pillW, oy + pillH)
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.surface
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillPaint)

        Glyphs.drawCrescentMoon(canvas, pillRect.left + 21f * u, pillRect.centerY(), 6.8f * u, colors.sleepAccent)
        Glyphs.drawCenteredText(canvas, avgText, pillRect.left + 35f * u, pillRect.centerY(), numPaint)

        val nights = snapshot.sleepNights.takeLast(7)
        val rowCount = maxOf(nights.size, 7)
        val gridTop = oy + pillH + 14f * u
        val axisH = 14f * u
        val gridBottom = oy + contentH - axisH - 4f * u
        val rowStep = (gridBottom - gridTop) / rowCount.toFloat()

        val labelX = ox + 4f * u
        val laneLeft = ox + 22f * u
        val laneRight = ox + contentW - 4f * u
        val laneW = laneRight - laneLeft

        val minHour = -0.5f
        val maxHour = 9.5f
        val spanHours = maxHour - minHour

        fun hourToX(hour: Float): Float {
            val frac = ((hour - minHour) / spanHours).coerceIn(0f, 1f)
            return laneLeft + frac * laneW
        }

        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.guideLine
            strokeWidth = 1.2f * u
        }
        val x00 = hourToX(0f)
        val x07 = hourToX(7f)
        canvas.drawLine(x00, gridTop, x00, gridBottom, guidePaint)
        canvas.drawLine(x07, gridTop, x07, gridBottom, guidePaint)

        val dayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 10f * u
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val barH = 9.5f * u

        nights.forEachIndexed { idx, night ->
            val isLatest = idx == nights.lastIndex
            val cy = gridTop + rowStep * (idx + 0.5f)
            dayPaint.color = if (isLatest) colors.textPrimary else colors.textMuted
            Glyphs.drawCenteredText(canvas, night.dayInitial, labelX, cy, dayPaint)

            val bx1 = hourToX(night.startHourFromMidnight)
            val bx2 = hourToX(night.endHourFromMidnight).coerceAtLeast(bx1 + barH)
            barPaint.color = when {
                isLatest -> colors.sleepBarNow
                night.durationMinutes < 395 -> colors.sleepBarShort
                else -> colors.sleepAccent
            }
            val rect = RectF(bx1, cy - barH / 2f, bx2, cy + barH / 2f)
            canvas.drawRoundRect(rect, barH / 2f, barH / 2f, barPaint)
        }

        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.textMuted
            textSize = 9.5f * u
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val axisY = oy + contentH - axisH / 2f
        Glyphs.drawCenteredText(canvas, "00:00", x00, axisY, axisPaint)
        Glyphs.drawCenteredText(canvas, "07:00", x07, axisY, axisPaint)

        return bitmap
    }
}
