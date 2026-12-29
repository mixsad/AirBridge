package com.airbridge.relay.quick

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import com.airbridge.relay.MainActivity
import com.airbridge.relay.R
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.core.MessageQueue
import com.airbridge.relay.i18n.AppLanguage
import com.airbridge.relay.receive.NtfyReceiver
import com.airbridge.relay.service.RelayService
import kotlinx.coroutines.launch

/** 桌面小组件、快捷设置磁贴、常驻通知共用的快捷动作。 */
enum class QuickAction(val wire: String) {
    TOGGLE_LISTENING("com.airbridge.relay.action.TOGGLE_LISTENING"),
    TOGGLE_ACTIVE("com.airbridge.relay.action.TOGGLE_ACTIVE"),
    OPEN_APP("com.airbridge.relay.action.OPEN_APP");

    companion object {
        fun fromWire(value: String?): QuickAction? = entries.firstOrNull { it.wire == value }
    }
}

enum class QuickIcon {
    ACTIVE,
    IDLE,
    PAUSED,
    RECEIVER
}

enum class ReceiverLink {
    STOPPED,
    UNCONFIGURED,
    CONNECTING,
    CONNECTED,
    FAILED
}

data class QuickSnapshot(
    val isReceiver: Boolean,
    val listening: Boolean,
    val serviceRunning: Boolean,
    val paused: Boolean,
    val receiverEnabled: Boolean,
    val receiverTopicBlank: Boolean,
    val receiverLink: ReceiverLink
) {
    val masterActive: Boolean get() = listening && serviceRunning
}

data class QuickPresentation(
    val title: String,
    val subtitle: String,
    val icon: QuickIcon,
    val roleLabel: String,
    val primaryLabel: String,
    val primaryAction: QuickAction,
    val secondaryLabel: String,
    val secondaryAction: QuickAction
)

data class TilePresentation(
    val label: String,
    val subtitle: String,
    val active: Boolean,
    val iconRes: Int,
    val clickAction: QuickAction
)

enum class WidgetSize {
    COMPACT,
    MEDIUM,
    LARGE
}

enum class QuickTileKind {
    LISTENING,
    ACTIVE
}

/**
 * 桌面小组件 / 快捷设置磁贴 / 通知快捷按钮的统一控制入口。
 *
 * Android 12+ 限制后台启动前台服务：从小组件或磁贴“开启监听”时不能直接 startForegroundService，
 * 需要先通过透明的 QuickControlActivity 让页面进入前台，再启动 RelayService；停止/暂停不需要。
 */
object QuickControlCenter {

    fun snapshot(): QuickSnapshot {
        val settings = AppGraph.settings
        val link = when (NtfyReceiver.state.value) {
            is NtfyReceiver.State.Connected -> ReceiverLink.CONNECTED
            is NtfyReceiver.State.Connecting -> ReceiverLink.CONNECTING
            is NtfyReceiver.State.Failed -> ReceiverLink.FAILED
            is NtfyReceiver.State.Unconfigured -> ReceiverLink.UNCONFIGURED
            else -> ReceiverLink.STOPPED
        }
        return QuickSnapshot(
            isReceiver = settings.receiverRole,
            listening = settings.listening,
            serviceRunning = RelayService.isRunning(),
            paused = settings.rules.paused,
            receiverEnabled = settings.receiver.enabled,
            receiverTopicBlank = settings.receiver.topic.isBlank(),
            receiverLink = link
        )
    }

