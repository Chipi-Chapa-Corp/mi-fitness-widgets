package dev.kitkat.s5widgets.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import dev.kitkat.s5widgets.model.CalendarDayStat
import dev.kitkat.s5widgets.model.HealthSnapshot
import dev.kitkat.s5widgets.model.ResolvedColors
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.min

object NotchedCalendarRenderer {

    private const val LOGICAL_W = 368f
    private const val LOGICAL_H = 292f

    fun rowsNeeded(snapshot: HealthSnapshot): Int =
        ((snapshot.monthGridDays.size + 6) / 7).coerceAtLeast(5)

    fun hasBottomCutout(snapshot: HealthSnapshot): Boolean =
        rowsNeeded(snapshot) <= 5 && (snapshot.monthGridDays.size % 7 in 1..4)

    fun resolveSelectedDay(snapshot: HealthSnapshot, selectedDate: LocalDate?): CalendarDayStat? {
        if (selectedDate == null) return null
        val all = snapshot.previousEarDays + snapshot.monthGridDays
        val match = all.firstOrNull { it.date == selectedDate } ?: return null
        return if (match.isFuture || match.isToday) null else match
    }

    fun render(
        widthPx: Int,
        heightPx: Int,
        snapshot: HealthSnapshot,
        dailyGoal: Long,
        colors: ResolvedColors,
        selectedDate: LocalDate? = null
    ): Bitmap {
        val w = widthPx.coerceAtLeast(260)
        val h = heightPx.coerceAtLeast(200)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val u = min(w / LOGICAL_W, h / LOGICAL_H)
        val ox = (w - LOGICAL_W * u) / 2f
        val oy = (h - LOGICAL_H * u) / 2f

        canvas.save()
        canvas.translate(ox, oy)
        canvas.scale(u, u)

        val rowsNeeded = rowsNeeded(snapshot)
        val hasBottomCutout = hasBottomCutout(snapshot)
        val selectedStat = resolveSelectedDay(snapshot, selectedDate)
        val activeDate = selectedStat?.date
        val displayedSteps = selectedStat?.steps ?: snapshot.todaySteps

        val bodyPath = buildNotchedBodyPath(hasBottomCutout)
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.surface
            style = Paint.Style.FILL
        }
        canvas.drawPath(bodyPath, bodyPaint)

        val topPillRect = RectF(0f, 0f, 146f, 44f)
        val topPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.surfaceInverse
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(topPillRect, 22f, 22f, topPillPaint)

