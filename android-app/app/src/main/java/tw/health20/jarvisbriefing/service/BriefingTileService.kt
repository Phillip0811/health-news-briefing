package tw.health20.jarvisbriefing.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat

/**
 * 下拉控制中心快速設定方塊（Quick Settings Tile）：
 * 使用者無須解鎖或開啟 App，只要從螢幕頂端下滑點擊此方塊，
 * 播報中可一鍵立即停止；待機中可一鍵啟動晨報播報。
 */
class BriefingTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        syncTileState()
    }

    override fun onClick() {
        super.onClick()
        val isPlaying = BriefingPlaybackService.playbackState.value.isPlaying
        if (isPlaying) {
            val stopIntent = Intent(this, BriefingPlaybackService::class.java).apply {
                action = BriefingPlaybackService.ACTION_STOP
            }
            startService(stopIntent)
            updateTileUi(playing = false)
        } else {
            val playIntent = Intent(this, BriefingPlaybackService::class.java).apply {
                action = BriefingPlaybackService.ACTION_PLAY_MORNING
            }
            ContextCompat.startForegroundService(this, playIntent)
            updateTileUi(playing = true)
        }
    }

    private fun syncTileState() {
        val isPlaying = BriefingPlaybackService.playbackState.value.isPlaying
        updateTileUi(playing = isPlaying)
    }

    private fun updateTileUi(playing: Boolean) {
        val tile = qsTile ?: return
        if (playing) {
            tile.state = Tile.STATE_ACTIVE
            tile.label = "停止健人晨報"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = "播報中・點一下停止"
            }
        } else {
            tile.state = Tile.STATE_INACTIVE
            tile.label = "健人晨報"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = "點一下播報"
            }
        }
        tile.updateTile()
    }

    companion object {
        /** 通知系統立即同步更新快速設定方塊狀態 */
        fun requestTileSync(context: Context) {
            runCatching {
                requestListeningState(
                    context,
                    ComponentName(context, BriefingTileService::class.java)
                )
            }
        }
    }
}
