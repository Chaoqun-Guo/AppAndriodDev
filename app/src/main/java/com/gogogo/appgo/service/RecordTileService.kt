package com.gogogo.appgo.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.gogogo.appgo.MainActivity

/**
 * Android Quick Settings pull-down tile for instant outdoor track recording control.
 * - When recording is active: tap immediately stops the foreground recording service.
 * - When idle: tap opens AppGo so the user can start with their chosen preset & permissions.
 */
class RecordTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTileUi()
    }

    override fun onClick() {
        super.onClick()
        val session = GpsRecordingSession.state.value
        if (session.isRunning) {
            GpsRecordingService.stop(this)
            refreshTileUi()
        } else {
            val openIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pending = PendingIntent.getActivity(
                    this,
                    401,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                startActivityAndCollapse(pending)
            } else {
                @Suppress("DEPRECATION")
                @SuppressLint("StartActivityAndCollapseDeprecated")
                startActivityAndCollapse(openIntent)
            }
        }
    }

    private fun refreshTileUi() {
        val tile = qsTile ?: return
        val session = GpsRecordingSession.state.value
        if (session.isRunning) {
            tile.state = Tile.STATE_ACTIVE
            tile.label = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(
                this,
                com.gogogo.appgo.R.string.tile_status_recording,
                session.pointCount,
            )
            tile.subtitle = session.fileName?.removeSuffix(".gpx")
                ?: com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(this, com.gogogo.appgo.R.string.tile_tap_stop)
        } else {
            tile.state = Tile.STATE_INACTIVE
            tile.label = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(
                this,
                com.gogogo.appgo.R.string.qs_tile_record_label,
            )
            tile.subtitle = com.gogogo.appgo.ui.theme.AppLanguageHelper.localizedString(
                this,
                com.gogogo.appgo.R.string.tile_tap_open,
            )
        }
        tile.updateTile()
    }

    companion object {
        fun requestRefresh(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, RecordTileService::class.java),
                )
            }
        }
    }
}
