package dev.kitkat.s5widgets.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import dev.kitkat.s5widgets.model.HealthSnapshot
import dev.kitkat.s5widgets.model.ResolvedColors
import dev.kitkat.s5widgets.model.RoutePoint
import java.util.Locale
import kotlin.math.min
import kotlin.math.sin

object FloatingRouteRenderer {

    fun render(
        widthPx: Int,
        heightPx: Int,
        snapshot: HealthSnapshot,
        colors: ResolvedColors
    ): Bitmap {
        val w = widthPx.coerceAtLeast(200)
        val h = heightPx.coerceAtLeast(200)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val u = min(w / 238f, h / 224f)
        val contentW = 238f * u
        val contentH = 224f * u
        val ox = (w - contentW) / 2f
        val oy = (h - contentH) / 2f

        val workout = snapshot.lastWorkout
        val points = if (workout != null && workout.points.size >= 2) {
            workout.points
        } else {
            fallbackWave()
        }

        val routeLeft = ox + 10f * u
        val routeTop = oy + 8f * u
        val routeW = contentW - 20f * u
        val routeH = 148f * u

        val routePath = buildSmoothPath(points, routeLeft, routeTop, routeW, routeH)

        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.routeHalo
            style = Paint.Style.STROKE
            strokeWidth = 14.5f * u
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(routePath, haloPaint)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.routeStroke
            style = Paint.Style.STROKE
            strokeWidth = 4.4f * u
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(routePath, linePaint)

        val first = points.first()
        val sx = routeLeft + first.x * routeW
        val sy = routeTop + first.y * routeH
        val dotOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.stepAccent
            style = Paint.Style.FILL
        }
        val dotInner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.surface
            style = Paint.Style.FILL
        }
        canvas.drawCircle(sx, sy, 5.8f * u, dotOuter)
        canvas.drawCircle(sx, sy, 2.3f * u, dotInner)

        val pillH = 50f * u
        val pillTop = oy + contentH - pillH
        val pillRect = RectF(ox, pillTop, ox + contentW, pillTop + pillH)
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.surface
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillPaint)

        val pillCy = pillRect.centerY()
        Glyphs.drawRunner(canvas, ox + 26f * u, pillCy, 18f * u, colors.textPrimary)

        val distText = if (workout != null && workout.distanceKm > 0.01) {
            String.format(Locale.US, "%.2f", workout.distanceKm)
        } else {
            "—"
        }

        val kmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.textPrimary
            textSize = 19.5f * u
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = -0.03f
        }
        val kmX = ox + 42f * u
        Glyphs.drawCenteredText(canvas, distText, kmX, pillCy, kmPaint)

        if (workout != null && workout.distanceKm > 0.01) {
            val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.textMuted
                textSize = 12.5f * u
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val distW = kmPaint.measureText(distText)
            Glyphs.drawCenteredText(canvas, "km", kmX + distW + 3f * u, pillCy + 2f * u, unitPaint)
        }

        val durText = if (workout != null) Glyphs.formatDuration(workout.durationSeconds) else "No runs"
        val durPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.textMuted
            textSize = 13.5f * u
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        Glyphs.drawCenteredText(canvas, durText, ox + contentW - 18f * u, pillCy, durPaint)

        return bitmap
    }

    private fun buildSmoothPath(
        points: List<RoutePoint>,
        left: Float,
        top: Float,
        width: Float,
        height: Float
    ): Path {
        val path = Path()
        if (points.isEmpty()) return path
        val x0 = left + points[0].x * width
        val y0 = top + points[0].y * height
        path.moveTo(x0, y0)
        for (i in 1 until points.size) {
            val prevX = left + points[i - 1].x * width
            val prevY = top + points[i - 1].y * height
            val curX = left + points[i].x * width
            val curY = top + points[i].y * height
            val midX = (prevX + curX) / 2f
            val midY = (prevY + curY) / 2f
            path.quadTo(prevX, prevY, midX, midY)
        }
        val last = points.last()
        path.lineTo(left + last.x * width, top + last.y * height)
        return path
    }

    private fun fallbackWave(): List<RoutePoint> = (0..32).map { i ->
        val t = i / 32f
        val y = 0.52f - 0.22f * sin(t * Math.PI * 2.5).toFloat()
        RoutePoint(0.08f + t * 0.84f, y)
    }
}
