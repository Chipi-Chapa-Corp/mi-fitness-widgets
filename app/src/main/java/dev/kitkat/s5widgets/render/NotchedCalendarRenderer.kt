package dev.kitkat.s5widgets.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import dev.kitkat.s5widgets.model.CalendarDayStat
import dev.kitkat.s5widgets.model.HealthSnapshot
import dev.kitkat.s5widgets.model.ResolvedColors
import kotlin.math.min

object NotchedCalendarRenderer {

    private const val LOGICAL_W = 368f
    private const val LOGICAL_H = 292f

    fun render(
        widthPx: Int,
        heightPx: Int,
        snapshot: HealthSnapshot,
        dailyGoal: Long,
        colors: ResolvedColors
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

        val rowsNeeded = ((snapshot.monthGridDays.size + 6) / 7).coerceAtLeast(5)
        val hasBottomCutout = rowsNeeded <= 5 && (snapshot.monthGridDays.size % 7 in 1..4)

        val bodyPath = buildNotchedBodyPath(hasBottomCutout)
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.surface
            style = Paint.Style.FILL
        }
        canvas.drawPath(bodyPath, bodyPaint)

        val topPillRect = RectF(0f, 0f, 148f, 46f)
        val topPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.surfaceInverse
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(topPillRect, 23f, 23f, topPillPaint)

        val topStepsText = Glyphs.formatSteps(snapshot.todaySteps)
        val topNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.textOnInverse
            textSize = 20f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = -0.03f
        }
        val textW = topNumPaint.measureText(topStepsText)
        val iconW = 14f
        val iconGap = 8f
        val groupStart = (topPillRect.width() - (iconW + iconGap + textW)) / 2f
        Glyphs.drawFootsteps(canvas, groupStart + iconW / 2f, 23f, 17f, colors.stepAccent)
        Glyphs.drawCenteredText(canvas, topStepsText, groupStart + iconW + iconGap, 23f, topNumPaint)

        val gridPadX = 14f
        val colW = (LOGICAL_W - gridPadX * 2f) / 7f

        if (snapshot.previousEarDays.size == 4) {
            drawWeekRow(
                canvas = canvas,
                days = List(3) { null } + snapshot.previousEarDays,
                rowCenterY = 25f,
                gridPadX = gridPadX,
                colW = colW,
                circleDiameter = 34f,
                dailyGoal = dailyGoal,
                colors = colors,
                isEarRow = true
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
            Glyphs.drawCenteredText(canvas, letter, cx, 66f, wdPaint)
        }

        val firstRowY = 93f
        val bottomY = if (hasBottomCutout) 264f else 270f
        val rowPitch = if (rowsNeeded > 1) (bottomY - firstRowY) / (rowsNeeded - 1).toFloat() else 42f
        val circleDiam = if (rowsNeeded <= 5) 34f else 29f

        for (r in 0 until rowsNeeded) {
            val rowDays = (0 until 7).map { c ->
                val idx = r * 7 + c
                snapshot.monthGridDays.getOrNull(idx)
            }
            drawWeekRow(
                canvas = canvas,
                days = rowDays,
                rowCenterY = firstRowY + r * rowPitch,
                gridPadX = gridPadX,
                colW = colW,
                circleDiameter = circleDiam,
                dailyGoal = dailyGoal,
                colors = colors,
                isEarRow = false
            )
        }

        if (hasBottomCutout) {
            val brPillRect = RectF(234f, 252f, 368f, 292f)
            val brPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.surface
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(brPillRect, 20f, 20f, brPaint)

            val monthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.textPrimary
                textSize = 14f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                letterSpacing = -0.01f
            }
            Glyphs.drawCenteredText(canvas, snapshot.monthName, brPillRect.centerX(), brPillRect.centerY(), monthPaint)
        }

        canvas.restore()
        return bitmap
    }

    private fun buildNotchedBodyPath(hasBottomCutout: Boolean): Path {
        val w = LOGICAL_W
        val h = LOGICAL_H
        val p = Path()

        p.moveTo(181f, 0f)
        p.lineTo(w - 28f, 0f)
        p.arcTo(RectF(w - 56f, 0f, w, 56f), -90f, 90f, false)

        if (hasBottomCutout) {
            p.lineTo(w, 218f)
            p.arcTo(RectF(w - 48f, 194f, w, 242f), 0f, 90f, false)
            p.lineTo(254f, 242f)
            p.arcTo(RectF(224f, 242f, 284f, 302f), -90f, -90f, false)
            p.arcTo(RectF(184f, 252f, 224f, h), 0f, 90f, false)
        } else {
            p.lineTo(w, h - 28f)
            p.arcTo(RectF(w - 56f, h - 56f, w, h), 0f, 90f, false)
        }

        p.lineTo(28f, h)
        p.arcTo(RectF(0f, h - 56f, 56f, h), 90f, 90f, false)
        p.lineTo(0f, 82f)
        p.arcTo(RectF(0f, 56f, 52f, 108f), 180f, 90f, false)
        p.lineTo(125f, 56f)
        p.arcTo(RectF(92f, -10f, 158f, 56f), 90f, -90f, false)
        p.arcTo(RectF(158f, 0f, 204f, 46f), 180f, 90f, false)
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
        isEarRow: Boolean
    ) {
        val radius = circleDiameter / 2f
        val midThreshold = (dailyGoal * 0.6f).toLong()

        fun isGoalHit(d: CalendarDayStat?): Boolean =
            d != null && !d.isFuture && !d.isToday && d.steps >= dailyGoal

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
        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = if (circleDiameter >= 32f) 13f else 11.5f
            textAlign = Paint.Align.CENTER
        }

        for (col in 0 until 7) {
            val d = days[col] ?: continue
            val cx = gridPadX + colW * (col + 0.5f)
            val label = d.date.dayOfMonth.toString()

            when {
                d.isToday -> {
                    bgPaint.color = colors.surfaceInverse
                    canvas.drawCircle(cx, rowCenterY, radius, bgPaint)
                    numPaint.color = colors.textOnInverse
                    numPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                isGoalHit(d) -> {
                    numPaint.color = if (isEarRow && colors.isDark) colors.textPrimary else colors.stepOnAccent
                    numPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                !d.isFuture && d.steps >= midThreshold -> {
                    bgPaint.color = colors.stepMidBg
                    canvas.drawCircle(cx, rowCenterY, radius, bgPaint)
                    numPaint.color = colors.stepMidText
                    numPaint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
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

            Glyphs.drawCenteredText(canvas, label, cx, rowCenterY, numPaint)
        }
    }
}
