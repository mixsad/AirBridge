package com.airbridge.relay.update

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 自动检查更新后要弹的提示；红标更新会一直保留到版本更新为止。 */
data class UpdatePrompt(
    val release: ReleaseInfo,
    val critical: Boolean
)

/**
 * 每天自动检查一次更新：
 * - 普通新版本按自然日检查，一天最多弹一次；
 * - 红标（强制）版本会持久化，没更新前每次回到前台都会重新拦截。
 */
object UpdatePromptManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _prompt = MutableStateFlow<UpdatePrompt?>(null)
    val prompt: StateFlow<UpdatePrompt?> = _prompt.asStateFlow()

    @Volatile
    private var checking = false

    @Volatile
    private var heartbeatSending = false

    /** App 回到前台时调用；内部会按日期节流，不会反复请求网络。 */
    fun onForeground(context: Context) {
        val app = context.applicationContext
        maybeHeartbeat(app)
        if (checking) return
        checking = true
        scope.launch {
            try {
                val store = UpdateGuardStore(app)
                val current = UpdateChecker.currentVersion

                val storedCritical = store.criticalRelease()
                if (storedCritical != null) {
                    if (UpdateChecker.compareVersions(storedCritical.version, current) > 0) {
                        _prompt.value = UpdatePrompt(storedCritical, critical = true)
                        return@launch
                    }
                    store.clearCritical()
                }

                if (!store.isDailyCheckDue()) return@launch

                val result = UpdateChecker.check()
                if (result is UpdateResult.Failed) return@launch
                store.markCheckedToday()
                if (result is UpdateResult.Available) {
                    if (result.release.critical) {
                        store.saveCritical(result.release)
                    }
                    _prompt.value = UpdatePrompt(result.release, critical = result.release.critical)
                }
            } finally {
                checking = false
            }
        }
    }

    private fun maybeHeartbeat(app: Context) {
        if (heartbeatSending) return
        val store = UpdateGuardStore(app)
        if (!store.isHeartbeatDue()) return
        store.markHeartbeatToday()
        heartbeatSending = true
        scope.launch {
            try {
                DailyHeartbeat.ping(app)
            } finally {
                heartbeatSending = false
            }
        }
    }

    fun dismiss() {
        _prompt.value = null
    }

    /** 红标版本还没更新时，后台服务等入口都不允许继续运行。 */
    fun isCriticalBlocked(context: Context): Boolean {
        val stored = runCatching { UpdateGuardStore(context).criticalRelease() }.getOrNull() ?: return false
        return UpdateChecker.compareVersions(stored.version, UpdateChecker.currentVersion) > 0
    }
}
