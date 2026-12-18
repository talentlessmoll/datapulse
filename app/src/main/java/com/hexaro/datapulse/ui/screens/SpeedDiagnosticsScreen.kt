package com.hexaro.datapulse.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hexaro.datapulse.data.DiagnosticEntry
import com.hexaro.datapulse.data.Formatting
import com.hexaro.datapulse.data.NotificationConfig
import com.hexaro.datapulse.data.SpeedSample
import com.hexaro.datapulse.data.SpeedTestEngine
import com.hexaro.datapulse.data.SpeedTestPhase
import com.hexaro.datapulse.data.SpeedTestServer
import com.hexaro.datapulse.data.SpeedTestState
import com.hexaro.datapulse.ui.theme.PulseBlue
import com.hexaro.datapulse.ui.theme.PulseBorder
import com.hexaro.datapulse.ui.theme.PulseCard
import com.hexaro.datapulse.ui.theme.PulseGreen
import com.hexaro.datapulse.ui.theme.PulseMuted
import com.hexaro.datapulse.ui.theme.PulsePurple
import com.hexaro.datapulse.ui.theme.PulseRed
import com.hexaro.datapulse.ui.theme.PulseText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SpeedDiagnosticsScreen(
    samples: List<SpeedSample>,
    latestSample: SpeedSample,
    notifConfig: NotificationConfig,
    onUpdateNotif: ((NotificationConfig) -> NotificationConfig) -> Unit,
    selectedServer: SpeedTestServer,
    onSelectServer: (SpeedTestServer) -> Unit,
    speedTestState: SpeedTestState,
    onStartSpeedTest: () -> Unit,
    connectionLabel: String,
    isRunningDiagnostics: Boolean,
    diagnosticsHistory: List<DiagnosticEntry>,
    onRunDiagnostics: () -> Unit,
    onClearDiagnostics: () -> Unit
) {
    var subTab by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = subTab) {
            Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("Speed Meter") })
            Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("Speed Test") })
            Tab(selected = subTab == 2, onClick = { subTab = 2 }, text = { Text("Diagnostics") })
        }

        when (subTab) {
            0 -> SpeedMeterTab(samples, latestSample, notifConfig, onUpdateNotif)
            1 -> SpeedTestTab(selectedServer, onSelectServer, speedTestState, onStartSpeedTest)
            2 -> DiagnosticsTab(connectionLabel, isRunningDiagnostics, diagnosticsHistory, onRunDiagnostics, onClearDiagnostics)
        }
    }
}

@Composable
private fun SpeedMeterTab(
    samples: List<SpeedSample>,
    latest: SpeedSample,
    notifConfig: NotificationConfig,
    onUpdateNotif: ((NotificationConfig) -> NotificationConfig) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = PulseCard),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, PulseBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                SpeedAreaChart(samples = samples)
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            Formatting.formatSpeed(latest.rxBytesPerSec, notifConfig.speedInBits),
                            color = PulseBlue,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text("DOWNLOAD", color = PulseBlue, fontSize = 11.sp)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            Formatting.formatSpeed(latest.txBytesPerSec, notifConfig.speedInBits),
                            color = PulseGreen,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text("UPLOAD", color = PulseGreen, fontSize = 11.sp)
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = PulseCard),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, PulseBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Meter Settings", color = PulseBlue, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                SettingSwitchRow(
                    title = "Sticky notification",
                    subtitle = "See the current speed in status bar",
                    checked = notifConfig.stickyEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateNotif { it.copy(stickyEnabled = enabled) }
                    }
                )
                SettingSwitchRow(
                    title = "Data-rate multiple of bits",
                    subtitle = "kbit/s, Mbit/s, Gbit/s (1 kbit = 1000 bits)",
                    checked = notifConfig.speedInBits,
                    onCheckedChange = { inBits ->
                        onUpdateNotif { it.copy(speedInBits = inBits) }
                    }
                )
                Text(
                    "Tip: You can add the 'Net Speed' Quick Settings tile from your notification shade edit menu.",
                    color = PulseMuted,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun SpeedAreaChart(samples: List<SpeedSample>) {
    val maxBytes = samples.maxOfOrNull { maxOf(it.rxBytesPerSec, it.txBytesPerSec) }?.coerceAtLeast(1024L) ?: 1024L
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
    ) {
        val w = size.width
        val h = size.height
        for (i in 0..4) {
            val y = h * (i / 4f)
            drawLine(Color(0xFF283040), Offset(0f, y), Offset(w, y), 1f)
        }
        if (samples.size < 2) return@Canvas

        val stepX = w / (samples.size - 1).coerceAtLeast(1)
        val rxPath = Path()
        val txPath = Path()

        samples.forEachIndexed { idx, s ->
            val x = idx * stepX
            val rxY = h - (s.rxBytesPerSec.toFloat() / maxBytes.toFloat()) * (h - 8f)
            val txY = h - (s.txBytesPerSec.toFloat() / maxBytes.toFloat()) * (h - 8f)
            if (idx == 0) {
                rxPath.moveTo(x, rxY)
                txPath.moveTo(x, txY)
            } else {
                rxPath.lineTo(x, rxY)
                txPath.lineTo(x, txY)
            }
        }
        drawPath(rxPath, color = PulseBlue, style = Stroke(width = 4f))
        drawPath(txPath, color = PulseGreen, style = Stroke(width = 3f))
    }
}

