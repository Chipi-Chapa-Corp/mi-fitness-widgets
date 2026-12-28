package dev.kitkat.s5widgets.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import dev.kitkat.s5widgets.data.HealthRepository
import dev.kitkat.s5widgets.model.WidgetKind
import dev.kitkat.s5widgets.model.WidgetPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate

abstract class BaseHealthWidgetProvider(private val kind: WidgetKind) : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdateHelper.schedulePeriodicSync(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdateHelper.schedulePeriodicSync(context)
        val cached = WidgetUpdateHelper.resolveSnapshot(context)
        for (id in appWidgetIds) {
            WidgetUpdateHelper.updateSingleWidget(context, appWidgetManager, kind, id, cached)
        }
        triggerAsyncRefresh(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        WidgetUpdateHelper.updateSingleWidget(context, appWidgetManager, kind, appWidgetId)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val prefs = WidgetPrefs(context)
        for (id in appWidgetIds) {
            prefs.clearWidget(id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            WidgetUpdateHelper.schedulePeriodicSync(context)
            WidgetUpdateHelper.updateAllWidgets(context)
            triggerAsyncRefresh(context)
        }
    }

    private fun triggerAsyncRefresh(context: Context) {
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val fresh = withTimeoutOrNull(8_500L) {
                    runCatching {
                        HealthRepository(appContext).refreshFromHealthConnect(isBackground = true)
                    }.getOrNull()
                }
                if (fresh != null) {
                    WidgetUpdateHelper.updateAllWidgets(appContext, fresh)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "dev.kitkat.s5widgets.ACTION_REFRESH"
    }
}

class SunburstDialWidget : BaseHealthWidgetProvider(WidgetKind.DIAL)
class FloatingRouteWidget : BaseHealthWidgetProvider(WidgetKind.ROUTE)
class FloatingSleepWidget : BaseHealthWidgetProvider(WidgetKind.SLEEP)

class NotchedCalendarWidget : BaseHealthWidgetProvider(WidgetKind.CALENDAR) {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_SELECT_DAY) {
            val appWidgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            )
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val rawDate = intent.getStringExtra(EXTRA_DATE).orEmpty()
                val prefs = WidgetPrefs(context)
                val targetDate = rawDate.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                val current = prefs.getSelectedCalendarDate(appWidgetId)
                val next = if (targetDate == null || targetDate == current) null else targetDate
                prefs.setSelectedCalendarDate(appWidgetId, next)

                val manager = AppWidgetManager.getInstance(context)
                WidgetUpdateHelper.updateSingleWidget(context, manager, WidgetKind.CALENDAR, appWidgetId)
            }
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        const val ACTION_SELECT_DAY = "dev.kitkat.s5widgets.ACTION_SELECT_DAY"
        const val EXTRA_DATE = "extra_date"
    }
}