    fun presentation(s: QuickSnapshot): QuickPresentation {
        val role = if (s.isReceiver) "接收端" else "发送端"
        val secondaryLabel = if (s.listening) "关闭监听" else "打开 App"
        val secondaryAction = if (s.listening) QuickAction.TOGGLE_LISTENING else QuickAction.OPEN_APP

        if (!s.isReceiver) {
            return when {
                !s.listening -> QuickPresentation(
                    "已关闭监听", "点击开启监听", QuickIcon.IDLE, role,
                    "开启监听", QuickAction.TOGGLE_LISTENING, secondaryLabel, secondaryAction
                )
                !s.serviceRunning -> QuickPresentation(
                    "服务未启动", "点击启动服务", QuickIcon.IDLE, role,
                    "启动服务", QuickAction.TOGGLE_LISTENING, "关闭监听", QuickAction.TOGGLE_LISTENING
                )
                s.paused -> QuickPresentation(
                    "已暂停", "消息暂不外发", QuickIcon.PAUSED, role,
                    "恢复转发", QuickAction.TOGGLE_ACTIVE, "关闭监听", QuickAction.TOGGLE_LISTENING
                )
                else -> QuickPresentation(
                    "正在监听", "短信 · 通知 · 来电", QuickIcon.ACTIVE, role,
                    "暂停转发", QuickAction.TOGGLE_ACTIVE, "关闭监听", QuickAction.TOGGLE_LISTENING
                )
            }
        }

        val topicBlank = s.receiverTopicBlank
        return when {
            !s.listening && !s.receiverEnabled -> {
                val label = if (topicBlank) "去设置" else "开启接收"
                val action = if (topicBlank) QuickAction.OPEN_APP else QuickAction.TOGGLE_ACTIVE
                QuickPresentation(
                    "已关闭监听", if (topicBlank) "还没填主题" else "接收已关闭",
                    QuickIcon.IDLE, role, label, action, secondaryLabel, secondaryAction
                )
            }
            !s.listening && topicBlank -> QuickPresentation(
                "已关闭监听", "还没填主题", QuickIcon.IDLE, role,
                "去设置", QuickAction.OPEN_APP, secondaryLabel, secondaryAction
            )
            !s.listening -> QuickPresentation(
                "已关闭监听", "点击开启监听", QuickIcon.IDLE, role,
                "开启监听", QuickAction.TOGGLE_LISTENING, secondaryLabel, secondaryAction
            )
            !s.serviceRunning -> {
                val label = when {
                    !s.receiverEnabled && topicBlank -> "去设置"
                    !s.receiverEnabled -> "开启接收"
                    else -> "启动服务"
                }
                val action = when {
                    s.receiverEnabled -> QuickAction.TOGGLE_LISTENING
                    topicBlank -> QuickAction.OPEN_APP
                    else -> QuickAction.TOGGLE_ACTIVE
                }
                QuickPresentation(
                    "服务未启动", "点击启动服务", QuickIcon.IDLE, role,
                    label, action, secondaryLabel, secondaryAction
                )
            }
            !s.receiverEnabled && topicBlank -> QuickPresentation(
                "还没填主题", "点击打开填写", QuickIcon.IDLE, role,
                "去设置", QuickAction.OPEN_APP, secondaryLabel, secondaryAction
            )
            !s.receiverEnabled -> QuickPresentation(
                "已关闭接收", "点击开启接收", QuickIcon.IDLE, role,
                "开启接收", QuickAction.TOGGLE_ACTIVE, secondaryLabel, secondaryAction
            )
            topicBlank -> QuickPresentation(
                "还没填主题", "点击打开填写", QuickIcon.IDLE, role,
                "去设置", QuickAction.OPEN_APP, secondaryLabel, secondaryAction
            )
            s.receiverLink == ReceiverLink.CONNECTED -> QuickPresentation(
                "正在接收", "接收端 · 等待消息", QuickIcon.RECEIVER, role,
                "关闭接收", QuickAction.TOGGLE_ACTIVE, secondaryLabel, secondaryAction
            )
            s.receiverLink == ReceiverLink.FAILED -> QuickPresentation(
                "连接断开", "自动重试中，点击打开", QuickIcon.PAUSED, role,
                "关闭接收", QuickAction.TOGGLE_ACTIVE, secondaryLabel, secondaryAction
            )
            else -> QuickPresentation(
                "正在连接…", "接收端 · 正在连接", QuickIcon.PAUSED, role,
                "关闭接收", QuickAction.TOGGLE_ACTIVE, secondaryLabel, secondaryAction
            )
        }
    }

    fun tileListening(s: QuickSnapshot): TilePresentation {
        val active = s.listening && s.serviceRunning
        val subtitle = when {
            !s.listening -> "已关闭监听"
            !s.serviceRunning -> "服务未启动"
            !s.isReceiver -> if (s.paused) "已暂停" else "正在监听"
            else -> when {
                !s.receiverEnabled -> "已关闭接收"
                s.receiverTopicBlank -> "还没填主题"
                s.receiverLink == ReceiverLink.CONNECTED -> "正在接收"
                s.receiverLink == ReceiverLink.FAILED -> "连接断开"
                else -> "正在连接…"
            }
        }
        return TilePresentation("AirBridge 监听", subtitle, active, R.drawable.ic_tile_listen, QuickAction.TOGGLE_LISTENING)
    }