@Composable
private fun SpeedTestTab(
    selectedServer: SpeedTestServer,
    onSelectServer: (SpeedTestServer) -> Unit,
    state: SpeedTestState,
    onStart: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val running = state.phase in setOf(SpeedTestPhase.PINGING, SpeedTestPhase.DOWNLOADING, SpeedTestPhase.UPLOADING)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = PulseCard),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, PulseBorder, RoundedCornerShape(14.dp))
                    .clickable(enabled = !running) { menuExpanded = true }
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(selectedServer.name, color = PulseGreen, fontWeight = FontWeight.Bold)
                    Text(selectedServer.location, color = PulseMuted, fontSize = 12.sp)
                }
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                SpeedTestEngine.servers.forEach { server ->
                    DropdownMenuItem(
                        text = { Text("${server.name} (${server.location})") },
                        onClick = {
                            onSelectServer(server)
                            menuExpanded = false
                        }
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .size(200.dp)
                .clip(CircleShape)
                .border(4.dp, if (running) PulseBlue else PulseGreen, CircleShape)
                .background(PulseCard)
                .clickable(enabled = !running) { onStart() },
            contentAlignment = Alignment.Center
        ) {
            if (running) {
                CircularProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier.size(188.dp),
                    color = PulseBlue,
                    strokeWidth = 6.dp
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = when (state.phase) {
                        SpeedTestPhase.IDLE -> "GO"
                        SpeedTestPhase.PINGING -> "PING..."
                        SpeedTestPhase.DOWNLOADING -> "%.1f".format(state.downloadMbps)
                        SpeedTestPhase.UPLOADING -> "%.1f".format(state.uploadMbps)
                        SpeedTestPhase.DONE -> "AGAIN"
                        SpeedTestPhase.ERROR -> "RETRY"
                    },
                    color = if (state.phase == SpeedTestPhase.ERROR) PulseRed else PulseGreen,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold
                )
                if (state.phase == SpeedTestPhase.DOWNLOADING || state.phase == SpeedTestPhase.UPLOADING) {
                    Text("Mbps", color = PulseMuted, fontSize = 13.sp)
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ResultMetricCard(Modifier.weight(0.8f), "Ping", state.pingMs?.let { "$it ms" } ?: "--")
            ResultMetricCard(Modifier.weight(0.8f), "Jitter", state.jitterMs?.let { "$it ms" } ?: "--")
            ResultMetricCard(Modifier.weight(1.2f), "Download", if (state.downloadMbps > 0) "%.2f Mbps".format(state.downloadMbps) else "--", state.downloadHistory, PulseBlue)
            ResultMetricCard(Modifier.weight(1.2f), "Upload", if (state.uploadMbps > 0) "%.2f Mbps".format(state.uploadMbps) else "--", state.uploadHistory, PulseGreen)
        }

        state.errorMessage?.let {
            Text(it, color = PulseRed, fontSize = 12.sp)
        }
    }
}

@Composable
private fun ResultMetricCard(
    modifier: Modifier,
    label: String,
    value: String,
    history: List<Double> = emptyList(),
    sparkColor: Color = PulseGreen
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = PulseCard),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, PulseBorder, RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = PulseMuted, fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
            Text(value, color = PulseText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            if (history.size >= 2) {
                Spacer(Modifier.height(6.dp))
                val maxV = history.maxOrNull()?.coerceAtLeast(0.1) ?: 1.0
                Canvas(modifier = Modifier.fillMaxWidth().height(24.dp)) {
                    val path = Path()
                    val step = size.width / (history.size - 1).coerceAtLeast(1)
                    history.forEachIndexed { i, v ->
                        val x = i * step
                        val y = size.height - ((v / maxV).toFloat() * (size.height - 2f))
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, color = sparkColor, style = Stroke(width = 3f))
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsTab(
    connectionLabel: String,
    isRunning: Boolean,
    history: List<DiagnosticEntry>,
    onRun: () -> Unit,
    onClear: () -> Unit
) {
    val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(PulseCard)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Info, contentDescription = null, tint = PulseMuted)
            Spacer(Modifier.width(10.dp))
            Text(
                "Network diagnostics may use around 2–5 MB data to verify DNS, HTTP reachability, and throughput.",
                color = PulseMuted,
                fontSize = 12.sp
            )
        }

        Box(
            modifier = Modifier
                .size(170.dp)
                .clip(CircleShape)
                .border(3.dp, PulseBlue, CircleShape)
                .background(PulseCard)
                .clickable(enabled = !isRunning) { onRun() },
            contentAlignment = Alignment.Center
        ) {
            if (isRunning) {
                CircularProgressIndicator(color = PulsePurple)
            } else {
                Text("Run Diagnostics", color = PulseText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }

        Text("Current connection: $connectionLabel", color = PulseMuted, fontSize = 13.sp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("History", color = PulseText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            if (history.isNotEmpty()) {
                TextButton(onClick = onClear) { Text("Clear") }
            }
        }

        if (history.isEmpty()) {
            Text("No diagnostics runs yet.", color = PulseMuted, fontSize = 13.sp)
        } else {
            history.forEach { entry ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = PulseCard),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, PulseBorder, RoundedCornerShape(12.dp))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(entry.connectionType, color = PulseBlue, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(fmt.format(Date(entry.timestampMs)), color = PulseMuted, fontSize = 11.sp)
                        }
                        Text(entry.summary, color = PulseText, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = PulseText, fontWeight = FontWeight.Medium, fontSize = 14.sp)
            Text(subtitle, color = PulseMuted, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
