package com.hexaro.datapulse.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.TrafficStats
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import com.hexaro.datapulse.MainActivity
import com.hexaro.datapulse.R
import com.hexaro.datapulse.data.DataPreferences
import com.hexaro.datapulse.data.Formatting
import com.hexaro.datapulse.data.NetworkStatsRepository
import com.hexaro.datapulse.data.NotificationConfig
import com.hexaro.datapulse.data.NotificationIconStyle
import com.hexaro.datapulse.widget.DataPulseWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DataMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loopJob: Job? = null

    private lateinit var prefs: DataPreferences
    private lateinit var repo: NetworkStatsRepository
    private lateinit var nm: NotificationManager

    override fun onCreate() {
        super.onCreate()
        prefs = DataPreferences(this)
        repo = NetworkStatsRepository(this)
        nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notifConfig = prefs.getNotificationConfig()
        startForeground(NOTIF_ID, buildStickyNotification(0L, 0L, 0L, 0L, notifConfig, true))
        startLoop()
        return START_STICKY
    }

    private fun startLoop() {
        loopJob?.cancel()
        loopJob = scope.launch {
            var prevRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            var prevTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
            var prevTime = System.currentTimeMillis()
            var lastUsageQueryTime = 0L
            var cachedMobile = 0L
            var cachedWifi = 0L

            while (isActive) {
                val notifConfig = prefs.getNotificationConfig()
                val planConfig = prefs.getPlanConfig()
                if (!notifConfig.stickyEnabled && !notifConfig.liveSpeedEnabled) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    break
                }

                val now = System.currentTimeMillis()
                val curRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
                val curTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
                val elapsedMs = (now - prevTime).coerceAtLeast(1L)
                val rxPerSec = ((curRx - prevRx).coerceAtLeast(0L) * 1000L) / elapsedMs
                val txPerSec = ((curTx - prevTx).coerceAtLeast(0L) * 1000L) / elapsedMs
                prevRx = curRx
                prevTx = curTx
                prevTime = now

                val usageIntervalMs = (notifConfig.refreshSeconds.coerceAtLeast(10)) * 1000L
                if (now - lastUsageQueryTime >= usageIntervalMs) {
                    val overview = repo.loadOverview(planConfig)
                    cachedMobile = overview.mobileTotalBytes
                    cachedWifi = overview.wifiTotalBytes
                    lastUsageQueryTime = now

                    checkDataWarningAlert(overview.planUsedBytes, planConfig)
                    DataPulseWidgetProvider.requestUpdate(this@DataMonitorService)
                }

                val connected = repo.isNetworkConnected()
                val showSpeed = notifConfig.liveSpeedEnabled &&
                    (!notifConfig.autoHideSpeedWhenDisconnected || connected)

                if (notifConfig.combineNotifications) {
                    nm.cancel(SPEED_NOTIF_ID)
                    val notification = buildStickyNotification(
                        mobileBytes = cachedMobile,
                        wifiBytes = cachedWifi,
                        rxPerSec = rxPerSec,
                        txPerSec = txPerSec,
                        config = notifConfig,
                        showSpeed = showSpeed
                    )
                    nm.notify(NOTIF_ID, notification)
                } else {
                    if (notifConfig.stickyEnabled) {
                        val dataOnly = buildStickyNotification(
                            mobileBytes = cachedMobile,
                            wifiBytes = cachedWifi,
                            rxPerSec = 0L,
                            txPerSec = 0L,
                            config = notifConfig.copy(iconStyle = NotificationIconStyle.DATA),
                            showSpeed = false
                        )
                        nm.notify(NOTIF_ID, dataOnly)
                    }
                    if (showSpeed) {
                        val speedOnly = buildSpeedOnlyNotification(rxPerSec, txPerSec, notifConfig)
                        if (notifConfig.stickyEnabled) {
                            nm.notify(SPEED_NOTIF_ID, speedOnly)
                        } else {
                            nm.cancel(SPEED_NOTIF_ID)
                            nm.notify(NOTIF_ID, speedOnly)
                        }
                    } else {
                        nm.cancel(SPEED_NOTIF_ID)
                    }
                }

                val delayMs = if (notifConfig.liveSpeedEnabled) 1000L else usageIntervalMs
                delay(delayMs)
            }
        }
    }

    private fun checkDataWarningAlert(usedBytes: Long, plan: com.hexaro.datapulse.data.DataPlanConfig) {
        if (!plan.enabled || !plan.alertEnabled) return
        val totalBytes = plan.totalMb * 1024L * 1024L
        if (totalBytes <= 0L) return
        val pct = ((usedBytes.toDouble() / totalBytes.toDouble()) * 100.0).toInt()
        if (pct < plan.warningPercent) return

        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (prefs.getLastWarningDate() == todayKey) return
        prefs.setLastWarningDate(todayKey)

        val alert = NotificationCompat.Builder(this, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_speed_tile)
            .setContentTitle("Data Warning: $pct% Used")
            .setContentText("Used ${Formatting.formatBytes(usedBytes)} of ${Formatting.formatBytes(totalBytes)}.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        nm.notify(ALERT_NOTIF_ID, alert)
    }

    private fun buildStickyNotification(
        mobileBytes: Long,
        wifiBytes: Long,
        rxPerSec: Long,
        txPerSec: Long,
        config: NotificationConfig,
        showSpeed: Boolean
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val parts = mutableListOf<String>()
        if (config.stickyEnabled) {
            if (config.showMobile || config.alwaysShowTotal) {
                parts.add("Mobile: ${Formatting.formatBytes(mobileBytes)}")
            }
            if (config.showWifi || config.alwaysShowTotal) {
                parts.add("Wi-Fi: ${Formatting.formatBytes(wifiBytes)}")
            }
        }
        if (showSpeed) {
            val down = Formatting.formatSpeed(rxPerSec, config.speedInBits)
            val up = Formatting.formatSpeed(txPerSec, config.speedInBits)
            parts.add("↓ $down  ↑ $up")
        }

        val title = when {
            !config.stickyEnabled && showSpeed -> "Network speed"
            config.alwaysShowTotal -> "Data today: ${Formatting.formatBytes(mobileBytes + wifiBytes)}"
            else -> "DataPulse Monitor"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_MONITOR)
            .setContentTitle(title)
            .setContentText(parts.joinToString(" • "))
            .setStyle(NotificationCompat.BigTextStyle().bigText(parts.joinToString("\n")))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(
                if (config.showOnLockScreen) NotificationCompat.VISIBILITY_PUBLIC
                else NotificationCompat.VISIBILITY_SECRET
            )

        if (config.iconStyle == NotificationIconStyle.SPEED && showSpeed) {
            val (value, unit) = Formatting.formatCompactSpeedValue(rxPerSec + txPerSec, config.speedInBits)
            builder.setSmallIcon(IconCompat.createWithBitmap(renderSpeedBitmap(value, unit)))
        } else {
            builder.setSmallIcon(R.drawable.ic_speed_tile)
        }

        return builder.build()
    }

    private fun buildSpeedOnlyNotification(
        rxPerSec: Long,
        txPerSec: Long,
        config: NotificationConfig
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val down = Formatting.formatSpeed(rxPerSec, config.speedInBits)
        val up = Formatting.formatSpeed(txPerSec, config.speedInBits)
        val (value, unit) = Formatting.formatCompactSpeedValue(rxPerSec + txPerSec, config.speedInBits)

        return NotificationCompat.Builder(this, CHANNEL_MONITOR)
            .setContentTitle("Live Network Speed")
            .setContentText("↓ $down  •  ↑ $up")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(
                if (config.showOnLockScreen) NotificationCompat.VISIBILITY_PUBLIC
                else NotificationCompat.VISIBILITY_SECRET
            )
            .setSmallIcon(IconCompat.createWithBitmap(renderSpeedBitmap(value, unit)))
            .build()
    }

    private fun renderSpeedBitmap(value: String, unit: String): Bitmap {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            textSize = if (value.length >= 4) 22f else 26f
        }
        canvas.drawText(value, size / 2f, 30f, paint)
        paint.textSize = 16f
        paint.typeface = Typeface.DEFAULT
        canvas.drawText(unit, size / 2f, 52f, paint)
        return bmp
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val monitor = NotificationChannel(
                CHANNEL_MONITOR,
                "Live Data & Speed Monitor",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
            }
            val alerts = NotificationChannel(
                CHANNEL_ALERTS,
                "Data Plan Alerts",
                NotificationManager.IMPORTANCE_HIGH
            )
            nm.createNotificationChannel(monitor)
            nm.createNotificationChannel(alerts)
        }
    }

    override fun onDestroy() {
        loopJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_MONITOR = "datapulse_monitor"
        const val CHANNEL_ALERTS = "datapulse_alerts"
        const val NOTIF_ID = 1001
        const val ALERT_NOTIF_ID = 1002
        const val SPEED_NOTIF_ID = 1003
        const val ACTION_STOP = "com.hexaro.datapulse.ACTION_STOP_MONITOR"

        fun sync(context: Context, config: NotificationConfig) {
            val intent = Intent(context, DataMonitorService::class.java)
            if (config.stickyEnabled || config.liveSpeedEnabled) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } else {
                intent.action = ACTION_STOP
                context.startService(intent)
            }
        }
    }
}
