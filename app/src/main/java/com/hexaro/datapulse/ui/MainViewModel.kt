package com.hexaro.datapulse.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hexaro.datapulse.data.AppUsageItem
import com.hexaro.datapulse.data.DataPlanConfig
import com.hexaro.datapulse.data.DataPreferences
import com.hexaro.datapulse.data.DiagnosticEntry
import com.hexaro.datapulse.data.NetworkOverview
import com.hexaro.datapulse.data.NetworkStatsRepository
import com.hexaro.datapulse.data.NotificationConfig
import com.hexaro.datapulse.data.PeriodDeviceUsage
import com.hexaro.datapulse.data.RecentUsageTracker
import com.hexaro.datapulse.data.RecentWindow
import com.hexaro.datapulse.data.SpeedTestEngine
import com.hexaro.datapulse.data.SpeedTestServer
import com.hexaro.datapulse.data.SpeedTestState
import com.hexaro.datapulse.data.SpeedTracker
import com.hexaro.datapulse.data.Timeframe
import com.hexaro.datapulse.data.WidgetConfig
import com.hexaro.datapulse.service.DataMonitorService
import com.hexaro.datapulse.widget.DataPulseWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val ctx = application.applicationContext
    private val prefs = DataPreferences(ctx)
    private val repo = NetworkStatsRepository(ctx)
    val speedTracker = SpeedTracker()

    private val _hasUsageAccess = MutableStateFlow(repo.hasUsageAccess())
    val hasUsageAccess: StateFlow<Boolean> = _hasUsageAccess.asStateFlow()

    private val _overview = MutableStateFlow(NetworkOverview())
    val overview: StateFlow<NetworkOverview> = _overview.asStateFlow()

    private val _deviceMonthly = MutableStateFlow<List<PeriodDeviceUsage>>(emptyList())
    val deviceMonthly: StateFlow<List<PeriodDeviceUsage>> = _deviceMonthly.asStateFlow()

    private val _deviceWeekly = MutableStateFlow<List<PeriodDeviceUsage>>(emptyList())
    val deviceWeekly: StateFlow<List<PeriodDeviceUsage>> = _deviceWeekly.asStateFlow()

    private val _selectedTimeframe = MutableStateFlow(Timeframe.TODAY)
    val selectedTimeframe: StateFlow<Timeframe> = _selectedTimeframe.asStateFlow()

    private val _selectedRecentWindow = MutableStateFlow<RecentWindow?>(null)
    val selectedRecentWindow: StateFlow<RecentWindow?> = _selectedRecentWindow.asStateFlow()

    private val _trackingSinceMs = MutableStateFlow(RecentUsageTracker.getStartedAtMs())
    val trackingSinceMs: StateFlow<Long> = _trackingSinceMs.asStateFlow()

    private val _appUsage = MutableStateFlow<List<AppUsageItem>>(emptyList())
    val appUsage: StateFlow<List<AppUsageItem>> = _appUsage.asStateFlow()

    private val _isLoadingUsage = MutableStateFlow(false)
    val isLoadingUsage: StateFlow<Boolean> = _isLoadingUsage.asStateFlow()

    private val _planConfig = MutableStateFlow(prefs.getPlanConfig())
    val planConfig: StateFlow<DataPlanConfig> = _planConfig.asStateFlow()

    private val _notifConfig = MutableStateFlow(prefs.getNotificationConfig())
    val notifConfig: StateFlow<NotificationConfig> = _notifConfig.asStateFlow()

    private val _widgetConfig = MutableStateFlow(prefs.getWidgetConfig())
    val widgetConfig: StateFlow<WidgetConfig> = _widgetConfig.asStateFlow()

    private val _selectedServer = MutableStateFlow(SpeedTestEngine.servers.first())
    val selectedServer: StateFlow<SpeedTestServer> = _selectedServer.asStateFlow()

    private val _speedTestState = MutableStateFlow(SpeedTestState())
    val speedTestState: StateFlow<SpeedTestState> = _speedTestState.asStateFlow()

    private val _isRunningDiagnostics = MutableStateFlow(false)
    val isRunningDiagnostics: StateFlow<Boolean> = _isRunningDiagnostics.asStateFlow()

    private val _diagnosticsHistory = MutableStateFlow(prefs.getDiagnosticsHistory())
    val diagnosticsHistory: StateFlow<List<DiagnosticEntry>> = _diagnosticsHistory.asStateFlow()

    private val _installedApps = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val installedApps: StateFlow<List<Pair<String, String>>> = _installedApps.asStateFlow()

    init {
        speedTracker.start(viewModelScope)
        startRecentSampler()
        refreshAll()
    }

    private fun startRecentSampler() {
        viewModelScope.launch {
            while (isActive) {
                withContext(Dispatchers.IO) {
                    RecentUsageTracker.sampleIfNeeded(ctx)
                }
                _trackingSinceMs.value = RecentUsageTracker.getStartedAtMs()
                _selectedRecentWindow.value?.let { rw ->
                    _appUsage.value = repo.loadRecentAppUsage(rw.minutes, _planConfig.value)
                }
                delay(5_000L)
            }
        }
    }

    fun refreshAll() {
        _hasUsageAccess.value = repo.hasUsageAccess()
        viewModelScope.launch {
            _overview.value = repo.loadOverview(_planConfig.value)
            _deviceMonthly.value = repo.loadDeviceMonthlyUsage()
            _deviceWeekly.value = repo.loadDeviceWeeklyUsage()
        }
        val rw = _selectedRecentWindow.value
        if (rw != null) {
            loadRecentUsage(rw)
        } else {
            loadAppUsage(_selectedTimeframe.value)
        }
    }

    fun selectTimeframe(timeframe: Timeframe) {
        _selectedRecentWindow.value = null
        _selectedTimeframe.value = timeframe
        loadAppUsage(timeframe)
    }

    fun selectRecentWindow(window: RecentWindow) {
        _selectedTimeframe.value = Timeframe.TODAY
        _selectedRecentWindow.value = window
        loadRecentUsage(window)
    }

    private fun loadAppUsage(timeframe: Timeframe) {
        viewModelScope.launch {
            _isLoadingUsage.value = true
            _appUsage.value = repo.loadAppUsage(timeframe, _planConfig.value)
            _isLoadingUsage.value = false
        }
    }

    private fun loadRecentUsage(window: RecentWindow) {
        viewModelScope.launch {
            _isLoadingUsage.value = true
            _appUsage.value = repo.loadRecentAppUsage(window.minutes, _planConfig.value)
            _trackingSinceMs.value = RecentUsageTracker.getStartedAtMs()
            _isLoadingUsage.value = false
        }
    }

    fun updatePlanConfig(transform: (DataPlanConfig) -> DataPlanConfig) {
        val updated = transform(_planConfig.value)
        _planConfig.value = updated
        prefs.savePlanConfig(updated)
        refreshAll()
        DataPulseWidgetProvider.requestUpdate(ctx)
    }

    fun updateNotificationConfig(transform: (NotificationConfig) -> NotificationConfig) {
        val updated = transform(_notifConfig.value)
        _notifConfig.value = updated
        prefs.saveNotificationConfig(updated)
        DataMonitorService.sync(ctx, updated)
    }

    fun updateWidgetConfig(transform: (WidgetConfig) -> WidgetConfig) {
        val updated = transform(_widgetConfig.value)
        _widgetConfig.value = updated
        prefs.saveWidgetConfig(updated)
        DataPulseWidgetProvider.requestUpdate(ctx)
    }

    fun loadInstalledAppsIfNeeded() {
        if (_installedApps.value.isNotEmpty()) return
        viewModelScope.launch {
            _installedApps.value = repo.listInstalledPackages()
        }
    }

    fun selectSpeedTestServer(server: SpeedTestServer) {
        _selectedServer.value = server
    }

    fun startSpeedTest() {
        viewModelScope.launch {
            SpeedTestEngine.runSpeedTest(_selectedServer.value) { state ->
                _speedTestState.value = state
            }
        }
    }

    fun runDiagnostics() {
        if (_isRunningDiagnostics.value) return
        viewModelScope.launch {
            _isRunningDiagnostics.value = true
            val entry = SpeedTestEngine.runDiagnostics(repo.activeConnectionLabel())
            prefs.addDiagnosticEntry(entry)
            _diagnosticsHistory.value = prefs.getDiagnosticsHistory()
            _isRunningDiagnostics.value = false
        }
    }

    fun clearDiagnosticsHistory() {
        prefs.clearDiagnosticsHistory()
        _diagnosticsHistory.value = emptyList()
    }

    fun activeConnectionLabel(): String = repo.activeConnectionLabel()

    override fun onCleared() {
        speedTracker.stop()
        super.onCleared()
    }
}
