package com.hexaro.datapulse.data

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.Process

data class RecentUidUsage(
    val uid: Int,
    val mobileRxBytes: Long,
    val mobileTxBytes: Long,
    val wifiRxBytes: Long,
    val wifiTxBytes: Long
)

/**
 * Samples per-UID TrafficStats deltas at a short interval into a rolling in-memory buffer
 * so short live windows (1-10 min) reflect actual recent usage rather than NetworkStatsManager's
 * ~2-hour system buckets.
 */
object RecentUsageTracker {

    private const val SAMPLE_INTERVAL_MS = 5_000L
    private const val MAX_WINDOW_MS = 12 * 60_000L
    private const val UID_CACHE_TTL_MS = 60_000L

    private data class IntervalDelta(
        val timestampMs: Long,
        val isMobile: Boolean,
        val deltas: Map<Int, Pair<Long, Long>>
    )

    private val lock = Any()
    private val intervals = ArrayDeque<IntervalDelta>()
    private var prevCounters: Map<Int, Pair<Long, Long>> = emptyMap()
    private var cachedUids: List<Int> = emptyList()
    private var lastUidRefreshMs: Long = 0L
    private var lastSampleMs: Long = 0L
    private var startedAtMs: Long = 0L

    fun getStartedAtMs(): Long = synchronized(lock) { startedAtMs }

    fun sampleIfNeeded(context: Context) {
        val now = System.currentTimeMillis()
        synchronized(lock) {
            if (now - lastSampleMs < SAMPLE_INTERVAL_MS - 500L) return
            lastSampleMs = now
            if (startedAtMs == 0L) {
                startedAtMs = now
            }

            if (now - lastUidRefreshMs >= UID_CACHE_TTL_MS || cachedUids.isEmpty()) {
                cachedUids = loadCandidateUids(context.packageManager)
                lastUidRefreshMs = now
            }

            val current = HashMap<Int, Pair<Long, Long>>(cachedUids.size)
            for (uid in cachedUids) {
                val rx = TrafficStats.getUidRxBytes(uid)
                val tx = TrafficStats.getUidTxBytes(uid)
                if (rx >= 0L || tx >= 0L) {
                    current[uid] = rx.coerceAtLeast(0L) to tx.coerceAtLeast(0L)
                }
            }

            if (prevCounters.isNotEmpty()) {
                val isMobile = isMobileActive(context)
                val deltas = HashMap<Int, Pair<Long, Long>>()
                for ((uid, cur) in current) {
                    val prev = prevCounters[uid] ?: continue
                    val dRx = (cur.first - prev.first).coerceAtLeast(0L)
                    val dTx = (cur.second - prev.second).coerceAtLeast(0L)
                    if (dRx > 0L || dTx > 0L) {
                        deltas[uid] = dRx to dTx
                    }
                }
                intervals.addLast(IntervalDelta(now, isMobile, deltas))
                val cutoff = now - MAX_WINDOW_MS
                while (intervals.isNotEmpty() && intervals.first().timestampMs < cutoff) {
                    intervals.removeFirst()
                }
            }

            prevCounters = current
        }
    }

    fun queryWindow(windowMinutes: Int): List<RecentUidUsage> {
        val cutoff = System.currentTimeMillis() - (windowMinutes * 60_000L)
        synchronized(lock) {
            val acc = HashMap<Int, LongArray>()
            for (entry in intervals) {
                if (entry.timestampMs < cutoff) continue
                for ((uid, pair) in entry.deltas) {
                    val arr = acc.getOrPut(uid) { LongArray(4) }
                    if (entry.isMobile) {
                        arr[0] += pair.first
                        arr[1] += pair.second
                    } else {
                        arr[2] += pair.first
                        arr[3] += pair.second
                    }
                }
            }
            return acc.entries.map { (uid, arr) ->
                RecentUidUsage(
                    uid = uid,
                    mobileRxBytes = arr[0],
                    mobileTxBytes = arr[1],
                    wifiRxBytes = arr[2],
                    wifiTxBytes = arr[3]
                )
            }
        }
    }

    private fun loadCandidateUids(pm: PackageManager): List<Int> {
        val uids = LinkedHashSet<Int>()
        uids.add(Process.SYSTEM_UID)
        try {
            @Suppress("DEPRECATION")
            val apps = pm.getInstalledApplications(0)
            for (app in apps) {
                uids.add(app.uid)
            }
        } catch (_: Exception) {
        }
        return uids.toList()
    }

    private fun isMobileActive(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }
}
