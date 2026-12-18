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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hexaro.datapulse.data.DailyUsagePoint
import com.hexaro.datapulse.data.DataPlanConfig
import com.hexaro.datapulse.data.Formatting
import com.hexaro.datapulse.data.NetworkOverview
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

            // Grid lines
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
