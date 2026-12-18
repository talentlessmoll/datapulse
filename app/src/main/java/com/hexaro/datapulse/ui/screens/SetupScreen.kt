package com.hexaro.datapulse.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hexaro.datapulse.data.DataPlanConfig
import com.hexaro.datapulse.data.NotificationConfig
import com.hexaro.datapulse.data.NotificationIconStyle
import com.hexaro.datapulse.data.NotificationLayoutStyle
import com.hexaro.datapulse.data.PlanPeriod
import com.hexaro.datapulse.data.WidgetConfig
import com.hexaro.datapulse.ui.theme.PulseBorder
import com.hexaro.datapulse.ui.theme.PulseCard
import com.hexaro.datapulse.ui.theme.PulseMuted
import com.hexaro.datapulse.ui.theme.PulsePurple
import com.hexaro.datapulse.ui.theme.PulseText
import java.util.Locale

@Composable
fun SetupScreen(
    planConfig: DataPlanConfig,
    notifConfig: NotificationConfig,
    widgetConfig: WidgetConfig,
    installedApps: List<Pair<String, String>>,
    onUpdatePlan: ((DataPlanConfig) -> DataPlanConfig) -> Unit,
    onUpdateNotif: ((NotificationConfig) -> NotificationConfig) -> Unit,
    onUpdateWidget: ((WidgetConfig) -> WidgetConfig) -> Unit,
    onLoadInstalledApps: () -> Unit,
    onRefreshWidget: () -> Unit
) {
    var showPlanDialog by remember { mutableStateOf(false) }
    var showExcludeDialog by remember { mutableStateOf(false) }
    var showIconPicker by remember { mutableStateOf(false) }
    var showLayoutPicker by remember { mutableStateOf(false) }
    var showThresholdDialog by remember { mutableStateOf(false) }
    var showWidgetIntervalPicker by remember { mutableStateOf(false) }
    var showNotifIntervalPicker by remember { mutableStateOf(false) }
    var showResetTimePicker by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isIgnoringBatteryOpt by remember {
        mutableStateOf(
            (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
                .isIgnoringBatteryOptimizations(context.packageName)
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isIgnoringBatteryOpt = (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
                    .isIgnoringBatteryOptimizations(context.packageName)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SectionCard(title = "Widget") {
            ActionRow(
                title = "Widget refresh interval",
                subtitle = "${widgetConfig.refreshMinutes} minute(s)",
                onClick = { showWidgetIntervalPicker = true }
            )
            SettingSwitchRow(
                title = "Show info about remaining data",
                subtitle = "Display plan balance inside home widget",
                checked = widgetConfig.showRemainingData,
                onCheckedChange = { v -> onUpdateWidget { it.copy(showRemainingData = v) } }
            )
            SettingSwitchRow(
                title = "Show Wi-Fi usage",
                subtitle = "Include Wi-Fi section inside home widget",
                checked = widgetConfig.showWifiUsage,
                onCheckedChange = { v -> onUpdateWidget { it.copy(showWifiUsage = v) } }
            )
            ActionRow(
                title = "Refresh widget",
                subtitle = "Force update home-screen widget now",
                onClick = onRefreshWidget
            )
        }

        SectionCard(title = "Notification") {
            ActionRow(
                title = "Refresh interval for notifications",
                subtitle = if (notifConfig.refreshSeconds >= 60) "${notifConfig.refreshSeconds / 60} minute(s)" else "${notifConfig.refreshSeconds} seconds",
                onClick = { showNotifIntervalPicker = true }
            )
            SettingSwitchRow(
                title = "Set up notifications",
                subtitle = "Keep live monitor notification active",
                checked = notifConfig.stickyEnabled,
                onCheckedChange = { v -> onUpdateNotif { it.copy(stickyEnabled = v) } }
            )
            SettingSwitchRow(
                title = "Live network speed",
                subtitle = "Show real-time download & upload speed",
                checked = notifConfig.liveSpeedEnabled,
                onCheckedChange = { v -> onUpdateNotif { it.copy(liveSpeedEnabled = v) } }
            )
            SettingSwitchRow(
                title = "Speed in bits (kbps, Mbps)",
                subtitle = "Off shows bytes per second (KBps, MBps)",
                checked = notifConfig.speedInBits,
                onCheckedChange = { v -> onUpdateNotif { it.copy(speedInBits = v) } }
            )
            SettingSwitchRow(
                title = "Show mobile-data usage",
                subtitle = "Include today's cellular usage in notification",
                checked = notifConfig.showMobile,
                onCheckedChange = { v -> onUpdateNotif { it.copy(showMobile = v) } }
            )
            SettingSwitchRow(
                title = "Show Wi-Fi usage",
                subtitle = "Include today's Wi-Fi usage in notification",
                checked = notifConfig.showWifi,
                onCheckedChange = { v -> onUpdateNotif { it.copy(showWifi = v) } }
            )
            SettingSwitchRow(
                title = "Always show total",
                subtitle = "Always show total data used irrespective of toggles",
                checked = notifConfig.alwaysShowTotal,
                onCheckedChange = { v -> onUpdateNotif { it.copy(alwaysShowTotal = v) } }
            )
            SettingSwitchRow(
                title = "Auto hide network speed",
                subtitle = "Hide speed line when network is disconnected",
                checked = notifConfig.autoHideSpeedWhenDisconnected,
                onCheckedChange = { v -> onUpdateNotif { it.copy(autoHideSpeedWhenDisconnected = v) } }
            )
            SettingSwitchRow(
                title = "Combine notifications",
                subtitle = "Combine Data monitor and Network speed into one",
                checked = notifConfig.combineNotifications,
                onCheckedChange = { v -> onUpdateNotif { it.copy(combineNotifications = v) } }
            )
            ActionRow(
                title = "Combined notification icon",
                subtitle = notifConfig.iconStyle.label,
                onClick = { showIconPicker = true }
            )
            ActionRow(
                title = "Notification layout style",
                subtitle = "${notifConfig.layoutStyle.label} — ${notifConfig.layoutStyle.description}",
                onClick = { showLayoutPicker = true }
            )
            SettingSwitchRow(
                title = "Enable notification on lock screen",
                subtitle = "Show usage & speed on lock screen",
                checked = notifConfig.showOnLockScreen,
                onCheckedChange = { v -> onUpdateNotif { it.copy(showOnLockScreen = v) } }
            )
            ActionRow(
                title = "Keep running in background",
                subtitle = if (isIgnoringBatteryOpt) {
                    "Unrestricted battery usage enabled"
                } else {
                    "Tap to disable battery optimization so notification stays active"
                },
                onClick = {
                    val pmIntent = Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:${context.packageName}")
                    )
                    runCatching { context.startActivity(pmIntent) }
                        .onFailure {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        }
                }
            )
        }

        SectionCard(title = "Monitor data usage & Plan") {
            ActionRow(
                title = "Add data plan",
                subtitle = if (planConfig.enabled) {
                    "${planConfig.period.label} • ${planConfig.totalMb} MB"
                } else {
                    "Not configured"
                },
                onClick = { showPlanDialog = true }
            )
            ActionRow(
                title = "Reset usage time for data",
                subtitle = String.format(Locale.US, "%02d:%02d", planConfig.resetHour, planConfig.resetMinute),
                onClick = { showResetTimePicker = true }
            )
            SettingSwitchRow(
                title = "Data usage alert",
                subtitle = "Notify when the data threshold is reached",
                checked = planConfig.alertEnabled,
                onCheckedChange = { v -> onUpdatePlan { it.copy(alertEnabled = v) } }
            )
            ActionRow(
                title = "Data warning trigger level",
                subtitle = "When ${planConfig.warningPercent}% of the data is used",
                onClick = { showThresholdDialog = true }
            )
            SettingSwitchRow(
                title = "Smart Data Allocation",
                subtitle = "Smartly allocate your monthly data using daily quotas",
                checked = planConfig.smartAllocationEnabled,
                onCheckedChange = { v -> onUpdatePlan { it.copy(smartAllocationEnabled = v) } }
            )
            ActionRow(
                title = "Exclude apps",
                subtitle = "${planConfig.excludedPackages.size} app(s) excluded from totals",
                onClick = {
                    onLoadInstalledApps()
                    showExcludeDialog = true
                }
            )
        }
    }

    if (showPlanDialog) {
        PlanConfigDialog(
            current = planConfig,
            onDismiss = { showPlanDialog = false },
            onSave = { updated ->
                onUpdatePlan { updated }
                showPlanDialog = false
            }
        )
    }

    if (showThresholdDialog) {
        var sliderVal by remember { mutableIntStateOf(planConfig.warningPercent) }
        AlertDialog(
            onDismissRequest = { showThresholdDialog = false },
            title = { Text("Warning Trigger Level") },
            text = {
                Column {
                    Text("Trigger alert at $sliderVal% usage")
                    Slider(
                        value = sliderVal.toFloat(),
                        onValueChange = { sliderVal = it.toInt() },
                        valueRange = 50f..100f
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdatePlan { it.copy(warningPercent = sliderVal) }
                    showThresholdDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showThresholdDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showIconPicker) {
        AlertDialog(
            onDismissRequest = { showIconPicker = false },
            title = { Text("Notification Icon Style") },
            text = {
                Column {
                    NotificationIconStyle.entries.forEach { style ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateNotif { it.copy(iconStyle = style) }
                                    showIconPicker = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = notifConfig.iconStyle == style,
                                onClick = {
                                    onUpdateNotif { it.copy(iconStyle = style) }
                                    showIconPicker = false
                                }
                            )
                            Text(style.label)
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }

    if (showWidgetIntervalPicker) {
        val options = listOf(1 to "1 minute", 5 to "5 minutes", 15 to "15 minutes", 30 to "30 minutes")
        SingleChoiceDialog(
            title = "Widget Refresh Interval",
            options = options,
            selected = widgetConfig.refreshMinutes,
            onSelect = { mins ->
                onUpdateWidget { it.copy(refreshMinutes = mins) }
                showWidgetIntervalPicker = false
            },
            onDismiss = { showWidgetIntervalPicker = false }
        )
    }

    if (showNotifIntervalPicker) {
        val options = listOf(10 to "10 seconds", 30 to "30 seconds", 60 to "1 minute", 300 to "5 minutes")
        SingleChoiceDialog(
            title = "Notification Refresh Interval",
            options = options,
            selected = notifConfig.refreshSeconds,
            onSelect = { secs ->
                onUpdateNotif { it.copy(refreshSeconds = secs) }
                showNotifIntervalPicker = false
            },
            onDismiss = { showNotifIntervalPicker = false }
        )
    }

    if (showResetTimePicker) {
        var hourText by remember { mutableStateOf(planConfig.resetHour.toString()) }
        var minute by remember { mutableIntStateOf(planConfig.resetMinute) }
        AlertDialog(
            onDismissRequest = { showResetTimePicker = false },
            title = { Text("Daily Reset Time") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = hourText,
                        onValueChange = { hourText = it.filter { c -> c.isDigit() } },
                        label = { Text("Hour (0–23)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    Text("Minute", fontSize = 13.sp, color = PulseMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 15, 30, 45).forEach { m ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { minute = m }
                            ) {
                                RadioButton(selected = minute == m, onClick = { minute = m })
                                Text(String.format(Locale.US, "%02d", m))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val h = hourText.toIntOrNull()?.coerceIn(0, 23) ?: 0
                    onUpdatePlan { it.copy(resetHour = h, resetMinute = minute) }
                    showResetTimePicker = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showResetTimePicker = false }) { Text("Cancel") }
            }
        )
    }

    if (showLayoutPicker) {
        AlertDialog(
            onDismissRequest = { showLayoutPicker = false },
            title = { Text("Notification Layout Style") },
            text = {
                Column {
                    NotificationLayoutStyle.entries.forEach { style ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateNotif { it.copy(layoutStyle = style) }
                                    showLayoutPicker = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = notifConfig.layoutStyle == style,
                                onClick = {
                                    onUpdateNotif { it.copy(layoutStyle = style) }
                                    showLayoutPicker = false
                                }
                            )
                            Column {
                                Text(style.label, fontWeight = FontWeight.Medium)
                                Text(style.description, fontSize = 12.sp, color = PulseMuted)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showLayoutPicker = false }) { Text("Cancel") }
            }
        )
    }

    if (showExcludeDialog) {
        ExcludeAppsDialog(
            apps = installedApps,
            excluded = planConfig.excludedPackages,
            onDismiss = { showExcludeDialog = false },
            onSave = { nextSet ->
                onUpdatePlan { it.copy(excludedPackages = nextSet) }
                showExcludeDialog = false
            }
        )
    }
}

@Composable
private fun <T> SingleChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(value) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = value == selected, onClick = { onSelect(value) })
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = PulseCard),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, PulseBorder, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, color = PulsePurple, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            content()
        }
    }
}

@Composable
private fun ActionRow(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        Text(title, color = PulseText, fontWeight = FontWeight.Medium, fontSize = 14.sp)
        Text(subtitle, color = PulseMuted, fontSize = 12.sp)
    }
}

@Composable
private fun PlanConfigDialog(
    current: DataPlanConfig,
    onDismiss: () -> Unit,
    onSave: (DataPlanConfig) -> Unit
) {
    var enabled by remember { mutableStateOf(true) }
    var mbText by remember { mutableStateOf(current.totalMb.toString()) }
    var period by remember { mutableStateOf(current.period) }
    var resetHourText by remember { mutableStateOf(current.resetHour.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure Data Plan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingSwitchRow(
                    title = "Enable plan tracking",
                    subtitle = "Track remaining quota on Home & Widget",
                    checked = enabled,
                    onCheckedChange = { enabled = it }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlanPeriod.entries.forEach { p ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { period = p }
                        ) {
                            RadioButton(selected = period == p, onClick = { period = p })
                            Text(p.label)
                        }
                    }
                }
                OutlinedTextField(
                    value = mbText,
                    onValueChange = { mbText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Quota (MB, e.g. 2048 = 2 GB)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                OutlinedTextField(
                    value = resetHourText,
                    onValueChange = { resetHourText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Reset Hour (0-23)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val mb = mbText.toLongOrNull()?.coerceAtLeast(1L) ?: 2048L
                val hour = resetHourText.toIntOrNull()?.coerceIn(0, 23) ?: 0
                onSave(current.copy(enabled = enabled, totalMb = mb, period = period, resetHour = hour))
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ExcludeAppsDialog(
    apps: List<Pair<String, String>>,
    excluded: Set<String>,
    onDismiss: () -> Unit,
    onSave: (Set<String>) -> Unit
) {
    var selected by remember { mutableStateOf(excluded) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter {
            it.second.contains(query, ignoreCase = true) || it.first.contains(query, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Exclude Apps") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search apps...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(filtered, key = { it.first }) { (pkg, name) ->
                        val isChecked = pkg in selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (isChecked) selected - pkg else selected + pkg
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    selected = if (checked) selected + pkg else selected - pkg
                                }
                            )
                            Column {
                                Text(name, fontSize = 14.sp)
                                Text(pkg, fontSize = 11.sp, color = PulseMuted)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(selected) }) { Text("Apply (${selected.size})") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
