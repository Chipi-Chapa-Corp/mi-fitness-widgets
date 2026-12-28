package dev.kitkat.s5widgets.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import dev.kitkat.s5widgets.model.HealthSnapshot
import dev.kitkat.s5widgets.model.ResolvedColors
import dev.kitkat.s5widgets.model.SleepNight
import dev.kitkat.s5widgets.model.SleepStageKind
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

object FloatingSleepRenderer {

    private data class MetricColumn(
        val label: String,
        val value: String,
        val dotColor: Int?
    )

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

        val nights = snapshot.sleepNights.takeLast(7)
        val latest = nights.lastOrNull()

        val pillH = 38f * u
        val primaryMinutes = latest?.durationMinutes?.takeIf { it > 0 } ?: snapshot.averageSleepMinutes
        val primaryText = if (primaryMinutes > 0) {
            Glyphs.formatSleepMinutes(primaryMinutes)
        } else {
            "—"
        }
        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.textPrimary
            textSize = 17f * u
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = -0.025f
        }
        val textW = numPaint.measureText(primaryText)
        val leftPillW = (16f + 15f + 7f + 16f) * u + textW
        val leftPillRect = RectF(ox + 2f * u, oy, ox + 2f * u + leftPillW, oy + pillH)
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.surface
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(leftPillRect, pillH / 2f, pillH / 2f, pillPaint)

        Glyphs.drawCrescentMoon(canvas, leftPillRect.left + 20f * u, leftPillRect.centerY(), 6.6f * u, colors.sleepAccent)
        Glyphs.drawCenteredText(canvas, primaryText, leftPillRect.left + 33f * u, leftPillRect.centerY(), numPaint)

        val metrics = buildSecondaryMetrics(latest, snapshot.averageSleepMinutes, colors)
        if (metrics.isNotEmpty()) {
            val availableRightW = contentW - leftPillW - 10f * u
            drawSecondaryPill(
                canvas = canvas,
                rightEdge = ox + contentW - 2f * u,
                top = oy,
                pillH = pillH,
                maxWidth = availableRightW,
                u = u,
                metrics = metrics,
                colors = colors,
                pillPaint = pillPaint
            )
        }

        val rowCount = maxOf(nights.size, 7)
        val gridTop = oy + pillH + 13f * u
        val axisH = 14f * u
        val gridBottom = oy + contentH - axisH - 4f * u
        val rowStep = (gridBottom - gridTop) / rowCount.toFloat()

        val labelX = ox + 4f * u
        val laneLeft = ox + 22f * u
        val laneRight = ox + contentW - 4f * u
        val laneW = laneRight - laneLeft

        val earliestStart = nights.minOfOrNull { it.startHourFromMidnight } ?: 0f
        val latestEnd = nights.maxOfOrNull { it.endHourFromMidnight } ?: 7.5f
        val minHour = min(-0.5f, floor(earliestStart - 0.3f).coerceAtLeast(-4f))
        val maxHour = max(9.5f, ceil(latestEnd + 0.3f).coerceAtMost(13f))
        val spanHours = (maxHour - minHour).coerceAtLeast(6f)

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
        val barH = 10.2f * u

        nights.forEachIndexed { idx, night ->
            val isLatest = idx == nights.lastIndex
            val cy = gridTop + rowStep * (idx + 0.5f)
            dayPaint.color = if (isLatest) colors.textPrimary else colors.textMuted
            Glyphs.drawCenteredText(canvas, night.dayInitial, labelX, cy, dayPaint)

            val bx1 = hourToX(night.startHourFromMidnight)
            val bx2 = hourToX(night.endHourFromMidnight).coerceAtLeast(bx1 + barH)
            val barRect = RectF(bx1, cy - barH / 2f, bx2, cy + barH / 2f)

            val hasRenderableStages = night.stages.any { it.kind != SleepStageKind.SLEEPING }
            if (hasRenderableStages) {
                drawStagedBar(canvas, barRect, barH, u, night, isLatest, colors, barPaint, ::hourToX)
            } else {
                barPaint.color = when {
                    isLatest -> colors.sleepBarNow
                    night.durationMinutes < 395 -> colors.sleepBarShort
                    else -> colors.sleepAccent
                }
                canvas.drawRoundRect(barRect, barH / 2f, barH / 2f, barPaint)
            }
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

    private fun buildSecondaryMetrics(
        latest: SleepNight?,
        averageSleepMinutes: Int,
        colors: ResolvedColors
    ): List<MetricColumn> {
        if (latest == null) return emptyList()
        if (latest.hasDetailedStages) {
            return buildList {
                if (latest.deepMinutes > 0) {
                    add(MetricColumn("DEEP", Glyphs.formatSleepCompact(latest.deepMinutes), colors.sleepDeep))
                }
                if (latest.remMinutes > 0) {
                    add(MetricColumn("REM", Glyphs.formatSleepCompact(latest.remMinutes), colors.sleepRem))
                }
                when {
                    latest.awakeMinutes > 0 -> {
                        add(MetricColumn("WAKE", Glyphs.formatSleepCompact(latest.awakeMinutes), colors.sleepAwake))
                    }
                    averageSleepMinutes > 0 -> {
                        add(MetricColumn("7D AVG", Glyphs.formatSleepCompact(averageSleepMinutes), null))
                    }
                }
            }
        }
        return buildList {
            if (latest.awakeMinutes > 0) {
                add(MetricColumn("WAKE", Glyphs.formatSleepCompact(latest.awakeMinutes), colors.sleepAwake))
            } else {
                val window = "${Glyphs.formatHourClock(latest.startHourFromMidnight)}–${Glyphs.formatHourClock(latest.endHourFromMidnight)}"
                add(MetricColumn("BED–WAKE", window, null))
            }
            if (averageSleepMinutes > 0) {
                add(MetricColumn("7D AVG", Glyphs.formatSleepCompact(averageSleepMinutes), null))
            }
        }
    }

    private fun drawSecondaryPill(
        canvas: Canvas,
        rightEdge: Float,
        top: Float,
        pillH: Float,
        maxWidth: Float,
        u: Float,
        metrics: List<MetricColumn>,
        colors: ResolvedColors,
        pillPaint: Paint
    ) {
        if (maxWidth < 74f * u) return

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.textMuted
            textSize = 7.4f * u
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.04f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.textPrimary
            textSize = 11.2f * u
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = -0.02f
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        val dotR = 2.4f * u
        val dotGap = 3.5f * u
        val colGap = 11f * u
        val padX = 14f * u

        val active = metrics.toMutableList()
        fun measureCols(cols: List<MetricColumn>): List<Float> = cols.map { col ->
            val topW = (if (col.dotColor != null) dotR * 2f + dotGap else 0f) + labelPaint.measureText(col.label)
            val botW = valuePaint.measureText(col.value)
            max(topW, botW)
        }

        var widths = measureCols(active)
        var totalW = padX * 2f + widths.sum() + colGap * (active.size - 1)
        while (totalW > maxWidth && active.size > 1) {
            active.removeAt(active.lastIndex)
            widths = measureCols(active)
            totalW = padX * 2f + widths.sum() + colGap * (active.size - 1)
        }
        val pillW = min(totalW, maxWidth)
        val pillRect = RectF(rightEdge - pillW, top, rightEdge, top + pillH)
        canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillPaint)

        val innerW = pillW - padX * 2f
        val usedColsW = widths.sum()
        val gap = if (active.size > 1) ((innerW - usedColsW) / (active.size - 1)).coerceAtLeast(4f * u) else 0f

        var cursorX = pillRect.left + padX
        val labelY = top + 12.2f * u
        val valueY = top + 26.2f * u

        active.forEachIndexed { idx, col ->
            val cw = widths[idx]
            val cx = cursorX + cw / 2f
            val labelW = labelPaint.measureText(col.label)
            if (col.dotColor != null) {
                val topGroupW = dotR * 2f + dotGap + labelW
                val groupStart = cx - topGroupW / 2f
                dotPaint.color = col.dotColor
                canvas.drawCircle(groupStart + dotR, labelY, dotR, dotPaint)
                Glyphs.drawCenteredText(canvas, col.label, groupStart + dotR * 2f + dotGap, labelY, labelPaint)
            } else {
                Glyphs.drawCenteredText(canvas, col.label, cx - labelW / 2f, labelY, labelPaint)
            }

            val valW = valuePaint.measureText(col.value)
            Glyphs.drawCenteredText(canvas, col.value, cx - valW / 2f, valueY, valuePaint)

            cursorX += cw + gap
        }
    }

    private fun drawStagedBar(
        canvas: Canvas,
        barRect: RectF,
        barH: Float,
        u: Float,
        night: SleepNight,
        isLatest: Boolean,
        colors: ResolvedColors,
        paint: Paint,
        hourToX: (Float) -> Float
    ) {
        val clipPath = Path().apply {
            addRoundRect(barRect, barH / 2f, barH / 2f, Path.Direction.CW)
        }
        val alphaScale = if (isLatest) 255 else 225

        canvas.save()
        canvas.clipPath(clipPath)

        for (seg in night.stages) {
            if (seg.kind == SleepStageKind.AWAKE) continue
            val sx1 = hourToX(seg.startHourFromMidnight).coerceIn(barRect.left, barRect.right)
            val sx2 = hourToX(seg.endHourFromMidnight).coerceIn(barRect.left, barRect.right)
            if (sx2 <= sx1) continue
            val baseColor = when (seg.kind) {
                SleepStageKind.DEEP -> colors.sleepDeep
                SleepStageKind.REM -> colors.sleepRem
                SleepStageKind.LIGHT, SleepStageKind.SLEEPING -> colors.sleepLight
                SleepStageKind.AWAKE -> colors.sleepAwake
            }
            paint.color = ColorUtils.setAlphaComponent(baseColor, alphaScale)
            canvas.drawRect(sx1, barRect.top, sx2 + 0.5f, barRect.bottom, paint)
        }

        val wakeInset = 1.6f * u
        val minWakeW = 2.4f * u
        val wakeColor = ColorUtils.setAlphaComponent(colors.sleepAwake, if (isLatest) 255 else 215)
        for (seg in night.stages) {
            if (seg.kind != SleepStageKind.AWAKE) continue
            val raw1 = hourToX(seg.startHourFromMidnight)
            val raw2 = hourToX(seg.endHourFromMidnight)
            val mid = (raw1 + raw2) / 2f
            val halfW = max((raw2 - raw1) / 2f, minWakeW / 2f)
            val wx1 = (mid - halfW).coerceIn(barRect.left, barRect.right)
            val wx2 = (mid + halfW).coerceIn(barRect.left, barRect.right)
            if (wx2 <= wx1) continue
            paint.color = wakeColor
            canvas.drawRoundRect(
                RectF(wx1, barRect.top + wakeInset, wx2, barRect.bottom - wakeInset),
                1.4f * u,
                1.4f * u,
                paint
            )
        }

        canvas.restore()
    }
}
