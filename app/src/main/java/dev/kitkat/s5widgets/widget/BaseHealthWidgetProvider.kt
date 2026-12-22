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
        triggerAsyncRefresh(context, appWidgetManager, appWidgetIds)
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
            val manager = AppWidgetManager.getInstance(context)
            WidgetUpdateHelper.updateAllWidgets(context)
            val ids = manager.getAppWidgetIds(android.content.ComponentName(context, this::class.java))
            if (ids.isNotEmpty()) {
                triggerAsyncRefresh(context, manager, ids)
            }
        }
    }

    private fun triggerAsyncRefresh(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray
    ) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val fresh = HealthRepository(context).refreshFromHealthConnect()
                if (fresh != null) {
                    for (id in ids) {
                        WidgetUpdateHelper.updateSingleWidget(context, manager, kind, id, fresh)
                    }
                }
            } catch (_: Exception) {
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
class NotchedCalendarWidget : BaseHealthWidgetProvider(WidgetKind.CALENDAR)
