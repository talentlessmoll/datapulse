package com.hexaro.datapulse.data

import java.util.Locale
import kotlin.math.max

object Formatting {

    fun formatBytes(bytes: Long): String {
        val safe = max(0L, bytes)
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            safe >= gb -> String.format(Locale.US, "%.2f GB", safe / gb)
            safe >= mb -> String.format(Locale.US, "%.2f MB", safe / mb)
            safe >= kb -> String.format(Locale.US, "%.1f KB", safe / kb)
            else -> "$safe B"
        }
    }

    fun formatSpeed(bytesPerSec: Long, inBits: Boolean): String {
        val safe = max(0L, bytesPerSec)
        if (inBits) {
            val bits = safe * 8.0
            return when {
                bits >= 1_000_000_000.0 -> String.format(Locale.US, "%.2f Gbit/s", bits / 1_000_000_000.0)
                bits >= 1_000_000.0 -> String.format(Locale.US, "%.2f Mbit/s", bits / 1_000_000.0)
                bits >= 1_000.0 -> String.format(Locale.US, "%.1f kbit/s", bits / 1_000.0)
                else -> String.format(Locale.US, "%.0f bit/s", bits)
            }
        }
        return when {
            safe >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB/s", safe / (1024.0 * 1024.0 * 1024.0))
            safe >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB/s", safe / (1024.0 * 1024.0))
            safe >= 1024L -> String.format(Locale.US, "%.1f KB/s", safe / 1024.0)
            else -> "$safe B/s"
        }
    }

    fun formatCompactSpeedValue(bytesPerSec: Long, inBits: Boolean): Pair<String, String> {
        val safe = max(0L, bytesPerSec)
        return if (inBits) {
            val bits = safe * 8.0
            when {
                bits >= 1_000_000.0 -> String.format(Locale.US, "%.1f", bits / 1_000_000.0) to "Mb/s"
                bits >= 1_000.0 -> String.format(Locale.US, "%.0f", bits / 1_000.0) to "kb/s"
                else -> String.format(Locale.US, "%.0f", bits) to "b/s"
            }
        } else {
            when {
                safe >= 1024L * 1024L -> String.format(Locale.US, "%.1f", safe / (1024.0 * 1024.0)) to "MB/s"
                safe >= 1024L -> String.format(Locale.US, "%.0f", safe / 1024.0) to "KB/s"
                else -> "$safe" to "B/s"
            }
        }
    }

    fun formatPercent(part: Long, total: Long): String {
        if (total <= 0L) return "0.00%"
        val pct = (part.toDouble() / total.toDouble()) * 100.0
        return String.format(Locale.US, "%.2f%%", pct)
    }

    /**
     * Computes remaining bytes and smart daily quota for a plan.
     */
    fun computePlanMetrics(
        planTotalBytes: Long,
        usedBytes: Long,
        daysRemainingInPeriod: Int
    ): PlanMetrics {
        val remaining = max(0L, planTotalBytes - usedBytes)
        val safeDays = max(1, daysRemainingInPeriod)
        val dailyQuota = remaining / safeDays
        val usedPercent = if (planTotalBytes > 0L) {
            ((usedBytes.toDouble() / planTotalBytes.toDouble()) * 100.0).toInt().coerceIn(0, 999)
        } else {
            0
        }
        return PlanMetrics(
            remainingBytes = remaining,
            dailyQuotaBytes = dailyQuota,
            usedPercent = usedPercent
        )
    }
}

data class PlanMetrics(
    val remainingBytes: Long,
    val dailyQuotaBytes: Long,
    val usedPercent: Int
)
