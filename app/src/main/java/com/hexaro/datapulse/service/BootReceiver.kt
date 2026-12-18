package com.hexaro.datapulse.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.hexaro.datapulse.data.DataPreferences

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            val config = DataPreferences(context).getNotificationConfig()
            if (config.stickyEnabled || config.liveSpeedEnabled) {
                DataMonitorService.sync(context, config)
            }
        }
    }
}