    fun tileActive(s: QuickSnapshot): TilePresentation {
        if (!s.isReceiver) {
            val active = s.listening && s.serviceRunning && !s.paused
            val subtitle = when {
                !s.listening -> "已关闭监听"
                !s.serviceRunning -> "服务未启动"
                s.paused -> "已暂停"
                else -> "正在监听"
            }
            val click = if (!s.listening || !s.serviceRunning) QuickAction.TOGGLE_LISTENING else QuickAction.TOGGLE_ACTIVE
            return TilePresentation("AirBridge 转发", subtitle, active, R.drawable.ic_tile_pause, click)
        }
        if (s.receiverTopicBlank) {
            return TilePresentation("AirBridge 接收", "还没填主题", false, R.drawable.ic_tile_receive, QuickAction.OPEN_APP)
        }
        val active = s.listening && s.serviceRunning && s.receiverEnabled
        val subtitle = when {
            !s.listening || !s.serviceRunning -> if (s.receiverEnabled) "已关闭监听" else "已关闭接收"
            !s.receiverEnabled -> "已关闭接收"
            s.receiverLink == ReceiverLink.CONNECTED -> "正在接收"
            s.receiverLink == ReceiverLink.FAILED -> "连接断开"
            else -> "正在连接…"
        }
        return TilePresentation("AirBridge 接收", subtitle, active, R.drawable.ic_tile_receive, QuickAction.TOGGLE_ACTIVE)
    }

    fun tilePresentation(kind: QuickTileKind, s: QuickSnapshot): TilePresentation =
        when (kind) {
            QuickTileKind.LISTENING -> tileListening(s)
            QuickTileKind.ACTIVE -> tileActive(s)
        }

    fun widgetLayoutForSize(widthDp: Int, heightDp: Int): WidgetSize {
        if (widthDp <= 0 || heightDp <= 0) return WidgetSize.MEDIUM
        return when {
            widthDp < 230 || heightDp < 55 -> WidgetSize.COMPACT
            widthDp >= 250 && heightDp >= 145 -> WidgetSize.LARGE
            else -> WidgetSize.MEDIUM
        }
    }

    fun widgetIcon(icon: QuickIcon): Int = when (icon) {
        QuickIcon.ACTIVE -> R.drawable.ic_widget_relay_blue
        QuickIcon.IDLE -> R.drawable.ic_widget_relay_gray
        QuickIcon.PAUSED -> R.drawable.ic_widget_relay_orange
        QuickIcon.RECEIVER -> R.drawable.ic_widget_relay_green
    }

    /** 小组件紧凑布局和 4x1 布局用短按钮文案，避免德语等长翻译被截断，也避免两个“关闭”难以区分。 */
    fun compactLabel(label: String): String = when (label) {
        "暂停转发" -> "暂停"
        "恢复转发" -> "恢复"
        "开启监听" -> "开监听"
        "关闭监听" -> "停监听"
        "开启接收" -> "开接收"
        "关闭接收" -> "停接收"
        "启动服务" -> "启动"
        "去设置" -> "设置"
        "打开 App" -> "打开"
        else -> label
    }

    /** Android 12+ 从后台启动前台服务会被拦截，需要中转 Activity 先把进程拉到前台。 */
    fun needsActivityForAction(action: QuickAction, s: QuickSnapshot = snapshot()): Boolean {
        if (action == QuickAction.OPEN_APP) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        return when (action) {
            QuickAction.TOGGLE_LISTENING -> !(s.listening && s.serviceRunning)
            QuickAction.TOGGLE_ACTIVE -> when {
                !s.isReceiver -> false
                !s.receiverEnabled -> !s.receiverTopicBlank && !(s.listening && s.serviceRunning)
                !s.listening || !s.serviceRunning -> true
                else -> false
            }
            QuickAction.OPEN_APP -> false
        }
    }

    fun perform(context: Context, action: QuickAction) {
        val app = context.applicationContext
        when (action) {
            QuickAction.TOGGLE_LISTENING -> toggleListening(app)
            QuickAction.TOGGLE_ACTIVE -> toggleActive(app)
            QuickAction.OPEN_APP -> openApp(app)
        }
        refreshAll(app)
    }

    private fun toggleListening(app: Context) {
        val s = snapshot()
        if (s.listening && s.serviceRunning) {
            AppGraph.settings.setListening(false)
            runCatching { RelayService.stop(app) }
        } else {
            AppGraph.settings.setListening(true)
            if (!s.isReceiver) AppGraph.settings.updateRules { it.copy(paused = false) }
            runCatching { RelayService.start(app) }
            AppGraph.scope.launch { MessageQueue.flush(app) }
        }
    }

