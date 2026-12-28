package dev.kitkat.s5widgets.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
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
import dev.kitkat.s5widgets.ui.LaunchMiFitnessActivity
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

object WidgetUpdateHelper {

    private const val PERIODIC_WORK_NAME = "s5_widgets_periodic_sync"
    private const val IMMEDIATE_WORK_NAME = "s5_widgets_immediate_sync"
    private const val POST_LAUNCH_FAST_WORK = "s5_widgets_post_launch_fast"
    private const val POST_LAUNCH_LATE_WORK = "s5_widgets_post_launch_late"
    private const val ALARM_REQUEST_CODE = 7001
    private const val ALARM_INTERVAL_MS = 15L * 60L * 1000L
    private val MI_FITNESS_PACKAGES = listOf("com.xiaomi.wearable", "com.mi.health")

    private val EAR_CELL_IDS = intArrayOf(
        R.id.cal_ear_0,
        R.id.cal_ear_1,
        R.id.cal_ear_2,
        R.id.cal_ear_3
    )

    private val GRID_CELL_IDS = arrayOf(
        intArrayOf(R.id.cal_c0_0, R.id.cal_c0_1, R.id.cal_c0_2, R.id.cal_c0_3, R.id.cal_c0_4, R.id.cal_c0_5, R.id.cal_c0_6),
        intArrayOf(R.id.cal_c1_0, R.id.cal_c1_1, R.id.cal_c1_2, R.id.cal_c1_3, R.id.cal_c1_4, R.id.cal_c1_5, R.id.cal_c1_6),
        intArrayOf(R.id.cal_c2_0, R.id.cal_c2_1, R.id.cal_c2_2, R.id.cal_c2_3, R.id.cal_c2_4, R.id.cal_c2_5, R.id.cal_c2_6),
        intArrayOf(R.id.cal_c3_0, R.id.cal_c3_1, R.id.cal_c3_2, R.id.cal_c3_3, R.id.cal_c3_4, R.id.cal_c3_5, R.id.cal_c3_6),
        intArrayOf(R.id.cal_c4_0, R.id.cal_c4_1, R.id.cal_c4_2, R.id.cal_c4_3, R.id.cal_c4_4, R.id.cal_c4_5, R.id.cal_c4_6),
        intArrayOf(R.id.cal_c5_0, R.id.cal_c5_1, R.id.cal_c5_2, R.id.cal_c5_3, R.id.cal_c5_4, R.id.cal_c5_5, R.id.cal_c5_6)
    )

    fun findMiFitnessIntent(context: Context): Intent? =
        MI_FITNESS_PACKAGES.firstNotNullOfOrNull { pkg ->
            context.packageManager.getLaunchIntentForPackage(pkg)
        }

    fun schedulePeriodicSync(context: Context) {
        val appContext = context.applicationContext
        val request = PeriodicWorkRequestBuilder<WidgetSyncWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
        scheduleNextAlarm(appContext)
    }

