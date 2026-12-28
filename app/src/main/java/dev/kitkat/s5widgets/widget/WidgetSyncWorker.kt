package dev.kitkat.s5widgets.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.kitkat.s5widgets.data.HealthRepository

class WidgetSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        WidgetUpdateHelper.scheduleNextAlarm(applicationContext)
        val repo = HealthRepository(applicationContext)
        return try {
            val fresh = repo.refreshFromHealthConnect(isBackground = true)
            WidgetUpdateHelper.updateAllWidgets(applicationContext, fresh)
            Result.success()
        } catch (_: SecurityException) {
            WidgetUpdateHelper.updateAllWidgets(applicationContext)
            Result.success()
        } catch (_: Exception) {
            WidgetUpdateHelper.updateAllWidgets(applicationContext)
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
    }
}
