package com.hexaro.datapulse.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.hexaro.datapulse.MainActivity
import com.hexaro.datapulse.R
import com.hexaro.datapulse.data.DataPreferences
import com.hexaro.datapulse.data.Formatting
import com.hexaro.datapulse.data.NetworkStatsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DataPulseWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        updateAll(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, DataPulseWidgetProvider::class.java))
            updateAll(context, mgr, ids)
        }
    }

    private fun updateAll(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = DataPreferences(context)
                val plan = prefs.getPlanConfig()
                val widgetCfg = prefs.getWidgetConfig()
                val repo = NetworkStatsRepository(context)
                val overview = repo.loadOverview(plan)

                val totalPlanBytes = plan.totalMb * 1024L * 1024L
                val remainingBytes = (totalPlanBytes - overview.planUsedBytes).coerceAtLeast(0L)
                val remainingText = if (plan.enabled) {
                    "Remaining ${Formatting.formatBytes(remainingBytes)}"
                } else {
                    "No plan configured"
                }

                for (id in ids) {
                    val views = RemoteViews(context.packageName, R.layout.widget_datapulse)
                    views.setTextViewText(R.id.widget_mobile_used, Formatting.formatBytes(overview.mobileTotalBytes))
                    views.setTextViewText(R.id.widget_remaining, remainingText)
                    views.setViewVisibility(
                        R.id.widget_remaining,
                        if (widgetCfg.showRemainingData) View.VISIBLE else View.GONE
                    )
                    views.setTextViewText(R.id.widget_wifi_used, Formatting.formatBytes(overview.wifiTotalBytes))
                    views.setViewVisibility(
                        R.id.widget_wifi_container,
                        if (widgetCfg.showWifiUsage) View.VISIBLE else View.GONE
                    )

                    val openIntent = PendingIntent.getActivity(
                        context,
                        0,
                        Intent(context, MainActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_root, openIntent)

                    val refreshIntent = PendingIntent.getBroadcast(
                        context,
                        1,
                        Intent(context, DataPulseWidgetProvider::class.java).apply { action = ACTION_REFRESH },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshIntent)

                    manager.updateAppWidget(id, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.hexaro.datapulse.ACTION_WIDGET_REFRESH"

        fun requestUpdate(context: Context) {
            val intent = Intent(context, DataPulseWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            context.sendBroadcast(intent)
        }
    }
}
