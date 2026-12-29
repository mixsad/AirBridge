package com.airbridge.relay.quick

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.airbridge.relay.i18n.AppLanguage

/** 快捷设置磁贴公共逻辑：监听磁贴与暂停/接收磁贴共用。 */
@RequiresApi(Build.VERSION_CODES.N)
abstract class BaseRelayTileService : TileService() {

    protected abstract val kind: QuickTileKind

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val action = QuickControlCenter.tilePresentation(kind, QuickControlCenter.snapshot()).clickAction
        when {
            action == QuickAction.OPEN_APP -> launchFromTile(QuickControlCenter.openAppIntent(this))
            QuickControlCenter.needsActivityForAction(action) -> launchFromTile(QuickControlCenter.controlIntent(this, action))
            else -> {
                QuickControlCenter.perform(this, action)
                refreshTile()
            }
        }
    }

    private fun launchFromTile(intent: Intent) {
        if (isLocked) {
            unlockAndRun { doLaunchFromTile(intent) }
        } else {
            doLaunchFromTile(intent)
        }
    }

    private fun doLaunchFromTile(intent: Intent) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pi = PendingIntent.getActivity(
                    this,
                    300 + kind.ordinal,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pi)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        } catch (_: Throwable) {
            // 个别 ROM / 锁屏状态不允许从磁贴拉起页面时，退化为直接执行（能执行多少算多少，不崩溃）
            QuickAction.fromWire(intent.action)?.let { QuickControlCenter.perform(this, it) }
            refreshTile()
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val p = QuickControlCenter.tilePresentation(kind, QuickControlCenter.snapshot())
        tile.label = AppLanguage.translate(p.label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = AppLanguage.translate(p.subtitle)
        tile.icon = Icon.createWithResource(this, p.iconRes)
        tile.state = if (p.active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}

@RequiresApi(Build.VERSION_CODES.N)
class RelayListeningTileService : BaseRelayTileService() {
    override val kind: QuickTileKind = QuickTileKind.LISTENING
}

@RequiresApi(Build.VERSION_CODES.N)
class RelayPauseTileService : BaseRelayTileService() {
    override val kind: QuickTileKind = QuickTileKind.ACTIVE
}

@RequiresApi(Build.VERSION_CODES.N)
object TileSupport {
    fun refreshTiles(context: android.content.Context) {
        runCatching {
            TileService.requestListeningState(
                context,
                ComponentName(context, RelayListeningTileService::class.java)
            )
        }
        runCatching {
            TileService.requestListeningState(
                context,
                ComponentName(context, RelayPauseTileService::class.java)
            )
        }
    }
}
