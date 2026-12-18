package com.hexaro.datapulse.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class DataPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("datapulse_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun getPlanConfig(): DataPlanConfig {
        val raw = prefs.getString(KEY_PLAN, null) ?: return DataPlanConfig()
        return runCatching { json.decodeFromString<DataPlanConfig>(raw) }.getOrDefault(DataPlanConfig())
    }

    fun savePlanConfig(config: DataPlanConfig) {
        prefs.edit().putString(KEY_PLAN, json.encodeToString(config)).apply()
    }

    fun getNotificationConfig(): NotificationConfig {
        val raw = prefs.getString(KEY_NOTIFICATION, null) ?: return NotificationConfig()
        return runCatching { json.decodeFromString<NotificationConfig>(raw) }.getOrDefault(NotificationConfig())
    }

    fun saveNotificationConfig(config: NotificationConfig) {
        prefs.edit().putString(KEY_NOTIFICATION, json.encodeToString(config)).apply()
    }

    fun getWidgetConfig(): WidgetConfig {
        val raw = prefs.getString(KEY_WIDGET, null) ?: return WidgetConfig()
        return runCatching { json.decodeFromString<WidgetConfig>(raw) }.getOrDefault(WidgetConfig())
    }

    fun saveWidgetConfig(config: WidgetConfig) {
        prefs.edit().putString(KEY_WIDGET, json.encodeToString(config)).apply()
    }

    fun getDiagnosticsHistory(): List<DiagnosticEntry> {
        val raw = prefs.getString(KEY_DIAGNOSTICS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<DiagnosticEntry>>(raw) }.getOrDefault(emptyList())
    }

    fun addDiagnosticEntry(entry: DiagnosticEntry) {
        val updated = (listOf(entry) + getDiagnosticsHistory()).take(25)
        prefs.edit().putString(KEY_DIAGNOSTICS, json.encodeToString(updated)).apply()
    }

    fun clearDiagnosticsHistory() {
        prefs.edit().remove(KEY_DIAGNOSTICS).apply()
    }

    fun getLastWarningDate(): String? = prefs.getString(KEY_LAST_WARNING_DATE, null)

    fun setLastWarningDate(dateKey: String) {
        prefs.edit().putString(KEY_LAST_WARNING_DATE, dateKey).apply()
    }

    companion object {
        private const val KEY_PLAN = "plan_config"
        private const val KEY_NOTIFICATION = "notification_config"
        private const val KEY_WIDGET = "widget_config"
        private const val KEY_DIAGNOSTICS = "diagnostics_history"
        private const val KEY_LAST_WARNING_DATE = "last_warning_date"
    }
}
