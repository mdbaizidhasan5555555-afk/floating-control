package com.baizid.floatingcontrol

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Shutter (Quick Settings) tile: toggles the floating icon on/off. */
class FloatingTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (!Settings.canDrawOverlays(this)) {
            // Permission not given yet: open the app so Boss can allow it.
            val intent = Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(
                    PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
                )
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
            return
        }
        if (OverlayService.running) {
            stopService(Intent(this, OverlayService::class.java))
        } else {
            val i = Intent(this, OverlayService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        }
        // State flips in the service; refresh after a short delay.
        qsTile?.let { tile ->
            tile.state = if (OverlayService.running) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            tile.updateTile()
        }
    }

    private fun updateTile() {
        qsTile?.let { tile ->
            tile.state = if (OverlayService.running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            tile.label = "Floating Control"
            tile.icon = Icon.createWithResource(this, R.drawable.ic_tile)
            tile.updateTile()
        }
    }
}
