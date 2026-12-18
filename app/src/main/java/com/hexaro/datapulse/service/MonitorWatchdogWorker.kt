package com.hexaro.datapulse.service

import android.app.NotificationManager
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.hexaro.datapulse.data.DataPreferences
import java.util.concurrent.TimeUnit

class MonitorWatchdogWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val config = DataPreferences(applicationContext).getNotificationConfig()
        if (!config.stickyEnabled && !config.liveSpeedEnabled) {
            return Result.success()
        }

        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notificationActive = nm.activeNotifications.any {
            it.id == DataMonitorService.NOTIF_ID
        }

        if (!DataMonitorService.isRunning || !notificationActive) {
            DataMonitorService.sync(applicationContext, config)
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "datapulse_monitor_watchdog"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<MonitorWatchdogWorker>(
                15,
                TimeUnit.MINUTES
            ).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
