package com.hexaro.datapulse.data

import android.graphics.drawable.Drawable
import kotlinx.serialization.Serializable

enum class Timeframe(val label: String) {
    TODAY("Today"),
    THIS_WEEK("This week"),
    THIS_MONTH("This month"),
    THIS_YEAR("This year"),
    ALL_TIME("All time")
}

enum class RecentWindow(val minutes: Int, val label: String, val shortLabel: String) {
    ONE_MIN(1, "Last 1 min", "1m"),
    TWO_MIN(2, "Last 2 min", "2m"),
    THREE_MIN(3, "Last 3 min", "3m"),
    FIVE_MIN(5, "Last 5 min", "5m"),
    TEN_MIN(10, "Last 10 min", "10m")
}

@Serializable
enum class PlanPeriod(val label: String) {
    DAILY("Daily"),
    MONTHLY("Monthly")
}

@Serializable
enum class NotificationIconStyle(val label: String) {
    SPEED("Speed"),
    DATA("Data Bars"),
    PULSE("Ring / Pulse")
}

@Serializable
enum class NotificationLayoutStyle(val label: String, val description: String) {
    COMPACT("Compact", "Single-line usage + speed summary"),
    DETAILED("Detailed", "Multi-line Mobile, Wi-Fi, speed & plan balance"),
    MINIMAL("Minimal", "Clean speed & total only"),
    PLAN_BAR("Plan Progress", "Includes visual data plan progress bar")
}

@Serializable
data class DataPlanConfig(
    val enabled: Boolean = false,
    val totalMb: Long = 2048L,
    val period: PlanPeriod = PlanPeriod.DAILY,
    val resetHour: Int = 0,
    val resetMinute: Int = 0,
    val warningPercent: Int = 85,
    val alertEnabled: Boolean = false,
    val smartAllocationEnabled: Boolean = false,
    val excludedPackages: Set<String> = emptySet()
)

@Serializable
data class NotificationConfig(
    val stickyEnabled: Boolean = false,
    val liveSpeedEnabled: Boolean = true,
    val showMobile: Boolean = true,
    val showWifi: Boolean = true,
    val alwaysShowTotal: Boolean = true,
    val autoHideSpeedWhenDisconnected: Boolean = false,
    val combineNotifications: Boolean = true,
    val showOnLockScreen: Boolean = false,
    val refreshSeconds: Int = 60,
    val iconStyle: NotificationIconStyle = NotificationIconStyle.SPEED,
    val layoutStyle: NotificationLayoutStyle = NotificationLayoutStyle.DETAILED,
    val speedInBits: Boolean = false
)

@Serializable
data class WidgetConfig(
    val refreshMinutes: Int = 1,
    val showRemainingData: Boolean = true,
    val showWifiUsage: Boolean = true
)

data class AppUsageItem(
    val uid: Int,
    val packageName: String,
    val appName: String,
    val icon: Drawable?,
    val mobileRxBytes: Long,
    val mobileTxBytes: Long,
    val wifiRxBytes: Long,
    val wifiTxBytes: Long,
    val roamingBytes: Long
) {
    val totalRxBytes: Long get() = mobileRxBytes + wifiRxBytes
    val totalTxBytes: Long get() = mobileTxBytes + wifiTxBytes
    val mobileTotalBytes: Long get() = mobileRxBytes + mobileTxBytes
    val wifiTotalBytes: Long get() = wifiRxBytes + wifiTxBytes
    val totalBytes: Long get() = mobileTotalBytes + wifiTotalBytes

    fun filteredBytes(
        includeMobile: Boolean,
        includeWifi: Boolean,
        includeDownload: Boolean,
        includeUpload: Boolean,
        includeRoaming: Boolean,
        includeExRoaming: Boolean
    ): Pair<Long, Long> {
        var rx = 0L
        var tx = 0L
        if (includeMobile) {
            val mobileFactorOk = includeRoaming || includeExRoaming
            if (mobileFactorOk) {
                if (!includeRoaming && roamingBytes >= mobileTotalBytes && mobileTotalBytes > 0) {
                    // Only roaming traffic present
                } else {
                    if (includeDownload) rx += mobileRxBytes
                    if (includeUpload) tx += mobileTxBytes
                }
            }
        }
        if (includeWifi) {
            if (includeDownload) rx += wifiRxBytes
            if (includeUpload) tx += wifiTxBytes
        }
        return rx to tx
    }
}

data class DailyUsagePoint(
    val dayLabel: String,
    val mobileBytes: Long,
    val wifiBytes: Long
)

data class PeriodDeviceUsage(
    val label: String,
    val shortLabel: String,
    val mobileRxBytes: Long,
    val mobileTxBytes: Long,
    val wifiRxBytes: Long,
    val wifiTxBytes: Long
) {
    val mobileTotalBytes: Long get() = mobileRxBytes + mobileTxBytes
    val wifiTotalBytes: Long get() = wifiRxBytes + wifiTxBytes
}

data class NetworkOverview(
    val mobileRxBytes: Long = 0L,
    val mobileTxBytes: Long = 0L,
    val wifiRxBytes: Long = 0L,
    val wifiTxBytes: Long = 0L,
    val planUsedBytes: Long = 0L,
    val weeklyHistory: List<DailyUsagePoint> = emptyList()
) {
    val mobileTotalBytes: Long get() = mobileRxBytes + mobileTxBytes
    val wifiTotalBytes: Long get() = wifiRxBytes + wifiTxBytes
    val totalBytes: Long get() = mobileTotalBytes + wifiTotalBytes
}

data class SpeedSample(
    val timestampMs: Long,
    val rxBytesPerSec: Long,
    val txBytesPerSec: Long
)

data class SpeedTestServer(
    val id: String,
    val name: String,
    val location: String,
    val downloadUrl: String,
    val uploadUrl: String
)

enum class SpeedTestPhase {
    IDLE,
    PINGING,
    DOWNLOADING,
    UPLOADING,
    DONE,
    ERROR
}

data class SpeedTestState(
    val phase: SpeedTestPhase = SpeedTestPhase.IDLE,
    val pingMs: Long? = null,
    val jitterMs: Long? = null,
    val downloadMbps: Double = 0.0,
    val uploadMbps: Double = 0.0,
    val downloadHistory: List<Double> = emptyList(),
    val uploadHistory: List<Double> = emptyList(),
    val progress: Float = 0f,
    val errorMessage: String? = null
)

@Serializable
data class DiagnosticEntry(
    val timestampMs: Long,
    val connectionType: String,
    val dnsOk: Boolean,
    val httpOk: Boolean,
    val latencyMs: Long?,
    val downloadMbps: Double?,
    val summary: String
)