        val topStepsText = Glyphs.formatSteps(displayedSteps)
        val topNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.textOnInverse
            textSize = 19.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = -0.03f
        }
        val textW = topNumPaint.measureText(topStepsText)
        val iconW = 14f
        val iconGap = 8f
        val groupStart = (topPillRect.width() - (iconW + iconGap + textW)) / 2f
        Glyphs.drawFootsteps(canvas, groupStart + iconW / 2f, 22f, 16.5f, colors.stepAccent)
        Glyphs.drawCenteredText(canvas, topStepsText, groupStart + iconW + iconGap, 22f, topNumPaint)

        val gridPadX = 14f
        val colW = (LOGICAL_W - gridPadX * 2f) / 7f

        if (snapshot.previousEarDays.size == 4) {
            drawWeekRow(
                canvas = canvas,
                days = List(3) { null } + snapshot.previousEarDays,
                rowCenterY = 23f,
                gridPadX = gridPadX,
                colW = colW,
                circleDiameter = 31f,
                dailyGoal = dailyGoal,
                colors = colors,
                isEarRow = true,
                selectedDate = activeDate
            )
        }

        val wdPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.textMuted
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val weekdays = listOf("M", "T", "W", "T", "F", "S", "S")
        weekdays.forEachIndexed { col, letter ->
            val cx = gridPadX + colW * (col + 0.5f)
            Glyphs.drawCenteredText(canvas, letter, cx, 67.5f, wdPaint)
        }

        val circleDiam = if (rowsNeeded <= 5) 31f else 28f
        val firstRowY = if (rowsNeeded <= 5) 96f else 92f
        val rowPitch = if (rowsNeeded <= 5) 42f else 36.8f

        for (r in 0 until rowsNeeded) {
            val rowDays = (0 until 7).map { c ->
                val idx = r * 7 + c
                snapshot.monthGridDays.getOrNull(idx)
            }
            val rowCenterY = firstRowY + r * rowPitch
            drawWeekRow(
                canvas = canvas,
                days = rowDays,
                rowCenterY = rowCenterY,
                gridPadX = gridPadX,
                colW = colW,
                circleDiameter = circleDiam,
                dailyGoal = dailyGoal,
                colors = colors,
                isEarRow = false,
                selectedDate = activeDate
            )
        }

        if (hasBottomCutout) {
            val brPillRect = RectF(232f, 254f, 368f, 292f)
            val brPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.surface
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(brPillRect, 19f, 19f, brPaint)

            val pillLabel = if (selectedStat != null) {
                val shortMonth = selectedStat.date.month.getDisplayName(TextStyle.SHORT, Locale.US)
                "${selectedStat.date.dayOfMonth} $shortMonth"
            } else {
                snapshot.monthName
            }
            val monthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.textPrimary
                textSize = 14f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                letterSpacing = -0.01f
            }
            Glyphs.drawCenteredText(canvas, pillLabel, brPillRect.centerX(), brPillRect.centerY(), monthPaint)
        }

        canvas.restore()
        return bitmap
    }

    private fun buildNotchedBodyPath(hasBottomCutout: Boolean): Path {
        val w = LOGICAL_W
        val h = LOGICAL_H
        val p = Path()

        p.moveTo(177f, 0f)
        p.lineTo(w - 26f, 0f)
        p.arcTo(RectF(w - 52f, 0f, w, 52f), -90f, 90f, false)

        if (hasBottomCutout) {
            p.lineTo(w, 226f)
            p.arcTo(RectF(w - 38f, 207f, w, 245f), 0f, 90f, false)
            p.lineTo(251f, 245f)
            p.arcTo(RectF(223f, 245f, 279f, 301f), -90f, -90f, false)
            p.arcTo(RectF(185f, 254f, 223f, h), 0f, 90f, false)
        } else {
            p.lineTo(w, h - 26f)
            p.arcTo(RectF(w - 52f, h - 52f, w, h), 0f, 90f, false)
        }

        p.lineTo(26f, h)
        p.arcTo(RectF(0f, h - 52f, 52f, h), 90f, 90f, false)
        p.lineTo(0f, 75f)
        p.arcTo(RectF(0f, 53f, 44f, 97f), 180f, 90f, false)
        p.lineTo(124f, 53f)
        p.arcTo(RectF(93f, -9f, 155f, 53f), 90f, -90f, false)
        p.arcTo(RectF(155f, 0f, 199f, 44f), 180f, 90f, false)
        p.close()
        return p
    }

    private fun drawWeekRow(
        canvas: Canvas,
        days: List<CalendarDayStat?>,
        rowCenterY: Float,
        gridPadX: Float,
        colW: Float,
        circleDiameter: Float,
        dailyGoal: Long,
        colors: ResolvedColors,
        isEarRow: Boolean,
        selectedDate: LocalDate?
    ) {
        val radius = circleDiameter / 2f
        val safeGoal = dailyGoal.coerceAtLeast(1L)
        val midThreshold = (safeGoal * 0.5f).toLong()

        fun isHighlighted(d: CalendarDayStat?): Boolean =
            d != null && ((selectedDate != null && d.date == selectedDate) || (selectedDate == null && d.isToday))

        fun isGoalHit(d: CalendarDayStat?): Boolean =
            d != null && !d.isFuture && !isHighlighted(d) && d.steps >= safeGoal

        val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isEarRow) colors.stepPrevBg else colors.stepAccent
            style = Paint.Style.FILL
        }

        var c = 0
        while (c < 7) {
            if (isGoalHit(days[c])) {
                var end = c
                while (end + 1 < 7 && isGoalHit(days[end + 1])) end++
                val x1 = gridPadX + colW * (c + 0.5f) - radius
                val x2 = gridPadX + colW * (end + 0.5f) + radius
                canvas.drawRoundRect(
                    RectF(x1, rowCenterY - radius, x2, rowCenterY + radius),
                    radius,
                    radius,
                    streakPaint
                )
                c = end + 1
            } else {
                c++
            }
        }

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val ringTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.0f
            color = ColorUtils.setAlphaComponent(colors.stepAccent, if (isEarRow) 36 else 44)
        }
        val ringArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.1f
            strokeCap = Paint.Cap.ROUND
            color = if (isEarRow) colors.stepPrevBg else colors.stepAccent
        }
        val todayOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.1f
            color = colors.surfaceInverse
        }
        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = if (circleDiameter >= 32f) 13f else 11.5f
            textAlign = Paint.Align.CENTER
        }

        for (col in 0 until 7) {
            val d = days[col] ?: continue
            val cx = gridPadX + colW * (col + 0.5f)
            val label = d.date.dayOfMonth.toString()
            val highlighted = isHighlighted(d)

            when {
                highlighted -> {
                    bgPaint.color = colors.surfaceInverse
                    canvas.drawCircle(cx, rowCenterY, radius, bgPaint)
                    numPaint.color = colors.textOnInverse
                    numPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                isGoalHit(d) -> {
                    numPaint.color = if (isEarRow && colors.isDark) colors.textPrimary else colors.stepOnAccent
                    numPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                !d.isFuture && d.steps > 0L -> {
                    val progress = (d.steps.toFloat() / safeGoal.toFloat()).coerceIn(0.05f, 0.99f)
                    if (d.steps >= midThreshold) {
                        bgPaint.color = colors.stepMidBg
                        canvas.drawCircle(cx, rowCenterY, radius - 1.5f, bgPaint)
                    } else {
                        bgPaint.color = ColorUtils.setAlphaComponent(colors.stepAccent, if (isEarRow) 18 else 26)
                        canvas.drawCircle(cx, rowCenterY, radius - 1.5f, bgPaint)
                    }
                    val arcR = radius - 1.2f
                    val arcRect = RectF(cx - arcR, rowCenterY - arcR, cx + arcR, rowCenterY + arcR)
                    canvas.drawCircle(cx, rowCenterY, arcR, ringTrackPaint)
                    canvas.drawArc(arcRect, -90f, progress * 360f, false, ringArcPaint)

                    numPaint.color = when {
                        d.steps >= midThreshold -> colors.stepMidText
                        d.isPreviousMonth -> colors.textMuted
                        else -> colors.textPrimary
                    }
                    numPaint.typeface = Typeface.create(
                        Typeface.SANS_SERIF,
                        if (d.steps >= midThreshold) Typeface.BOLD else Typeface.NORMAL
                    )
                }
                d.isFuture -> {
                    numPaint.color = colors.textFuture
                    numPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                }
                d.isPreviousMonth -> {
                    numPaint.color = colors.textMuted
                    numPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                }
                else -> {
                    numPaint.color = colors.textPrimary
                    numPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                }
            }

            if (d.isToday && !highlighted) {
                canvas.drawCircle(cx, rowCenterY, radius - 1.1f, todayOutlinePaint)
                numPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }

            Glyphs.drawCenteredText(canvas, label, cx, rowCenterY, numPaint)
        }
    }
}
