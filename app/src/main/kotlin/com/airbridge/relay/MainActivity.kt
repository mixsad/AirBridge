package com.airbridge.relay

import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.service.RelayService
import com.airbridge.relay.ui.AirBridgeTheme
import com.airbridge.relay.ui.MainScreen

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applyHighRefreshRate()
        // 从前台启动服务，符合 Android 12+ 的后台启动限制；关闭监听时不自动拉起
        if (AppGraph.settings.listening) {
            runCatching { RelayService.start(this) }
        }
        setContent {
            AirBridgeTheme { MainScreen() }
        }
    }

    /**
     * 让高刷屏按最高刷新率显示这个窗口。
     *
     * 部分 ROM 会把没有主动声明高刷的 App 限制在 60Hz，导致信标、转场和滚动发涩；
     * 这里在同分辨率下选刷新率最高的显示模式，省电模式下仍尊重系统限制。
     */
    private fun applyHighRefreshRate() {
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
            if (attrs.preferredDisplayModeId != best.modeId) {
                attrs.preferredDisplayModeId = best.modeId
                window.attributes = attrs
            }
            // Android 15+：触摸时允许系统把刷新率拉到屏幕上限
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                window.setFrameRateBoostOnTouchEnabled(true)
            }
        } catch (_: Exception) {
            // 个别 ROM 的 Display 接口行为不一致，失败时保持系统默认刷新率
        }
    }
}
