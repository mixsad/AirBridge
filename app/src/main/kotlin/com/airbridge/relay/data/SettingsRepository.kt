package com.airbridge.relay.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class ChannelConfig(
    val id: String,
    val enabled: Boolean = false,
    val params: Map<String, String> = emptyMap()
)

/** 外观模式：跟随系统 / 强制浅色 / 强制深色。 */
@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Serializable
enum class QuietRepeat { DAILY, WORKDAYS, REST_DAYS, WEEKDAYS, WEEKENDS, CUSTOM }

@Serializable
data class Rules(
    /** 总开关：关掉后什么都不转发，但采集和队列保留。 */
    val paused: Boolean = false,
    val smsEnabled: Boolean = true,
    val notificationEnabled: Boolean = false,
    val callEnabled: Boolean = true,
    /** MODE_BLACKLIST：转发除名单外的全部通知；MODE_WHITELIST：只转发名单内的通知 */
    val notificationMode: String = MODE_BLACKLIST,
    val notificationPackages: Set<String> = DEFAULT_PACKAGES,
    // 旧版的全局关键词只用于短信；沿用原来的存储键，升级后自动归为短信过滤，应用通知不再被误过滤。
    @SerialName("keywordInclude") val smsKeywordInclude: List<String> = emptyList(),
    @SerialName("keywordExclude") val smsKeywordExclude: List<String> = emptyList(),
    /** 只转发识别出验证码的短信；开启后仍可用 smsKeywordInclude 额外放行其它短信。 */
    val smsOnlyVerification: Boolean = false,
    /** 应用通知默认只按 App 名单过滤，开启后才应用通知关键词。 */
    val notificationKeywordEnabled: Boolean = false,
    val notificationKeywordInclude: List<String> = emptyList(),
    val notificationKeywordExclude: List<String> = emptyList(),
    val quietHoursEnabled: Boolean = false,
    val quietStartMinute: Int = 23 * 60,
    val quietEndMinute: Int = 7 * 60,
    val onlyUrgentInQuietHours: Boolean = true,
    val dedupeSeconds: Int = 30,
    // 旧配置没有重复字段，沿用原先每天生效的行为。自选星期按 ISO 编号，周一为 1。
    val quietRepeat: QuietRepeat = QuietRepeat.DAILY,
    val quietWeekdays: Set<Int> = setOf(1, 2, 3, 4, 5)
) {
    companion object {
        const val MODE_BLACKLIST = "BLACKLIST"
        const val MODE_WHITELIST = "WHITELIST"

        val DEFAULT_PACKAGES: Set<String> = setOf(
            "com.airbridge.relay",
            "com.android.systemui",
            "com.android.settings",
            "com.android.launcher3",
            "com.miui.home",
            "com.miui.securitycenter",
            "com.hihonor.launcher",
            "com.hihonor.systemmanager",
            "com.huawei.systemmanager"
        )
    }
}

/**
 * 接收端配置。
 *
 * 打开 [enabled] 后这台手机变成接收端：不再采集本机短信 / 通知 / 来电，
 * 而是订阅 ntfy 主题，把另一台 AirBridge 推过来的消息弹成本地通知。
 * 服务器、主题、token 与发送通道里的 ntfy 是各自独立的一份。
 */
@Serializable
data class ReceiverConfig(
    val enabled: Boolean = false,
    val server: String = "https://ntfy.sh",
    val topic: String = "",
    val token: String = ""
) {
    /** 主题名相当于密码，按 ntfy 的规则只保留字母、数字、下划线和连字符。 */
    fun normalized(): ReceiverConfig = copy(
        server = server.trim().ifBlank { "https://ntfy.sh" }.trimEnd('/'),
        topic = topic.trim().replace(Regex("[^A-Za-z0-9_-]+"), "-").trim('-'),
        token = token.trim()
    )
}

/** 来电通知里要显示哪些详情；号码始终显示，其余字段由用户自己勾选。 */
@Serializable
data class CallDetailOptions(
    val showArea: Boolean = true,
    val showTime: Boolean = true,
    val showRingDuration: Boolean = true,
    val showContact: Boolean = true,
    val showViaNumber: Boolean = true,
    val showForwarded: Boolean = true
)

