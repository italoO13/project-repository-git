package com.italo.legendatradutor

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Atalho na cortina de configurações rápidas: liga/desliga o botão com um toque. */
class LegendaTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = if (OverlayService.instance != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = "Legenda EN"
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (OverlayService.instance != null) {
            OverlayService.stop(this)
            qsTile?.apply { state = Tile.STATE_INACTIVE; updateTile() }
            return
        }
        val intent = Intent(this, CaptureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
