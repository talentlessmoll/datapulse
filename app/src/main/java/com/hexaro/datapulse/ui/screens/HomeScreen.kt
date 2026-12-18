package com.hexaro.datapulse.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hexaro.datapulse.data.DailyUsagePoint
import com.hexaro.datapulse.data.DataPlanConfig
import com.hexaro.datapulse.data.Formatting
import com.hexaro.datapulse.data.NetworkOverview
import com.hexaro.datapulse.data.PeriodDeviceUsage
import com.hexaro.datapulse.data.PlanPeriod
import com.hexaro.datapulse.ui.theme.PulseBlue
import com.hexaro.datapulse.ui.theme.PulseBorder
import com.hexaro.datapulse.ui.theme.PulseCard
import com.hexaro.datapulse.ui.theme.PulseGreen
import com.hexaro.datapulse.ui.theme.PulseMuted
import com.hexaro.datapulse.ui.theme.PulsePurple
import com.hexaro.datapulse.ui.theme.PulseRed
import com.hexaro.datapulse.ui.theme.PulseText
import java.util.Calendar

@Composable
fun HomeScreen(
    hasUsageAccess: Boolean,
    overview: NetworkOverview,
    deviceMonthly: List<PeriodDeviceUsage>,
    deviceWeekly: List<PeriodDeviceUsage>,
    planConfig: DataPlanConfig,
    onRefresh: () -> Unit,
    onOpenSetup: () -> Unit
) {
    var homeTab by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = homeTab) {
            Tab(selected = homeTab == 0, onClick = { homeTab = 0 }, text = { Text("Overview") })
            Tab(selected = homeTab == 1, onClick = { homeTab = 1 }, text = { Text("Device Usage") })
        }

        if (homeTab == 0) {
            OverviewSubTab(hasUsageAccess, overview, planConfig, onRefresh, onOpenSetup)
        } else {
            DeviceUsageSubTab(deviceMonthly, deviceWeekly)
        }
    }
}

@Composable
private fun OverviewSubTab(
    hasUsageAccess: Boolean,
    overview: NetworkOverview,
    planConfig: DataPlanConfig,
    onRefresh: () -> Unit,
    onOpenSetup: () -> Unit
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (!hasUsageAccess) {
            Card(
                colors = CardDefaults.cardColors(containerColor = PulseCard),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, PulsePurple, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = PulsePurple)
                        Spacer(Modifier.width(8.dp))
                        Text("Usage Access Required", fontWeight = FontWeight.Bold, color = PulseText)
                    }
                    Text(
                        "Grant Usage Access so DataPulse can read per-app mobile and Wi-Fi traffic locally on your device.",
                        color = PulseMuted,
                        fontSize = 13.sp
                    )
                    Button(onClick = {
                        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }) {
                        Text("Grant Usage Access")
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Today's data usage",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PulseText
            )
            IconButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = PulseMuted)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            UsageSummaryCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.CellTower,
                iconTint = PulseRed,
                label = "Mobile",
                total = Formatting.formatBytes(overview.mobileTotalBytes),
                sent = Formatting.formatBytes(overview.mobileTxBytes),
                received = Formatting.formatBytes(overview.mobileRxBytes)
            )
            UsageSummaryCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.Wifi,
                iconTint = PulseGreen,
                label = "Wi-Fi",
                total = Formatting.formatBytes(overview.wifiTotalBytes),
                sent = Formatting.formatBytes(overview.wifiTxBytes),
                received = Formatting.formatBytes(overview.wifiRxBytes)
            )
        }

        PlanStatusCard(
            planConfig = planConfig,
            usedBytes = overview.planUsedBytes,
            onConfigure = onOpenSetup
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = PulseCard),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, PulseBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "This week's overview",
                        fontWeight = FontWeight.Bold,
                        color = PulseText,
                        fontSize = 15.sp
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendDot(color = PulseBlue, label = "Mobile")
                        LegendDot(color = PulseGreen, label = "Wi-Fi")
                    }
                }
                Spacer(Modifier.height(16.dp))
                WeeklyBarChart(points = overview.weeklyHistory)
            }
        }
    }
}

