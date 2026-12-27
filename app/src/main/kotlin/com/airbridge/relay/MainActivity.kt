package com.airbridge.relay

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import com.airbridge.relay.classic.AirBridgeTheme as ClassicTheme
import com.airbridge.relay.classic.MainScreen as ClassicScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.i18n.AppLanguage
import com.airbridge.relay.service.RelayService
import com.airbridge.relay.transfer.TransferLink
import com.airbridge.relay.ui.AirBridgeTheme
import com.airbridge.relay.ui.MainScreen
import com.airbridge.relay.ui.ProvideSmoothBringIntoView
import com.airbridge.relay.util.Notify
import com.airbridge.relay.util.Recents

class MainActivity : ComponentActivity() {

    /** 点接收端通知进来时要打开的消息 id；Compose 消费后清空。 */
    private val focusReceivedId = mutableStateOf<Long?>(null)

    /** 通过 airbridge://transfer 深链进来时要连接的局域网传输；Compose 消费后清空。 */
    private val focusTransferLink = mutableStateOf<TransferLink?>(null)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        focusReceivedId.value = consumeReceivedId(intent)
        focusTransferLink.value = consumeTransferLink(intent)
        enableEdgeToEdge()
        applyHighRefreshRate()
        // 从前台启动服务，符合 Android 12+ 的后台启动限制；关闭监听时不自动拉起
        RelayService.ensureRunning(this)
        com.airbridge.relay.transfer.QuickDrop.ensureRunning()
        val minimal = AppGraph.settings.minimalMode
        setContent {
            ProvideSmoothBringIntoView {
                if (minimal) {
                    ClassicTheme {
                        ClassicScreen(
                            onMinimalModeChange = ::switchInterface,
                            focusReceivedId = focusReceivedId.value,
                            onFocusConsumed = { focusReceivedId.value = null },
                            transferLink = focusTransferLink.value,
                            onTransferLinkConsumed = { focusTransferLink.value = null }
                        )
                    }
                } else {
                    AirBridgeTheme {
                        MainScreen(
                            onMinimalModeChange = ::switchInterface,
                            focusReceivedId = focusReceivedId.value,
                            onFocusConsumed = { focusReceivedId.value = null },
                            transferLink = focusTransferLink.value,
                            onTransferLinkConsumed = { focusTransferLink.value = null }
                        )
                    }
                }
            }
        }
    }

    private fun switchInterface(minimal: Boolean) {
        if (isFinishing || isDestroyed || minimal == AppGraph.settings.minimalMode) return
        AppGraph.settings.minimalMode = minimal
        lifecycleScope.launch {
            // 开关滑动完成后重启主界面。新任务不继承旧布局的导航栈，也不终止后台服务。
            delay(170)
            if (!isFinishing) startActivity(Intent.makeRestartActivityTask(componentName))
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeReceivedId(intent)?.let { focusReceivedId.value = it }
        consumeTransferLink(intent)?.let { focusTransferLink.value = it }
    }

    /** 从启动 Intent 里取出消息 id 并移除，避免 Activity 重建时重复弹详情。 */
    private fun consumeReceivedId(intent: Intent?): Long? {
        val id = intent?.getLongExtra(Notify.EXTRA_RECEIVED_ID, -1L)?.takeIf { it > 0 } ?: return null
        intent.removeExtra(Notify.EXTRA_RECEIVED_ID)
        return id
    }

    /** 从 Intent 里取出 airbridge://transfer 深链并清掉，避免重建时重复连接。 */
    private fun consumeTransferLink(intent: Intent?): TransferLink? {
        val data = intent?.data ?: return null
        if (!data.scheme.equals("airbridge", ignoreCase = true)) return null
        val link = TransferLink.parse(data.toString()) ?: return null
        intent.data = null
        return link
    }

    override fun onResume() {
        super.onResume()
        // 每次回到前台都重新应用，任务被系统重建后也能保持「隐藏后台」状态
        Recents.apply(this, AppGraph.settings.hideFromRecents)
        // 从后台回来或系统改过省电/刷新率设置后，再确认一次最高刷新率模式
        applyHighRefreshRate()
    }

    /**
     * 让高刷屏按最高刷新率显示这个窗口。
     *
     * 部分 ROM 会把没有主动声明高刷的 App 限制在 60Hz，导致信标、转场和滚动发涩；
     * 这里在同分辨率下选刷新率最高的显示模式，省电模式下仍尊重系统限制。
     */
    private fun applyHighRefreshRate() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        try {
            if (getSystemService(PowerManager::class.java)?.isPowerSaveMode == true) return
            @Suppress("DEPRECATION")
            val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                windowManager.defaultDisplay
            } ?: return
            val currentMode = currentDisplay.mode ?: return
            val modes = currentDisplay.supportedModes ?: return
            // 只比较同分辨率的模式，避免为了刷新率切分辨率造成布局变化或闪烁
            val sameResolution = modes.filter {
                it.physicalWidth == currentMode.physicalWidth &&
                    it.physicalHeight == currentMode.physicalHeight
            }
            val best = (sameResolution.ifEmpty { modes.toList() })
                .maxByOrNull { it.refreshRate } ?: return
            if (best.refreshRate <= currentMode.refreshRate) return
            val attrs = window.attributes
            var changed = false
            if (attrs.preferredDisplayModeId != best.modeId) {
                attrs.preferredDisplayModeId = best.modeId
                changed = true
            }
            // 旧 ROM 只认 preferredRefreshRate，一并写上让系统优先留在最高刷新率
            if (attrs.preferredRefreshRate != best.refreshRate) {
                attrs.preferredRefreshRate = best.refreshRate
                changed = true
            }
            if (changed) window.attributes = attrs
            // Android 15+：触摸时允许系统把刷新率拉到屏幕上限
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                window.setFrameRateBoostOnTouchEnabled(true)
            }
        } catch (_: Exception) {
            // 个别 ROM 的 Display 接口行为不一致，失败时保持系统默认刷新率
        }
    }
}
