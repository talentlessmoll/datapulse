package com.hexaro.datapulse.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.hexaro.datapulse.data.DataPreferences

class SpeedMeterTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val prefs = DataPreferences(this)
        val current = prefs.getNotificationConfig()
        val nextActive = !(current.stickyEnabled || current.liveSpeedEnabled)
        val updated = current.copy(
            stickyEnabled = nextActive,
            liveSpeedEnabled = nextActive
        )
        prefs.saveNotificationConfig(updated)
        DataMonitorService.sync(this, updated)
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val cfg = DataPreferences(this).getNotificationConfig()
        val active = cfg.stickyEnabled || cfg.liveSpeedEnabled
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (active) "Speed: ON" else "Speed: OFF"
        tile.updateTile()
    }
}
