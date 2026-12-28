package dev.kitkat.s5widgets.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.kitkat.s5widgets.data.HealthRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class WidgetSyncReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext
        val resetCalendarSelection = action == Intent.ACTION_DATE_CHANGED

        if (resetCalendarSelection) {
            WidgetUpdateHelper.clearAllCalendarSelections(appContext)
        }
        WidgetUpdateHelper.schedulePeriodicSync(appContext)

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val fresh = withTimeoutOrNull(8_500L) {
                    runCatching {
                        HealthRepository(appContext).refreshFromHealthConnect(isBackground = true)
                    }.getOrNull()
                }
                WidgetUpdateHelper.updateAllWidgets(appContext, fresh)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_PERIODIC_SYNC = "dev.kitkat.s5widgets.ACTION_PERIODIC_SYNC"
    }
}
