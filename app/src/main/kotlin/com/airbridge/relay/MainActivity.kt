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
     * 不把窗口锁死在最高刷新率，由系统按内容与触摸动态调节。
     *
     * 之前强制选择最高刷新率会让 LTPO 屏幕在静止时也长期停在 120Hz，
     * 叠加粒子动画持续绘制会造成发热、耗电和掉帧。这里只在 Android 15+
     * 允许「触摸时临时升到屏幕上限」，保留滑动顺滑，静止时交还给系统降频。
     */
    private fun applyHighRefreshRate() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        try {
            if (getSystemService(PowerManager::class.java)?.isPowerSaveMode == true) return
            window.setFrameRateBoostOnTouchEnabled(true)
        } catch (_: Exception) {
            // 个别 ROM 的接口行为不一致，失败时保持系统默认刷新率策略
        }
    }
}
