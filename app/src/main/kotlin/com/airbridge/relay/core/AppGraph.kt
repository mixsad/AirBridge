package com.airbridge.relay.core

import android.app.Application
import com.airbridge.relay.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** 进程级单例容器：设置仓库 + 后台协程作用域。 */
object AppGraph {
    lateinit var settings: SettingsRepository
        private set

    lateinit var scope: CoroutineScope
        private set

    fun init(app: Application) {
        settings = SettingsRepository(app)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
