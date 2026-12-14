package com.airbridge.relay

import android.os.Bundle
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
        // 从前台启动服务，符合 Android 12+ 的后台启动限制；关闭监听时不自动拉起
        if (AppGraph.settings.listening) {
            runCatching { RelayService.start(this) }
        }
        setContent {
            AirBridgeTheme { MainScreen() }
        }
    }
}
