package dev.kitkat.s5widgets.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class WidgetSyncReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext
        if (action == Intent.ACTION_DATE_CHANGED) {
            WidgetUpdateHelper.clearAllCalendarSelections(appContext)
        }
        WidgetUpdateHelper.schedulePeriodicSync(appContext)
        WidgetUpdateHelper.enqueueImmediateSync(appContext)
    }

    companion object {
        const val ACTION_PERIODIC_SYNC = "dev.kitkat.s5widgets.ACTION_PERIODIC_SYNC"
    }
}
