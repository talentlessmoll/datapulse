package com.hexaro.datapulse

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hexaro.datapulse.service.DataMonitorService
import com.hexaro.datapulse.ui.MainViewModel
import com.hexaro.datapulse.ui.screens.AppUsageScreen
import com.hexaro.datapulse.ui.screens.HomeScreen
import com.hexaro.datapulse.ui.screens.SetupScreen
import com.hexaro.datapulse.ui.screens.SpeedDiagnosticsScreen
import com.hexaro.datapulse.ui.theme.DataPulseTheme
import com.hexaro.datapulse.ui.theme.PulseBg
import com.hexaro.datapulse.ui.theme.PulseSurface
import com.hexaro.datapulse.ui.theme.PulseText
import com.hexaro.datapulse.widget.DataPulseWidgetProvider

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        DataMonitorService.sync(this, vm.notifConfig.value)

        setContent {
            DataPulseTheme {
                var currentTab by rememberSaveable { mutableIntStateOf(0) }

                val hasUsageAccess by vm.hasUsageAccess.collectAsStateWithLifecycle()
                val overview by vm.overview.collectAsStateWithLifecycle()
                val deviceMonthly by vm.deviceMonthly.collectAsStateWithLifecycle()
                val deviceWeekly by vm.deviceWeekly.collectAsStateWithLifecycle()
                val timeframe by vm.selectedTimeframe.collectAsStateWithLifecycle()
                val recentWindow by vm.selectedRecentWindow.collectAsStateWithLifecycle()
                val trackingSinceMs by vm.trackingSinceMs.collectAsStateWithLifecycle()
                val appUsage by vm.appUsage.collectAsStateWithLifecycle()
                val isLoadingUsage by vm.isLoadingUsage.collectAsStateWithLifecycle()
                val planConfig by vm.planConfig.collectAsStateWithLifecycle()
                val notifConfig by vm.notifConfig.collectAsStateWithLifecycle()
                val widgetConfig by vm.widgetConfig.collectAsStateWithLifecycle()
                val samples by vm.speedTracker.samples.collectAsStateWithLifecycle()
                val latestSample by vm.speedTracker.latest.collectAsStateWithLifecycle()
                val selectedServer by vm.selectedServer.collectAsStateWithLifecycle()
                val speedTestState by vm.speedTestState.collectAsStateWithLifecycle()
                val isRunningDiag by vm.isRunningDiagnostics.collectAsStateWithLifecycle()
                val diagHistory by vm.diagnosticsHistory.collectAsStateWithLifecycle()
                val installedApps by vm.installedApps.collectAsStateWithLifecycle()

                val titles = listOf("DataPulse", "App Usage", "Speed & Diagnostics", "Setup")

                Scaffold(
                    containerColor = PulseBg,
                    topBar = {
                        TopAppBar(
                            title = { Text(titles[currentTab], fontWeight = FontWeight.Bold, color = PulseText) },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = PulseSurface)
                        )
                    },
                    bottomBar = {
                        NavigationBar(containerColor = PulseSurface) {
                            NavigationBarItem(
                                selected = currentTab == 0,
                                onClick = { currentTab = 0 },
                                icon = { Icon(Icons.Default.Home, contentDescription = null) },
                                label = { Text("Home") }
                            )
                            NavigationBarItem(
                                selected = currentTab == 1,
                                onClick = { currentTab = 1 },
                                icon = { Icon(Icons.Default.Apps, contentDescription = null) },
                                label = { Text("App usage") }
                            )
                            NavigationBarItem(
                                selected = currentTab == 2,
                                onClick = { currentTab = 2 },
                                icon = { Icon(Icons.Default.Speed, contentDescription = null) },
                                label = { Text("Speed") }
                            )
                            NavigationBarItem(
                                selected = currentTab == 3,
                                onClick = { currentTab = 3 },
                                icon = { Icon(Icons.Default.Build, contentDescription = null) },
                                label = { Text("Setup") }
                            )
                        }
                    }
                ) { padding ->
                    Box(modifier = Modifier.padding(padding)) {
                        when (currentTab) {
                            0 -> HomeScreen(
                                hasUsageAccess = hasUsageAccess,
                                overview = overview,
                                deviceMonthly = deviceMonthly,
                                deviceWeekly = deviceWeekly,
                                planConfig = planConfig,
                                onRefresh = { vm.refreshAll() },
                                onOpenSetup = { currentTab = 3 }
                            )
                            1 -> AppUsageScreen(
                                selectedTimeframe = timeframe,
                                selectedRecentWindow = recentWindow,
                                trackingSinceMs = trackingSinceMs,
                                onSelectTimeframe = { vm.selectTimeframe(it) },
                                onSelectRecentWindow = { vm.selectRecentWindow(it) },
                                items = appUsage,
                                isLoading = isLoadingUsage
                            )
                            2 -> SpeedDiagnosticsScreen(
                                samples = samples,
                                latestSample = latestSample,
                                notifConfig = notifConfig,
                                onUpdateNotif = { vm.updateNotificationConfig(it) },
                                selectedServer = selectedServer,
                                onSelectServer = { vm.selectSpeedTestServer(it) },
                                speedTestState = speedTestState,
                                onStartSpeedTest = { vm.startSpeedTest() },
                                connectionLabel = vm.activeConnectionLabel(),
                                isRunningDiagnostics = isRunningDiag,
                                diagnosticsHistory = diagHistory,
                                onRunDiagnostics = { vm.runDiagnostics() },
                                onClearDiagnostics = { vm.clearDiagnosticsHistory() }
                            )
                            3 -> SetupScreen(
                                planConfig = planConfig,
                                notifConfig = notifConfig,
                                widgetConfig = widgetConfig,
                                installedApps = installedApps,
                                onUpdatePlan = { vm.updatePlanConfig(it) },
                                onUpdateNotif = { vm.updateNotificationConfig(it) },
                                onUpdateWidget = { vm.updateWidgetConfig(it) },
                                onLoadInstalledApps = { vm.loadInstalledAppsIfNeeded() },
                                onRefreshWidget = { DataPulseWidgetProvider.requestUpdate(this@MainActivity) }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshAll()
    }
}