    private fun toggleActive(app: Context) {
        val s = snapshot()
        if (!s.isReceiver) {
            AppGraph.settings.updateRules { it.copy(paused = !s.paused) }
            if (s.paused) AppGraph.scope.launch { MessageQueue.flush(app) }
            return
        }
        when {
            !s.receiverEnabled -> {
                if (s.receiverTopicBlank) {
                    openApp(app)
                    return
                }
                AppGraph.settings.updateReceiver { it.copy(enabled = true) }
                AppGraph.settings.setListening(true)
                if (!RelayService.isRunning()) runCatching { RelayService.start(app) }
                NtfyReceiver.apply(app)
            }
            !s.listening || !s.serviceRunning -> {
                AppGraph.settings.setListening(true)
                if (!RelayService.isRunning()) runCatching { RelayService.start(app) }
                NtfyReceiver.apply(app)
            }
            else -> {
                AppGraph.settings.updateReceiver { it.copy(enabled = false) }
                AppGraph.settings.setListening(false)
                runCatching { RelayService.stop(app) }
                NtfyReceiver.apply(app)
            }
        }
    }

    fun openAppIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    private fun openApp(context: Context) {
        runCatching { context.startActivity(openAppIntent(context.applicationContext)) }
    }

    fun controlIntent(context: Context, action: QuickAction): Intent =
        Intent(context, QuickControlActivity::class.java)
            .setAction(action.wire)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    fun pendingIntent(context: Context, action: QuickAction, requestCode: Int): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val app = context.applicationContext
        return when {
            action == QuickAction.OPEN_APP ->
                PendingIntent.getActivity(app, requestCode, openAppIntent(app), flags)
            needsActivityForAction(action) ->
                PendingIntent.getActivity(app, requestCode, controlIntent(app, action), flags)
            else ->
                PendingIntent.getBroadcast(
                    app,
                    requestCode,
                    Intent(app, RelayControlReceiver::class.java).setAction(action.wire),
                    flags
                )
        }
    }

    @Synchronized
    fun refreshAll(context: Context) {
        val app = context.applicationContext
        runCatching { RelayWidgetProvider.updateAllWidgets(app) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching { TileSupport.refreshTiles(app) }
        }
    }

    /** 尝试让桌面弹出“添加小组件”确认；不支持的桌面返回 false，由界面提示手动添加。 */
    fun requestPinWidget(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = AppWidgetManager.getInstance(context.applicationContext) ?: return false
        return runCatching {
            manager.requestPinAppWidget(
                ComponentName(context.applicationContext, RelayWidgetProvider::class.java),
                android.os.Bundle(),
                null
            )
        }.getOrDefault(false)
    }

    /** 请求系统弹出“添加磁贴”确认（Android 13+），返回结果文案。 */
    fun requestTile(context: Context, kind: QuickTileKind): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return "请下拉快捷设置面板 → 编辑 → 添加 AirBridge 磁贴"
        }
        val app = context.applicationContext
        val manager = app.getSystemService(android.app.StatusBarManager::class.java)
            ?: return "当前系统不支持一键添加磁贴，请到快捷设置里手动添加"
        val (componentClass, label, iconRes) = when (kind) {
            QuickTileKind.LISTENING -> Triple(RelayListeningTileService::class.java, "AirBridge 监听", R.drawable.ic_tile_listen)
            QuickTileKind.ACTIVE -> Triple(RelayPauseTileService::class.java, "AirBridge 转发 / 接收", R.drawable.ic_tile_pause)
        }
        return runCatching {
            val icon = android.graphics.drawable.Icon.createWithResource(app, iconRes)
            manager.requestAddTileService(
                ComponentName(app, componentClass),
                AppLanguage.translate(label),
                icon,
                androidx.core.content.ContextCompat.getMainExecutor(app)
            ) { result ->
                val message = when (result) {
                    android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "磁贴已添加"
                    android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "磁贴已经在快捷设置里"
                    android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> "未添加磁贴"
                    else -> "未添加磁贴"
                }
                android.widget.Toast.makeText(app, AppLanguage.translate(message), android.widget.Toast.LENGTH_SHORT).show()
            }
            "请在弹出的窗口里确认添加磁贴"
        }.getOrElse { "请下拉快捷设置面板 → 编辑 → 添加 AirBridge 磁贴" }
    }
}