    fun enqueueImmediateSync(context: Context) {
        val appContext = context.applicationContext
        val builder = OneTimeWorkRequestBuilder<WidgetSyncWorker>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        }
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            IMMEDIATE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            builder.build()
        )
    }

    fun schedulePostMiFitnessSync(context: Context) {
        val appContext = context.applicationContext
        val wm = WorkManager.getInstance(appContext)
        val fast = OneTimeWorkRequestBuilder<WidgetSyncWorker>()
            .setInitialDelay(12, TimeUnit.SECONDS)
            .build()
        val late = OneTimeWorkRequestBuilder<WidgetSyncWorker>()
            .setInitialDelay(45, TimeUnit.SECONDS)
            .build()
        wm.enqueueUniqueWork(POST_LAUNCH_FAST_WORK, ExistingWorkPolicy.REPLACE, fast)
        wm.enqueueUniqueWork(POST_LAUNCH_LATE_WORK, ExistingWorkPolicy.REPLACE, late)
        schedulePeriodicSync(appContext)
    }

    fun scheduleNextAlarm(context: Context) {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(appContext, WidgetSyncReceiver::class.java).apply {
            action = WidgetSyncReceiver.ACTION_PERIODIC_SYNC
        }
        val pi = PendingIntent.getBroadcast(
            appContext,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = SystemClock.elapsedRealtime() + ALARM_INTERVAL_MS
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
    }

    fun clearAllCalendarSelections(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val prefs = WidgetPrefs(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, NotchedCalendarWidget::class.java))
        for (id in ids) {
            prefs.setSelectedCalendarDate(id, null)
        }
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

        if (kind == WidgetKind.CALENDAR) {
            val rawSelected = prefs.getSelectedCalendarDate(appWidgetId)
            val validSelected = NotchedCalendarRenderer.resolveSelectedDay(snapshot, rawSelected)?.date
            if (rawSelected != null && validSelected == null) {
                prefs.setSelectedCalendarDate(appWidgetId, null)
            }
            val bitmap = NotchedCalendarRenderer.render(
                wPx,
                hPx,
                snapshot,
                prefs.dailyStepGoal,
                colors,
                validSelected
            )
            val views = buildCalendarRemoteViews(context, appWidgetId, snapshot, bitmap)
            manager.updateAppWidget(appWidgetId, views)
            return
        }

        val bitmap = when (kind) {
            WidgetKind.DIAL -> SunburstDialRenderer.render(wPx, hPx, snapshot, colors)
            WidgetKind.ROUTE -> FloatingRouteRenderer.render(wPx, hPx, snapshot, colors)
            WidgetKind.SLEEP -> FloatingSleepRenderer.render(wPx, hPx, snapshot, colors)
            WidgetKind.CALENDAR -> error("Handled above")
        }

        val views = RemoteViews(context.packageName, R.layout.widget_canvas)
        views.setImageViewBitmap(R.id.widget_image, bitmap)
        views.setOnClickPendingIntent(R.id.widget_root, buildOpenAppPendingIntent(context, appWidgetId))
        manager.updateAppWidget(appWidgetId, views)
    }

    internal fun buildCalendarRemoteViews(
        context: Context,
        appWidgetId: Int,
        snapshot: HealthSnapshot,
        bitmap: android.graphics.Bitmap
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_calendar)
        views.setImageViewBitmap(R.id.widget_image, bitmap)
        views.setOnClickPendingIntent(R.id.cal_steps_pill, buildOpenAppPendingIntent(context, appWidgetId))

        for (i in EAR_CELL_IDS.indices) {
            val day = snapshot.previousEarDays.getOrNull(i)
            if (day != null && !day.isFuture) {
                views.setOnClickPendingIntent(
                    EAR_CELL_IDS[i],
                    buildSelectDayPendingIntent(context, appWidgetId, 10 + i, day.date)
                )
            }
        }

        val rowsNeeded = NotchedCalendarRenderer.rowsNeeded(snapshot)
        val hasBottomCutout = NotchedCalendarRenderer.hasBottomCutout(snapshot)
        views.setViewVisibility(R.id.cal_row_5, if (rowsNeeded > 5) View.VISIBLE else View.GONE)

        for (r in 0 until 6) {
            for (c in 0 until 7) {
                val cellId = GRID_CELL_IDS[r][c]
                val idx = r * 7 + c
                val day = snapshot.monthGridDays.getOrNull(idx)
                val slot = 20 + idx
                when {
                    day != null && !day.isFuture -> {
                        val target = if (day.isToday) null else day.date
                        views.setOnClickPendingIntent(
                            cellId,
                            buildSelectDayPendingIntent(context, appWidgetId, slot, target)
                        )
                    }
                    hasBottomCutout && r == rowsNeeded - 1 && c >= 4 -> {
                        views.setOnClickPendingIntent(
                            cellId,
                            buildSelectDayPendingIntent(context, appWidgetId, slot, null)
                        )
                    }
                }
            }
        }
        return views
    }

    private fun buildOpenAppPendingIntent(context: Context, appWidgetId: Int): PendingIntent {
        val openIntent = Intent(context, LaunchMiFitnessActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
        return PendingIntent.getActivity(
            context,
            appWidgetId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildSelectDayPendingIntent(
        context: Context,
        appWidgetId: Int,
        slot: Int,
        date: LocalDate?
    ): PendingIntent {
        val dateStr = date?.toString().orEmpty()
        val intent = Intent(context, NotchedCalendarWidget::class.java).apply {
            action = NotchedCalendarWidget.ACTION_SELECT_DAY
            data = Uri.parse("s5widgets://calendar/$appWidgetId/$slot/${dateStr.ifBlank { "today" }}")
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            putExtra(NotchedCalendarWidget.EXTRA_DATE, dateStr)
        }
        val reqCode = appWidgetId * 100 + slot
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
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
