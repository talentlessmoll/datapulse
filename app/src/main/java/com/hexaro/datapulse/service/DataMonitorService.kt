package com.hexaro.datapulse.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.TrafficStats
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.graphics.drawable.IconCompat
import com.hexaro.datapulse.MainActivity
import com.hexaro.datapulse.R
import com.hexaro.datapulse.data.DataPreferences
import com.hexaro.datapulse.data.Formatting
import com.hexaro.datapulse.data.NetworkStatsRepository
import com.hexaro.datapulse.data.NotificationConfig
import com.hexaro.datapulse.data.NotificationIconStyle
import com.hexaro.datapulse.data.NotificationLayoutStyle
import com.hexaro.datapulse.data.RecentUsageTracker
import com.hexaro.datapulse.widget.DataPulseWidgetProvider
import kotlinx.coroutines.CancellationException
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
            isRunning = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        isRunning = true
        val notifConfig = prefs.getNotificationConfig()
        val planConfig = prefs.getPlanConfig()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            NOTIF_ID,
            buildStickyNotification(0L, 0L, 0L, 0L, 0L, notifConfig, planConfig, notifConfig.liveSpeedEnabled),
            fgsType
        )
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
            var cachedPlanUsed = 0L

            while (isActive) {
                val notifConfig = prefs.getNotificationConfig()
                val planConfig = prefs.getPlanConfig()
                if (!notifConfig.stickyEnabled && !notifConfig.liveSpeedEnabled) {
                    isRunning = false
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    break
                }

                val usageIntervalMs = (notifConfig.refreshSeconds.coerceAtLeast(10)) * 1000L
                val delayMs = if (notifConfig.liveSpeedEnabled) 1000L else usageIntervalMs

                try {
                    val now = System.currentTimeMillis()
                    val curRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
                    val curTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
                    val elapsedMs = (now - prevTime).coerceAtLeast(1L)
                    val rxPerSec = ((curRx - prevRx).coerceAtLeast(0L) * 1000L) / elapsedMs
                    val txPerSec = ((curTx - prevTx).coerceAtLeast(0L) * 1000L) / elapsedMs
                    prevRx = curRx
                    prevTx = curTx
                    prevTime = now

                    RecentUsageTracker.sampleIfNeeded(this@DataMonitorService)

                    if (now - lastUsageQueryTime >= usageIntervalMs) {
                        val overview = repo.loadOverview(planConfig)
                        cachedMobile = overview.mobileTotalBytes
                        cachedWifi = overview.wifiTotalBytes
                        cachedPlanUsed = overview.planUsedBytes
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
                            planUsedBytes = cachedPlanUsed,
                            rxPerSec = rxPerSec,
                            txPerSec = txPerSec,
                            config = notifConfig,
                            planConfig = planConfig,
                            showSpeed = showSpeed
                        )
                        nm.notify(NOTIF_ID, notification)
                    } else {
                        if (notifConfig.stickyEnabled) {
                            val dataOnly = buildStickyNotification(
                                mobileBytes = cachedMobile,
                                wifiBytes = cachedWifi,
                                planUsedBytes = cachedPlanUsed,
                                rxPerSec = 0L,
                                txPerSec = 0L,
                                config = notifConfig.copy(iconStyle = NotificationIconStyle.DATA),
                                planConfig = planConfig,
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
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    // Keep the foreground monitor alive across transient system or stats errors.
                }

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
        planUsedBytes: Long,
        rxPerSec: Long,
        txPerSec: Long,
        config: NotificationConfig,
        planConfig: com.hexaro.datapulse.data.DataPlanConfig,
        showSpeed: Boolean
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val down = Formatting.formatSpeed(rxPerSec, config.speedInBits)
        val up = Formatting.formatSpeed(txPerSec, config.speedInBits)
        val totalToday = Formatting.formatBytes(mobileBytes + wifiBytes)
        val totalPlanBytes = planConfig.totalMb * 1024L * 1024L
        val usedPct = if (planConfig.enabled && totalPlanBytes > 0L) {
            ((planUsedBytes.toDouble() / totalPlanBytes.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        } else 0
        val remainingText = if (planConfig.enabled && totalPlanBytes > 0L) {
            Formatting.formatBytes((totalPlanBytes - planUsedBytes).coerceAtLeast(0L))
        } else null

        val parts = mutableListOf<String>()
        if (config.stickyEnabled) {
            if (config.showMobile || config.alwaysShowTotal) parts.add("Mobile: ${Formatting.formatBytes(mobileBytes)}")
            if (config.showWifi || config.alwaysShowTotal) parts.add("Wi-Fi: ${Formatting.formatBytes(wifiBytes)}")
        }
        if (showSpeed) {
            parts.add("↓ $down  ↑ $up")
        }

        val title = when (config.layoutStyle) {
            NotificationLayoutStyle.MINIMAL -> if (showSpeed) "↓ $down  •  ↑ $up" else "Data: $totalToday"
            NotificationLayoutStyle.PLAN_BAR -> if (remainingText != null) "$remainingText left ($usedPct% used)" else "Data today: $totalToday"
            else -> when {
                !config.stickyEnabled && showSpeed -> "Network speed"
                config.alwaysShowTotal -> "Data today: $totalToday"
                else -> "DataPulse Monitor"
            }
        }

        val compactText = when (config.layoutStyle) {
            NotificationLayoutStyle.MINIMAL -> "Today: $totalToday"
            NotificationLayoutStyle.PLAN_BAR -> if (showSpeed) "Mobile: ${Formatting.formatBytes(mobileBytes)} • ↓ $down ↑ $up" else parts.joinToString(" • ")
            else -> parts.joinToString(" • ")
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_MONITOR)
            .setContentTitle(title)
            .setContentText(compactText)
            .setContentIntent(openIntent)
            .setDeleteIntent(restorePendingIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setSortKey("0")
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setVisibility(
                if (config.showOnLockScreen) NotificationCompat.VISIBILITY_PUBLIC
                else NotificationCompat.VISIBILITY_SECRET
            )

        when (config.layoutStyle) {
            NotificationLayoutStyle.DETAILED -> {
                val lines = parts.toMutableList()
                if (remainingText != null) lines.add("Plan remaining: $remainingText ($usedPct%)")
                builder.setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            }
            NotificationLayoutStyle.PLAN_BAR -> {
                if (planConfig.enabled && totalPlanBytes > 0L) {
                    builder.setProgress(100, usedPct, false)
                }
            }
            else -> {}
        }

        val smallIconBitmap = if (showSpeed) {
            val (value, unit) = Formatting.formatCompactSpeedValue(rxPerSec + txPerSec, config.speedInBits)
            renderTwoLineBitmap(value, unit)
        } else {
            when (config.iconStyle) {
                NotificationIconStyle.SPEED -> null
                NotificationIconStyle.DATA -> renderDataBarsBitmap(mobileBytes, wifiBytes)
                NotificationIconStyle.PULSE -> renderRingBitmap(if (planConfig.enabled) usedPct else 60)
            }
        }

        if (smallIconBitmap != null) {
            builder.setSmallIcon(IconCompat.createWithBitmap(smallIconBitmap))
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
            .setDeleteIntent(restorePendingIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setSortKey("0")
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setVisibility(
                if (config.showOnLockScreen) NotificationCompat.VISIBILITY_PUBLIC
                else NotificationCompat.VISIBILITY_SECRET
            )
            .setSmallIcon(IconCompat.createWithBitmap(renderTwoLineBitmap(value, unit)))
            .build()
    }

    private fun renderTwoLineBitmap(top: String, bottom: String): Bitmap {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            textSize = when {
                top.length >= 4 -> 44f
                top.length == 3 -> 52f
                else -> 56f
            }
        }
        canvas.drawText(top, size / 2f, 46f, paint)
        paint.textSize = 34f
        paint.textScaleX = if (bottom.length >= 4) 0.90f else 1.0f
        canvas.drawText(bottom, size / 2f, 88f, paint)
        return bmp
    }

    private fun renderDataBarsBitmap(mobileBytes: Long, wifiBytes: Long): Bitmap {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val max = maxOf(mobileBytes, wifiBytes, 1L).toFloat()
        val mH = ((mobileBytes / max) * 44f).coerceAtLeast(14f)
        val wH = ((wifiBytes / max) * 44f).coerceAtLeast(14f)
        canvas.drawRoundRect(10f, 56f - mH, 28f, 56f, 4f, 4f, paint)
        canvas.drawRoundRect(36f, 56f - wH, 54f, 56f, 4f, 4f, paint)
        return bmp
    }

    private fun renderRingBitmap(percent: Int): Bitmap {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 7f
            alpha = 90
        }
        canvas.drawOval(10f, 10f, 54f, 54f, paint)
        paint.alpha = 255
        val sweep = (percent.coerceIn(5, 100) / 100f) * 360f
        canvas.drawArc(10f, 10f, 54f, 54f, -90f, sweep, false, paint)
        return bmp
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.deleteNotificationChannel(LEGACY_CHANNEL_MONITOR)
            val monitor = NotificationChannel(
                CHANNEL_MONITOR,
                "Live Data & Speed Monitor",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Persistent live speed and data usage monitor"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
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

    private fun restorePendingIntent(): PendingIntent {
        val intent = Intent(this, DataMonitorService::class.java).apply {
            action = ACTION_RESTORE
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(
                this,
                1,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getService(
                this,
                1,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        isRunning = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val config = prefs.getNotificationConfig()
        if (config.stickyEnabled || config.liveSpeedEnabled) {
            MonitorWatchdogWorker.schedule(applicationContext)
        }
    }

    override fun onDestroy() {
        isRunning = false
        loopJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val LEGACY_CHANNEL_MONITOR = "datapulse_monitor"
        const val CHANNEL_MONITOR = "datapulse_monitor_high"
        const val CHANNEL_ALERTS = "datapulse_alerts"
        const val NOTIF_ID = 1001
        const val ALERT_NOTIF_ID = 1002
        const val SPEED_NOTIF_ID = 1003
        const val ACTION_STOP = "com.hexaro.datapulse.ACTION_STOP_MONITOR"
        const val ACTION_RESTORE = "com.hexaro.datapulse.ACTION_RESTORE_MONITOR"

        @Volatile
        var isRunning: Boolean = false
            private set

        fun sync(context: Context, config: NotificationConfig) {
            val intent = Intent(context, DataMonitorService::class.java)
            if (config.stickyEnabled || config.liveSpeedEnabled) {
                MonitorWatchdogWorker.schedule(context)
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(intent)
                    } else {
                        context.startService(intent)
                    }
                }
            } else {
                MonitorWatchdogWorker.cancel(context)
                if (isRunning) {
                    intent.action = ACTION_STOP
                    runCatching { context.startService(intent) }
                } else {
                    runCatching { context.stopService(intent) }
                }
            }
        }
    }
}
