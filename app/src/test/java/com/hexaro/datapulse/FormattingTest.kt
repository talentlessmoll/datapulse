package com.hexaro.datapulse

import com.hexaro.datapulse.data.AppUsageItem
import com.hexaro.datapulse.data.Formatting
import org.junit.Assert.assertEquals
import org.junit.Test

class FormattingTest {

    @Test
    fun formatBytes_scalesCorrectly() {
        assertEquals("512 B", Formatting.formatBytes(512))
        assertEquals("1.5 KB", Formatting.formatBytes(1536))
        assertEquals("2.00 MB", Formatting.formatBytes(2L * 1024L * 1024L))
        assertEquals("1.50 GB", Formatting.formatBytes((1.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun formatSpeed_supportsBitsAndBytes() {
        assertEquals("8.0 kbit/s", Formatting.formatSpeed(1000L, inBits = true))
        assertEquals("1.0 KB/s", Formatting.formatSpeed(1024L, inBits = false))
    }

    @Test
    fun computePlanMetrics_calculatesRemainingAndDailyQuota() {
        val total = 10L * 1024L * 1024L * 1024L
        val used = 4L * 1024L * 1024L * 1024L
        val metrics = Formatting.computePlanMetrics(total, used, daysRemainingInPeriod = 3)
        assertEquals(6L * 1024L * 1024L * 1024L, metrics.remainingBytes)
        assertEquals(2L * 1024L * 1024L * 1024L, metrics.dailyQuotaBytes)
        assertEquals(40, metrics.usedPercent)
    }

    @Test
    fun appUsageItem_filtersMobileWifiDownloadUpload() {
        val item = AppUsageItem(
            uid = 10001,
            packageName = "com.example.app",
            appName = "Example",
            icon = null,
            mobileRxBytes = 100L,
            mobileTxBytes = 50L,
            wifiRxBytes = 400L,
            wifiTxBytes = 200L,
            roamingBytes = 0L
        )
        assertEquals(100L to 0L, item.filteredBytes(true, false, true, false, true, true))
        assertEquals(400L to 200L, item.filteredBytes(false, true, true, true, true, true))
    }
}