/** 转发消息时是否在正文末尾附带发送设备的信息，方便主力机分辨是哪一台备用机。 */
@Serializable
data class DeviceTagOptions(
    val enabled: Boolean = true,
    val showSystem: Boolean = true,
    val showApp: Boolean = false
)

@Serializable
data class CallForwardConfig(
    val targetNumber: String = "",
    val simSlot: Int = -1,
    val mode: String = MODE_NO_ANSWER,
    val scheduleEnabled: Boolean = false,
    val scheduleOnMinute: Int = 8 * 60,
    val scheduleOffMinute: Int = 22 * 60,
    val lastMessage: String = ""
) {
    companion object {
        const val MODE_ALWAYS = "ALWAYS"
        const val MODE_NO_ANSWER = "NO_ANSWER"
    }
}

class SettingsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _revision = MutableStateFlow(0L)

    /** 每次设置变更都会自增，界面据此重新读取。 */
    val revision: StateFlow<Long> = _revision

    var rules: Rules = read(KEY_RULES, Rules())
        private set

    var callForward: CallForwardConfig = read(KEY_CALL_FORWARD, CallForwardConfig())
        private set

    var callDetailOptions: CallDetailOptions = read(KEY_CALL_DETAIL_OPTIONS, CallDetailOptions())
        private set

    var deviceTag: DeviceTagOptions = read(KEY_DEVICE_TAG, DeviceTagOptions())
        private set

    var receiver: ReceiverConfig = read(KEY_RECEIVER, ReceiverConfig())
        private set

    /**
     * 设备角色：true 表示这台手机选择了接收端，false 表示发送端。
     * 与「正在接收」开关分开保存：关掉开关只是暂停接收，仍停留在接收端界面，方便改完配置再打开。
     * 旧版本没有这个键，按 receiver.enabled 推断；已经填过接收主题的也按接收端处理，
     * 避免从旧版升级时把暂停接收的用户误当成发送端。
     */
    var receiverRole: Boolean = if (prefs.contains(KEY_RECEIVER_ROLE)) {
        prefs.getBoolean(KEY_RECEIVER_ROLE, false)
    } else {
        receiver.enabled || receiver.topic.isNotBlank()
    }
        private set

    /**
     * 引导里选择的接收端平台："iphone" 或 "android"。
     * 空串表示还没选过（旧版本升级），按 iPhone 处理，保持原来的文案和行为。
     */
    var receiverPlatform: String = prefs.getString(KEY_RECEIVER_PLATFORM, "").orEmpty()
        private set

    /** 接收端是不是安卓手机：呼叫转移等页面据此把「iPhone」换成「另一台手机」。 */
    val receiverIsAndroid: Boolean get() = receiverPlatform == "android"

    // 两套界面共用同一份数据。只在主界面创建时选择布局，切换不重载业务配置。
    var minimalMode: Boolean
        get() = prefs.getBoolean(KEY_MINIMAL_MODE, false)
        set(enabled) { prefs.edit().putBoolean(KEY_MINIMAL_MODE, enabled).apply() }

    var themeMode: ThemeMode = read(KEY_THEME_MODE, ThemeMode.DARK)
        private set

    /** 界面语言：zh / en / ja / ko / es / fr / de / ru / pt，由 AppLanguage 负责应用与翻译。 */
    var language: String = prefs.getString(KEY_LANGUAGE, "zh").orEmpty().ifBlank { "zh" }
        private set

    var channels: List<ChannelConfig> = read(KEY_CHANNELS, emptyList())
        private set

    var recentPackages: List<String> = read(KEY_RECENT_PACKAGES, emptyList())
        private set

    /** 应用最近一次成功设置的呼叫转移状态（用于定时任务和未接来电判断）。 */
    var callForwardActive: Boolean = prefs.getBoolean(KEY_CALL_FORWARD_ACTIVE, false)
        private set

    /** 新手引导是否走过一遍。 */
    var onboardingDone: Boolean = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        private set

    /** 首次进入主界面时的横滑提示是否已经播放过。 */
    var swipeHintShown: Boolean = prefs.getBoolean(KEY_SWIPE_HINT_SHOWN, false)
        private set

    /** 总监听开关：关闭后停止前台服务、不再采集和转发，重新打开 App 或重启手机后保持关闭。 */
    var listening: Boolean = prefs.getBoolean(KEY_LISTENING, true)
        private set

    /** 隐藏后台：开启后 App 不出现在最近任务列表，避免随手一键清理时误删。 */
    var hideFromRecents: Boolean = prefs.getBoolean(KEY_HIDE_FROM_RECENTS, false)
        private set

    /** 隐藏前台通知：开启后 Android 13+ 撤下前台服务的常驻通知，服务仍在后台运行。 */
    var hideForegroundNotification: Boolean = prefs.getBoolean(KEY_HIDE_FGS_NOTIFICATION, false)
        private set

    /** 远程回复：允许同一 ntfy 主题配对的 AirBridge 接收端直接回复已转发的短信 / 通知。 */
    var remoteReplyEnabled: Boolean = prefs.getBoolean(KEY_REMOTE_REPLY_ENABLED, false)
        private set

    /** 后台引导里无法自动检测的步骤，用户从系统设置返回后手动确认；key 为「品牌:步骤序号」。 */
    var backgroundConfirmed: Set<String> =
        prefs.getStringSet(KEY_BACKGROUND_CONFIRMED, emptySet())?.toSet().orEmpty()
        private set

    fun setBackgroundStepConfirmed(stepKey: String, confirmed: Boolean) {
        val next = if (confirmed) backgroundConfirmed + stepKey else backgroundConfirmed - stepKey
        if (next == backgroundConfirmed) return
        backgroundConfirmed = next
        prefs.edit().putStringSet(KEY_BACKGROUND_CONFIRMED, next).apply()
        bump()
    }

    fun setHideFromRecents(enabled: Boolean) {
        if (hideFromRecents == enabled) return
        hideFromRecents = enabled
        prefs.edit().putBoolean(KEY_HIDE_FROM_RECENTS, enabled).apply()
        bump()
    }

    fun setHideForegroundNotification(enabled: Boolean) {
        if (hideForegroundNotification == enabled) return
        hideForegroundNotification = enabled
        prefs.edit().putBoolean(KEY_HIDE_FGS_NOTIFICATION, enabled).apply()
        bump()
    }

    fun setRemoteReplyEnabled(enabled: Boolean) {
        if (remoteReplyEnabled == enabled) return
        remoteReplyEnabled = enabled
        prefs.edit().putBoolean(KEY_REMOTE_REPLY_ENABLED, enabled).apply()
        bump()
    }

    fun setListening(enabled: Boolean) {
        if (listening == enabled) return
        listening = enabled
        prefs.edit().putBoolean(KEY_LISTENING, enabled).apply()
        bump()
    }

    fun setOnboardingDone(done: Boolean) {
        if (onboardingDone == done) return
        onboardingDone = done
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, done).apply()
        bump()
    }

    fun markSwipeHintShown() {
        if (swipeHintShown) return
        swipeHintShown = true
        prefs.edit().putBoolean(KEY_SWIPE_HINT_SHOWN, true).apply()
    }

    fun updateRules(block: (Rules) -> Rules) {
        rules = block(rules)
        write(KEY_RULES, rules)
    }

    fun updateCallForward(block: (CallForwardConfig) -> CallForwardConfig) {
        callForward = block(callForward)
        write(KEY_CALL_FORWARD, callForward)
    }

    fun updateCallDetailOptions(block: (CallDetailOptions) -> CallDetailOptions) {
        callDetailOptions = block(callDetailOptions)
        write(KEY_CALL_DETAIL_OPTIONS, callDetailOptions)
    }

    fun updateDeviceTag(block: (DeviceTagOptions) -> DeviceTagOptions) {
        deviceTag = block(deviceTag)
        write(KEY_DEVICE_TAG, deviceTag)
    }

    fun updateReceiver(block: (ReceiverConfig) -> ReceiverConfig) {
        receiver = block(receiver).normalized()
        write(KEY_RECEIVER, receiver)
    }

    fun setReceiverRole(value: Boolean) {
        if (receiverRole == value) return
        receiverRole = value
        prefs.edit().putBoolean(KEY_RECEIVER_ROLE, value).apply()
        bump()
    }

    fun setReceiverPlatform(value: String) {
        val clean = value.trim().lowercase().take(16)
        if (receiverPlatform == clean) return
        receiverPlatform = clean
        prefs.edit().putString(KEY_RECEIVER_PLATFORM, clean).apply()
        bump()
    }

    fun updateThemeMode(mode: ThemeMode) {
        if (themeMode == mode) return
        themeMode = mode
        write(KEY_THEME_MODE, mode)
    }

    fun updateLanguage(code: String) {
        val clean = code.trim().take(8)
        if (clean.isBlank() || language == clean) return
        language = clean
        prefs.edit().putString(KEY_LANGUAGE, clean).apply()
        bump()
    }

    /** 安装 ID：反馈限流用，本机生成一次后固定，不涉及任何个人信息。 */
    fun installId(): String {
        prefs.getString(KEY_INSTALL_ID, null)?.takeIf { it.isNotBlank() }?.let { return it }
        val id = UUID.randomUUID().toString()
        prefs.edit().putString(KEY_INSTALL_ID, id).apply()
        return id
    }

    fun channel(id: String): ChannelConfig = channels.firstOrNull { it.id == id } ?: ChannelConfig(id)

    fun updateChannel(config: ChannelConfig) {
        channels = channels.filterNot { it.id == config.id } + config
        write(KEY_CHANNELS, channels)
    }

    fun noteRecentPackage(pkg: String) {
        if (pkg in recentPackages) return
        recentPackages = (listOf(pkg) + recentPackages).take(MAX_RECENT_PACKAGES)
        write(KEY_RECENT_PACKAGES, recentPackages)
    }

    fun setCallForwardActive(active: Boolean) {
        if (callForwardActive == active) return
        callForwardActive = active
        prefs.edit().putBoolean(KEY_CALL_FORWARD_ACTIVE, active).apply()
        bump()
    }

    private inline fun <reified T> read(key: String, default: T): T =
        prefs.getString(key, null)
            ?.let { raw -> runCatching { json.decodeFromString<T>(raw) }.getOrNull() }
            ?: default

    private inline fun <reified T> write(key: String, value: T) {
        prefs.edit().putString(key, json.encodeToString(value)).apply()
        bump()
    }

    private fun bump() {
        _revision.value = _revision.value + 1
    }

    private companion object {
        const val PREFS = "airbridge"
        const val KEY_RULES = "rules"
        const val KEY_CALL_FORWARD = "call_forward"
        const val KEY_CALL_DETAIL_OPTIONS = "call_detail_options"
        const val KEY_DEVICE_TAG = "device_tag"
        const val KEY_RECEIVER = "receiver"
        const val KEY_RECEIVER_ROLE = "receiver_role"
        const val KEY_RECEIVER_PLATFORM = "receiver_platform"
        const val KEY_MINIMAL_MODE = "minimal_mode"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_LANGUAGE = "language"
        const val KEY_INSTALL_ID = "install_id"
        const val KEY_CHANNELS = "channels"
        const val KEY_RECENT_PACKAGES = "recent_packages"
        const val KEY_CALL_FORWARD_ACTIVE = "call_forward_active"
        const val KEY_ONBOARDING_DONE = "onboarding_done"
        const val KEY_SWIPE_HINT_SHOWN = "swipe_hint_shown"
        const val KEY_LISTENING = "listening_enabled"
        const val KEY_HIDE_FROM_RECENTS = "hide_from_recents"
        const val KEY_HIDE_FGS_NOTIFICATION = "hide_fgs_notification"
        const val KEY_REMOTE_REPLY_ENABLED = "remote_reply_enabled"
        const val KEY_BACKGROUND_CONFIRMED = "background_confirmed"
        const val MAX_RECENT_PACKAGES = 60
    }
}
