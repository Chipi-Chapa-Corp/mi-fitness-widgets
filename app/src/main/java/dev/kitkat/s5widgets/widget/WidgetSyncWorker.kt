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
        val repo = HealthRepository(applicationContext)
        val fresh = try {
            repo.refreshFromHealthConnect()
        } catch (_: Exception) {
            null
        }
        WidgetUpdateHelper.updateAllWidgets(applicationContext, fresh)
        return Result.success()
    }
}