@Composable
private fun DeviceUsageSubTab(
    monthly: List<PeriodDeviceUsage>,
    weekly: List<PeriodDeviceUsage>
) {
    var periodTab by remember { mutableIntStateOf(0) }
    val list = if (periodTab == 0) monthly else weekly
    val chartItems = remember(list) { list.take(5).reversed() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        TabRow(selectedTabIndex = periodTab) {
            Tab(selected = periodTab == 0, onClick = { periodTab = 0 }, text = { Text("Monthly") })
            Tab(selected = periodTab == 1, onClick = { periodTab = 1 }, text = { Text("Weekly") })
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = PulseCard),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, PulseBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (periodTab == 0) "Monthly totals" else "Weekly totals",
                        fontWeight = FontWeight.Bold,
                        color = PulseText,
                        fontSize = 14.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LegendDot(color = PulseBlue, label = "Mobile")
                        LegendDot(color = PulsePurple, label = "Wi-Fi")
                    }
                }
                Spacer(Modifier.height(14.dp))
                if (chartItems.isEmpty()) {
                    Text("No device usage history available.", color = PulseMuted, fontSize = 13.sp)
                } else {
                    val maxVal = chartItems.maxOf { maxOf(it.mobileTotalBytes, it.wifiTotalBytes) }.coerceAtLeast(1L)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                    ) {
                        val groupW = size.width / chartItems.size
                        val barW = (groupW * 0.28f).coerceAtLeast(10f)
                        val gap = 4f
                        val h = size.height
                        for (i in 0..4) {
                            val y = h * (i / 4f)
                            drawLine(Color(0xFF283040), Offset(0f, y), Offset(size.width, y), 1f)
                        }
                        chartItems.forEachIndexed { idx, p ->
                            val cx = groupW * idx + groupW / 2f
                            val mH = ((p.mobileTotalBytes.toFloat() / maxVal.toFloat()) * (h - 8f)).coerceAtLeast(if (p.mobileTotalBytes > 0) 6f else 0f)
                            val wH = ((p.wifiTotalBytes.toFloat() / maxVal.toFloat()) * (h - 8f)).coerceAtLeast(if (p.wifiTotalBytes > 0) 6f else 0f)
                            if (mH > 0f) {
                                drawRoundRect(
                                    color = PulseBlue,
                                    topLeft = Offset(cx - barW - gap / 2f, h - mH),
                                    size = Size(barW, mH),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                            }
                            if (wH > 0f) {
                                drawRoundRect(
                                    color = PulsePurple,
                                    topLeft = Offset(cx + gap / 2f, h - wH),
                                    size = Size(barW, wH),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                        chartItems.forEach { p ->
                            Text(p.shortLabel, color = PulseMuted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // Breakdown table (Download | Upload | Total)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.weight(1.1f))
            Text("Download", color = PulseMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            Text("Upload", color = PulseMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            Text("Total", color = PulseMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }

        list.forEach { item ->
            Card(
                colors = CardDefaults.cardColors(containerColor = PulseCard),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, PulseBorder, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(item.label, color = PulseText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    HorizontalDivider(color = PulseBorder)
                    DeviceUsageRow(
                        label = "Mobile",
                        labelColor = PulseBlue,
                        rx = item.mobileRxBytes,
                        tx = item.mobileTxBytes,
                        total = item.mobileTotalBytes
                    )
                    DeviceUsageRow(
                        label = "Wi-Fi",
                        labelColor = PulsePurple,
                        rx = item.wifiRxBytes,
                        tx = item.wifiTxBytes,
                        total = item.wifiTotalBytes
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceUsageRow(
    label: String,
    labelColor: Color,
    rx: Long,
    tx: Long,
    total: Long
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = labelColor, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.weight(1.1f))
        Text(Formatting.formatBytes(rx), color = PulseText, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        Text(Formatting.formatBytes(tx), color = PulseText, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        Text(Formatting.formatBytes(total), color = PulseText, fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun UsageSummaryCard(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    label: String,
    total: String,
    sent: String,
    received: String
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = PulseCard),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.border(1.dp, PulseBorder, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
                Text(label, color = PulseMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            Text(total, color = PulseText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(sent, color = PulseText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text("Sent", color = PulseMuted, fontSize = 10.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(received, color = PulseText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text("Received", color = PulseMuted, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun PlanStatusCard(
    planConfig: DataPlanConfig,
    usedBytes: Long,
    onConfigure: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = PulseCard),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, PulseBorder, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!planConfig.enabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("No data plan active", fontWeight = FontWeight.Bold, color = PulseText)
                        Text("Set a daily or monthly quota in Setup", color = PulseMuted, fontSize = 12.sp)
                    }
                    Button(onClick = onConfigure) {
                        Text("Set Plan")
                    }
                }
            } else {
                val totalBytes = planConfig.totalMb * 1024L * 1024L
                val daysRemaining = if (planConfig.period == PlanPeriod.DAILY) {
                    1
                } else {
                    val cal = Calendar.getInstance()
                    (cal.getActualMaximum(Calendar.DAY_OF_MONTH) - cal.get(Calendar.DAY_OF_MONTH) + 1).coerceAtLeast(1)
                }
                val metrics = Formatting.computePlanMetrics(totalBytes, usedBytes, daysRemaining)
                val progress = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "${planConfig.period.label} plan active",
                        fontWeight = FontWeight.Bold,
                        color = PulseText,
                        fontSize = 15.sp
                    )
                    Text("${metrics.usedPercent}% used", color = PulseBlue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    "${Formatting.formatBytes(metrics.remainingBytes)} remaining",
                    color = PulseText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (metrics.usedPercent >= planConfig.warningPercent) PulseRed else PulseBlue,
                    trackColor = PulseBorder
                )
                if (planConfig.smartAllocationEnabled && planConfig.period == PlanPeriod.MONTHLY) {
                    Text(
                        "Smart daily allowance: ${Formatting.formatBytes(metrics.dailyQuotaBytes)} / day ($daysRemaining days left)",
                        color = PulseGreen,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(label, color = PulseMuted, fontSize = 12.sp)
    }
}

@Composable
private fun WeeklyBarChart(points: List<DailyUsagePoint>) {
    if (points.isEmpty()) {
        Text("No weekly data available yet.", color = PulseMuted, fontSize = 13.sp)
        return
    }
    val maxVal = points.maxOf { maxOf(it.mobileBytes, it.wifiBytes) }.coerceAtLeast(1L)

    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
        ) {
            val groupWidth = size.width / points.size
            val barWidth = (groupWidth * 0.24f).coerceAtLeast(8f)
            val gap = 4f
            val chartHeight = size.height

            for (i in 0..3) {
                val y = chartHeight * (i / 3f)
                drawLine(
                    color = Color(0xFF283040),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f
                )
            }

            points.forEachIndexed { index, pt ->
                val centerX = groupWidth * index + groupWidth / 2f
                val mobileH = ((pt.mobileBytes.toFloat() / maxVal.toFloat()) * (chartHeight - 8f)).coerceAtLeast(if (pt.mobileBytes > 0) 6f else 0f)
                val wifiH = ((pt.wifiBytes.toFloat() / maxVal.toFloat()) * (chartHeight - 8f)).coerceAtLeast(if (pt.wifiBytes > 0) 6f else 0f)

                if (mobileH > 0f) {
                    drawRoundRect(
                        color = PulseBlue,
                        topLeft = Offset(centerX - barWidth - gap / 2f, chartHeight - mobileH),
                        size = Size(barWidth, mobileH),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
                if (wifiH > 0f) {
                    drawRoundRect(
                        color = PulseGreen,
                        topLeft = Offset(centerX + gap / 2f, chartHeight - wifiH),
                        size = Size(barWidth, wifiH),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            points.forEach { pt ->
                Text(pt.dayLabel, color = PulseMuted, fontSize = 11.sp)
            }
        }
    }
}
