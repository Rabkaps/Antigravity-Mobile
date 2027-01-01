package com.hambalapps.agymobile.data.engine

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.hambalapps.agymobile.MainActivity
import com.hambalapps.agymobile.QuickActionCollapseActivity

/**
 * Android Quick Settings tile for ARTEMIS Phone Control.
 *
 * - Tap when Accessibility is enabled: toggles the Floating HUD and collapses the shade
 *   cleanly via `QuickActionCollapseActivity` without opening the main app.
 * - Tap when Accessibility is disabled: opens `MainActivity` directly to ARTEMIS setup.
 * - Long-press (`ACTION_QS_TILE_PREFERENCES`): opens ARTEMIS Overlay Controls in `MainActivity`.
 */
class ArtemisQuickSettingsTileService : TileService() {

    override fun onTileAdded() {
        super.onTileAdded()
        syncTileUi()
    }

    override fun onStartListening() {
        super.onStartListening()
        syncTileUi()
    }

    override fun onClick() {
        super.onClick()
        if (!ArtemisAccessibilityService.isConnected.value) {
            val setupIntent = Intent(this, MainActivity::class.java).apply {
                action = MainActivity.ACTION_OPEN_OVERLAY_CONTROLS
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            launchAndCollapse(setupIntent, requestCode = 1001)
            return
        }

        val hudVisible = OverlayControlBus.state.value.visible
        if (hudVisible) {
            OverlayControlBus.hideHud()
            syncTileUi()
        } else {
            OverlayControlBus.showHud(caption = "Ready", expanded = false)
            syncTileUi()
            val collapseIntent = Intent(this, QuickActionCollapseActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            launchAndCollapse(collapseIntent, requestCode = 1002)
        }
    }

    private fun launchAndCollapse(intent: Intent, requestCode: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun syncTileUi() {
        val tile = qsTile ?: return
        val accessibilityEnabled = ArtemisAccessibilityService.isConnected.value
        val hudState = OverlayControlBus.state.value
        tile.state = if (accessibilityEnabled && hudState.visible) {
            Tile.STATE_ACTIVE
        } else {
            Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !accessibilityEnabled -> "Setup needed"
                hudState.visible && hudState.isPausedByUser -> "Paused"
                hudState.visible -> "Active"
                else -> "Ready"
            }
        }
        tile.updateTile()
    }

    companion object {
        fun requestTileSync(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, ArtemisQuickSettingsTileService::class.java)
                )
            }
        }
    }
}
