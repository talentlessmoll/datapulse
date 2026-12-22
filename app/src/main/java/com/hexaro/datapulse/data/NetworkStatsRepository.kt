package com.hexaro.datapulse.data

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class NetworkStatsRepository(private val context: Context) {

    private val statsManager = context.getSystemService(Context.NETWORK_STATS_SERVICE) as NetworkStatsManager
    private val packageManager = context.packageManager

    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun activeConnectionLabel(): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return "Disconnected"
        val caps = cm.getNetworkCapabilities(network) ?: return "Disconnected"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
    }

    suspend fun loadOverview(planConfig: DataPlanConfig): NetworkOverview = withContext(Dispatchers.IO) {
        if (!hasUsageAccess()) return@withContext NetworkOverview()

        val now = System.currentTimeMillis()
        val todayStart = computeDayStart(planConfig.resetHour, planConfig.resetMinute)

        val mobileToday = queryDeviceTotals(NetworkCapabilities.TRANSPORT_CELLULAR, todayStart, now)
        val wifiToday = queryDeviceTotals(NetworkCapabilities.TRANSPORT_WIFI, todayStart, now)

        val planStart = if (planConfig.period == PlanPeriod.DAILY) {
            todayStart
        } else {
            computeMonthStart(planConfig.resetHour, planConfig.resetMinute)
        }
        val planUsed = if (planConfig.excludedPackages.isEmpty()) {
            val m = queryDeviceTotals(NetworkCapabilities.TRANSPORT_CELLULAR, planStart, now)
            m.first + m.second
        } else {
            queryAppUsageRaw(planStart, now)
                .filterKeys { pkg -> pkg !in planConfig.excludedPackages }
                .values
                .sumOf { it.mobileRx + it.mobileTx }
        }

        val weekly = computeWeeklyBreakdown(planConfig.resetHour, planConfig.resetMinute)

        NetworkOverview(
            mobileRxBytes = mobileToday.first,
            mobileTxBytes = mobileToday.second,
            wifiRxBytes = wifiToday.first,
            wifiTxBytes = wifiToday.second,
            planUsedBytes = planUsed,
            weeklyHistory = weekly
        )
    }

    suspend fun loadAppUsage(
        timeframe: Timeframe,
        planConfig: DataPlanConfig
    ): List<AppUsageItem> = withContext(Dispatchers.IO) {
        if (!hasUsageAccess()) return@withContext emptyList()

        val now = System.currentTimeMillis()
        val start = computeRangeStart(timeframe, planConfig.resetHour, planConfig.resetMinute)
        val byPkg = queryAppUsageRaw(start, now)

        byPkg.values
            .filter { it.packageName !in planConfig.excludedPackages }
            .map { acc ->
                val (label, icon) = resolveAppInfo(acc.uid, acc.packageName)
                AppUsageItem(
                    uid = acc.uid,
                    packageName = acc.packageName,
                    appName = label,
                    icon = icon,
                    mobileRxBytes = acc.mobileRx,
                    mobileTxBytes = acc.mobileTx,
                    wifiRxBytes = acc.wifiRx,
                    wifiTxBytes = acc.wifiTx,
                    roamingBytes = acc.roaming
                )
            }
            .filter { it.totalBytes > 0L }
            .sortedByDescending { it.totalBytes }
    }

    suspend fun loadRecentAppUsage(
        windowMinutes: Int,
        planConfig: DataPlanConfig
    ): List<AppUsageItem> = withContext(Dispatchers.IO) {
        RecentUsageTracker.sampleIfNeeded(context)
        val raw = RecentUsageTracker.queryWindow(windowMinutes)
        val merged = HashMap<String, MutableAppAcc>()
        for (entry in raw) {
            val pkg = resolveUidKey(entry.uid)
            if (pkg in planConfig.excludedPackages) continue
            val acc = merged.getOrPut(pkg) { MutableAppAcc(entry.uid, pkg) }
            acc.mobileRx += entry.mobileRxBytes
            acc.mobileTx += entry.mobileTxBytes
            acc.wifiRx += entry.wifiRxBytes
            acc.wifiTx += entry.wifiTxBytes
        }
        merged.values
            .map { acc ->
                val (label, icon) = resolveAppInfo(acc.uid, acc.packageName)
                AppUsageItem(
                    uid = acc.uid,
                    packageName = acc.packageName,
                    appName = label,
                    icon = icon,
                    mobileRxBytes = acc.mobileRx,
                    mobileTxBytes = acc.mobileTx,
                    wifiRxBytes = acc.wifiRx,
                    wifiTxBytes = acc.wifiTx,
                    roamingBytes = 0L
                )
            }
            .filter { it.totalBytes > 0L }
            .sortedByDescending { it.totalBytes }
    }

    suspend fun listInstalledPackages(): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val apps = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
        apps.map { info ->
            val label = packageManager.getApplicationLabel(info).toString()
            info.packageName to label
        }.sortedBy { it.second.lowercase(Locale.getDefault()) }
    }

    private fun queryDeviceTotals(transportType: Int, startMs: Long, endMs: Long): Pair<Long, Long> {
        return try {
            val bucket = statsManager.querySummaryForDevice(transportType, null, startMs, endMs)
            bucket.rxBytes to bucket.txBytes
        } catch (_: SecurityException) {
            0L to 0L
        } catch (_: Exception) {
            0L to 0L
        }
    }

    private data class MutableAppAcc(
        val uid: Int,
        val packageName: String,
        var mobileRx: Long = 0L,
        var mobileTx: Long = 0L,
        var wifiRx: Long = 0L,
        var wifiTx: Long = 0L,
        var roaming: Long = 0L
    )

    private fun queryAppUsageRaw(startMs: Long, endMs: Long): Map<String, MutableAppAcc> {
        val map = HashMap<String, MutableAppAcc>()
        collectForTransport(NetworkCapabilities.TRANSPORT_CELLULAR, startMs, endMs, true, map)
        collectForTransport(NetworkCapabilities.TRANSPORT_WIFI, startMs, endMs, false, map)
        return map
    }

    private fun collectForTransport(
        transportType: Int,
        startMs: Long,
        endMs: Long,
        isMobile: Boolean,
        out: MutableMap<String, MutableAppAcc>
    ) {
        try {
            val stats = statsManager.querySummary(transportType, null, startMs, endMs)
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val uid = bucket.uid
                val pkg = resolveUidKey(uid)
                val acc = out.getOrPut(pkg) { MutableAppAcc(uid, pkg) }
                if (isMobile) {
                    acc.mobileRx += bucket.rxBytes
                    acc.mobileTx += bucket.txBytes
                    if (bucket.roaming == NetworkStats.Bucket.ROAMING_YES) {
                        acc.roaming += bucket.rxBytes + bucket.txBytes
                    }
                } else {
                    acc.wifiRx += bucket.rxBytes
                    acc.wifiTx += bucket.txBytes
                }
            }
            stats.close()
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
    }

    private fun resolveUidKey(uid: Int): String {
        return when (uid) {
            NetworkStats.Bucket.UID_REMOVED -> "system:removed"
            NetworkStats.Bucket.UID_TETHERING -> "system:tethering"
            Process.SYSTEM_UID -> "android"
            else -> {
                val pkgs = packageManager.getPackagesForUid(uid)
                pkgs?.firstOrNull() ?: "uid:$uid"
            }
        }
    }

    private fun resolveAppInfo(uid: Int, packageName: String): Pair<String, android.graphics.drawable.Drawable?> {
        return when (packageName) {
            "system:removed" -> "Removed apps" to null
            "system:tethering" -> "Tethering & Hotspot" to null
            "android" -> "Android System" to null
            else -> {
                val systemLabel = when (uid) {
                    1000 -> "Android System"
                    1001 -> "Phone & Radio Services"
                    1010 -> "Wi-Fi System"
                    1013 -> "Media Server"
                    1051 -> "DNS resolution daemon (netd)"
                    1068 -> "Network Stack"
                    1073 -> "Network Tethering"
                    else -> null
                }
                if (systemLabel != null && packageName.startsWith("uid:")) {
                    return systemLabel to null
                }
                try {
                    val info = packageManager.getApplicationInfo(packageName, 0)
                    val label = packageManager.getApplicationLabel(info).toString()
                    val icon = packageManager.getApplicationIcon(info)
                    label to icon
                } catch (_: Exception) {
                    val fallback = systemLabel ?: if (packageName.startsWith("uid:")) "System ($uid)" else packageName
                    fallback to null
                }
            }
        }
    }

    suspend fun loadDeviceMonthlyUsage(months: Int = 6): List<PeriodDeviceUsage> = withContext(Dispatchers.IO) {
        if (!hasUsageAccess()) return@withContext emptyList()
        val fullFmt = SimpleDateFormat("MMMM yyyy", Locale.US)
        val shortFmt = SimpleDateFormat("MMM yy", Locale.US)
        val now = System.currentTimeMillis()
        val out = ArrayList<PeriodDeviceUsage>(months)

        for (i in 0 until months) {
            val startCal = Calendar.getInstance().apply {
                add(Calendar.MONTH, -i)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val endCal = (startCal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
            val start = startCal.timeInMillis
            val end = if (i == 0) now else endCal.timeInMillis
            val mobile = queryDeviceTotals(NetworkCapabilities.TRANSPORT_CELLULAR, start, end)
            val wifi = queryDeviceTotals(NetworkCapabilities.TRANSPORT_WIFI, start, end)
            if (mobile.first + mobile.second + wifi.first + wifi.second > 0L || i == 0) {
                out.add(
                    PeriodDeviceUsage(
                        label = fullFmt.format(startCal.time),
                        shortLabel = shortFmt.format(startCal.time),
                        mobileRxBytes = mobile.first,
                        mobileTxBytes = mobile.second,
                        wifiRxBytes = wifi.first,
                        wifiTxBytes = wifi.second
                    )
                )
            }
        }
        out
    }

    suspend fun loadDeviceWeeklyUsage(weeks: Int = 6): List<PeriodDeviceUsage> = withContext(Dispatchers.IO) {
        if (!hasUsageAccess()) return@withContext emptyList()
        val rangeFmt = SimpleDateFormat("MMM d", Locale.US)
        val now = System.currentTimeMillis()
        val out = ArrayList<PeriodDeviceUsage>(weeks)

        for (i in 0 until weeks) {
            val startCal = Calendar.getInstance().apply {
                set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis > now) add(Calendar.WEEK_OF_YEAR, -1)
                add(Calendar.WEEK_OF_YEAR, -i)
            }
            val endCal = (startCal.clone() as Calendar).apply { add(Calendar.WEEK_OF_YEAR, 1) }
            val start = startCal.timeInMillis
            val end = if (i == 0) now else endCal.timeInMillis
            val endLabelCal = (endCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
            val mobile = queryDeviceTotals(NetworkCapabilities.TRANSPORT_CELLULAR, start, end)
            val wifi = queryDeviceTotals(NetworkCapabilities.TRANSPORT_WIFI, start, end)
            if (mobile.first + mobile.second + wifi.first + wifi.second > 0L || i == 0) {
                val label = if (i == 0) "This week" else "${rangeFmt.format(startCal.time)} – ${rangeFmt.format(endLabelCal.time)}"
                val shortLabel = if (i == 0) "This wk" else rangeFmt.format(startCal.time)
                out.add(
                    PeriodDeviceUsage(
                        label = label,
                        shortLabel = shortLabel,
                        mobileRxBytes = mobile.first,
                        mobileTxBytes = mobile.second,
                        wifiRxBytes = wifi.first,
                        wifiTxBytes = wifi.second
                    )
                )
            }
        }
        out
    }

    private fun computeWeeklyBreakdown(resetHour: Int, resetMinute: Int): List<DailyUsagePoint> {
        val fmt = SimpleDateFormat("EEE", Locale.US)
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, resetHour)
            set(Calendar.MINUTE, resetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis > System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, -1)
            }
        }
        val points = ArrayList<DailyUsagePoint>(7)
        val now = System.currentTimeMillis()
        for (offset in 6 downTo 0) {
            val dayCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
            val start = dayCal.timeInMillis
            val end = if (offset == 0) now else start + 86_400_000L
            val mobile = queryDeviceTotals(NetworkCapabilities.TRANSPORT_CELLULAR, start, end)
            val wifi = queryDeviceTotals(NetworkCapabilities.TRANSPORT_WIFI, start, end)
            points.add(
                DailyUsagePoint(
                    dayLabel = fmt.format(dayCal.time),
                    mobileBytes = mobile.first + mobile.second,
                    wifiBytes = wifi.first + wifi.second
                )
            )
        }
        return points
    }

    private fun computeRangeStart(timeframe: Timeframe, resetHour: Int, resetMinute: Int): Long {
        val cal = Calendar.getInstance()
        return when (timeframe) {
            Timeframe.TODAY -> computeDayStart(resetHour, resetMinute)
            Timeframe.THIS_WEEK -> {
                cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
                cal.set(Calendar.HOUR_OF_DAY, resetHour)
                cal.set(Calendar.MINUTE, resetMinute)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                if (cal.timeInMillis > System.currentTimeMillis()) {
                    cal.add(Calendar.WEEK_OF_YEAR, -1)
                }
                cal.timeInMillis
            }
            Timeframe.THIS_MONTH -> computeMonthStart(resetHour, resetMinute)
            Timeframe.THIS_YEAR -> {
                cal.set(Calendar.MONTH, Calendar.JANUARY)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis
            }
            Timeframe.ALL_TIME -> 0L
        }
    }

    private fun computeDayStart(resetHour: Int, resetMinute: Int): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, resetHour)
            set(Calendar.MINUTE, resetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis > System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, -1)
            }
        }
        return cal.timeInMillis
    }

    private fun computeMonthStart(resetHour: Int, resetMinute: Int): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, resetHour)
            set(Calendar.MINUTE, resetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}
