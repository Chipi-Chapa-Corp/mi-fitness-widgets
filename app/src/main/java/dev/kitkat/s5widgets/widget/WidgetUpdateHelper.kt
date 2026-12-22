package dev.kitkat.s5widgets.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dev.kitkat.s5widgets.R
import dev.kitkat.s5widgets.data.HealthRepository
import dev.kitkat.s5widgets.model.HealthSnapshot
import dev.kitkat.s5widgets.model.WidgetKind
import dev.kitkat.s5widgets.model.WidgetPrefs
import dev.kitkat.s5widgets.render.FloatingRouteRenderer
import dev.kitkat.s5widgets.render.FloatingSleepRenderer
import dev.kitkat.s5widgets.render.NotchedCalendarRenderer
import dev.kitkat.s5widgets.render.SunburstDialRenderer
import dev.kitkat.s5widgets.ui.MainActivity
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

object WidgetUpdateHelper {

    private const val PERIODIC_WORK_NAME = "s5_widgets_periodic_sync"
    private val MI_FITNESS_PACKAGES = listOf("com.xiaomi.wearable", "com.mi.health")

    fun findMiFitnessIntent(context: Context): Intent? =
        MI_FITNESS_PACKAGES.firstNotNullOfOrNull { pkg ->
            context.packageManager.getLaunchIntentForPackage(pkg)
        }

    fun schedulePeriodicSync(context: Context) {
        val request = PeriodicWorkRequestBuilder<WidgetSyncWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun updateAllWidgets(context: Context, snapshotOverride: HealthSnapshot? = null) {
        val manager = AppWidgetManager.getInstance(context)
        val snapshot = snapshotOverride ?: resolveSnapshot(context)
        val providers = listOf(
            WidgetKind.DIAL to SunburstDialWidget::class.java,
            WidgetKind.ROUTE to FloatingRouteWidget::class.java,
            WidgetKind.SLEEP to FloatingSleepWidget::class.java,
            WidgetKind.CALENDAR to NotchedCalendarWidget::class.java
        )
        for ((kind, cls) in providers) {
            val ids = manager.getAppWidgetIds(ComponentName(context, cls))
            for (id in ids) {
                updateSingleWidget(context, manager, kind, id, snapshot)
            }
        }
    }

    fun updateSingleWidget(
        context: Context,
        manager: AppWidgetManager,
        kind: WidgetKind,
        appWidgetId: Int,
        snapshotOverride: HealthSnapshot? = null
    ) {
        val prefs = WidgetPrefs(context)
        val snapshot = snapshotOverride ?: resolveSnapshot(context)
        val colors = prefs.resolveFor(context, kind, appWidgetId)
        val options = manager.getAppWidgetOptions(appWidgetId)
        val (wPx, hPx) = resolveBitmapSize(context, kind, options)

        val bitmap = when (kind) {
            WidgetKind.DIAL -> SunburstDialRenderer.render(wPx, hPx, snapshot, colors)
            WidgetKind.ROUTE -> FloatingRouteRenderer.render(wPx, hPx, snapshot, colors)
            WidgetKind.SLEEP -> FloatingSleepRenderer.render(wPx, hPx, snapshot, colors)
            WidgetKind.CALENDAR -> NotchedCalendarRenderer.render(wPx, hPx, snapshot, prefs.dailyStepGoal, colors)
        }

        val views = RemoteViews(context.packageName, R.layout.widget_canvas)
        views.setImageViewBitmap(R.id.widget_image, bitmap)

        val openIntent = (findMiFitnessIntent(context) ?: Intent(context, MainActivity::class.java)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pi = PendingIntent.getActivity(
            context,
            appWidgetId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, pi)
        manager.updateAppWidget(appWidgetId, views)
    }

    fun resolveSnapshot(context: Context): HealthSnapshot {
        val prefs = WidgetPrefs(context)
        if (prefs.useSamplePreview) return HealthSnapshot.sample()
        return HealthRepository(context).loadCached() ?: HealthSnapshot.sample()
    }

    private fun resolveBitmapSize(context: Context, kind: WidgetKind, options: Bundle): Pair<Int, Int> {
        val density = context.resources.displayMetrics.density.coerceIn(1.5f, 3.5f)
        val defaultW = when (kind) {
            WidgetKind.DIAL, WidgetKind.ROUTE -> 170
            WidgetKind.SLEEP -> 320
            WidgetKind.CALENDAR -> 340
        }
        val defaultH = when (kind) {
            WidgetKind.DIAL, WidgetKind.ROUTE -> 170
            WidgetKind.SLEEP -> 192
            WidgetKind.CALENDAR -> 270
        }
        val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)

        val dpW = if (minW > 60) minW else defaultW
        val dpH = when {
            minH > 60 -> minH
            maxH > 60 -> maxH
            else -> defaultH
        }

        val rawW = (dpW * density).roundToInt().coerceIn(240, 1200)
        val rawH = (dpH * density).roundToInt().coerceIn(220, 1200)
        return rawW to rawH
    }
}
