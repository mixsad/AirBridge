package com.airbridge.relay.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import com.airbridge.relay.AirBridgeApp
import com.airbridge.relay.MainActivity
import com.airbridge.relay.R
import com.airbridge.relay.collect.CallCollector
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.core.MessageQueue
import com.airbridge.relay.data.AppDatabase
import com.airbridge.relay.i18n.AppLanguage
import com.airbridge.relay.quick.QuickAction
import com.airbridge.relay.quick.QuickControlCenter
import com.airbridge.relay.receive.NtfyReceiver
import com.airbridge.relay.reply.ReplyControl
import com.airbridge.relay.update.UpdatePromptManager
import com.airbridge.relay.util.ForegroundNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 常驻前台服务：保持进程存活、监听来电、周期补发。 */
class RelayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pendingCount = 0
    private var foregroundReady = false
    private var pendingRetry: Job? = null

    // 锁屏期间发不出去的消息，亮屏后立刻补发，不等下一轮定时任务
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_ON || intent?.action == Intent.ACTION_USER_PRESENT) {
                scope.launch { MessageQueue.flush(this@RelayService) }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        setRunning(true)
        startForegroundCompat()
        applyMode()
        QuickControlCenter.refreshAll(applicationContext)

        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        scope.launch {
            AppDatabase.get(this@RelayService).messageDao().pendingCount().collect { count ->
                pendingCount = count
                refreshNotification()
                if (count <= 0) {
                    pendingRetry?.cancel()
                    pendingRetry = null
                } else if (pendingRetry?.isActive != true) {
                    // 没有积压时完全不轮询；只有确实有发不出去的消息时才按退避补发
                    AppGraph.scope.launch { MessageQueue.flush(applicationContext) }
                    pendingRetry = scope.launch {
                        var wait = 30_000L
                        while (isActive) {
                            delay(wait)
                            MessageQueue.flush(applicationContext)
                            wait = (wait * 2).coerceAtMost(5 * 60_000L)
                        }
                    }
                }
            }
        }
        scope.launch {
            // 接收端联机状态变化时刷新常驻通知上的文案
            NtfyReceiver.state.collect {
                refreshNotification()
            }
        }
        scope.launch {
            // 暂停转发 / 切换接收 / 隐藏前台通知等设置变化时，同步刷新通知
            AppGraph.settings.revision.collect {
                refreshNotification()
                if (!AppGraph.settings.receiverRole) ReplyControl.apply(this@RelayService)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!AppGraph.settings.listening || UpdatePromptManager.isCriticalBlocked(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        // 已经在前台时不再重复 startForeground，避免被滑掉的常驻通知又被重新弹出
        if (!foregroundReady) startForegroundCompat()
        // 用户在设置里切换了模式，或者改了接收端配置，这里重新对齐
        applyMode()
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (!AppGraph.settings.listening || UpdatePromptManager.isCriticalBlocked(this)) return
        // 个别 ROM 在划掉任务时会顺带停掉服务；这里重新声明前台状态并把服务拉回来
        if (!ForegroundNotifications.hidden()) runCatching { startForegroundCompat() }
        runCatching { start(applicationContext) }
    }

    override fun onDestroy() {
        setRunning(false)
        runCatching { unregisterReceiver(screenReceiver) }
        CallCollector.stop(this)
        NtfyReceiver.stop()
        ReplyControl.stop()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        scope.cancel()
        super.onDestroy()
        QuickControlCenter.refreshAll(applicationContext)
        // 被系统回收而不是用户主动关闭监听时，尽力重新拉起；系统不允许时会静默放弃
        if (AppGraph.settings.listening && !UpdatePromptManager.isCriticalBlocked(this)) {
            runCatching { start(applicationContext) }
        }
    }

    /** 发送端跑采集 + 来电监听；接收端只维持 ntfy 连接，不碰本机短信和通话。 */
    private fun applyMode() {
        if (AppGraph.settings.receiverRole) {
            // 接收端即使暂时关掉「正在接收」，也不能变成发送端去采集本机短信
            CallCollector.stop(this)
            if (AppGraph.settings.receiver.enabled) NtfyReceiver.apply(this) else NtfyReceiver.stop()
        } else {
            NtfyReceiver.stop()
            CallCollector.start(this)
            ReplyControl.apply(this)
        }
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        )
        foregroundReady = true
        ForegroundNotifications.afterStart(this, NOTIFICATION_ID)
    }

    /** 状态变化时刷新常驻通知；开启「隐藏前台通知」后不会重新弹出已滑掉的通知。 */
    private fun refreshNotification() {
        ForegroundNotifications.refresh(this, NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = if (AppGraph.settings.receiverRole) {
            if (!AppGraph.settings.receiver.enabled) {
                getString(R.string.status_text_receive_off)
            } else when (NtfyReceiver.state.value) {
                is NtfyReceiver.State.Connected -> getString(R.string.status_text_receiving)
                is NtfyReceiver.State.Unconfigured ->
                    getString(R.string.status_text_receive_unconfigured)
                is NtfyReceiver.State.Connecting ->
                    getString(R.string.status_text_receive_connecting)
                else -> getString(R.string.status_text_receive_offline)
            }
        } else if (pendingCount > 0) {
            getString(R.string.status_text_pending, pendingCount)
        } else {
            getString(R.string.status_text_idle)
        }
        val builder = NotificationCompat.Builder(this, AirBridgeApp.CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_relay)
            .setContentTitle(getString(R.string.status_title))
            .setContentText(text)
            .setOngoing(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setSilent(true)
            .setContentIntent(open)

        val quick = QuickControlCenter.presentation(QuickControlCenter.snapshot())
        builder.addAction(
            0,
            AppLanguage.translate(quick.primaryLabel),
            QuickControlCenter.pendingIntent(this, quick.primaryAction, 201)
        )
        if (AppGraph.settings.listening) {
            builder.addAction(
                0,
                AppLanguage.translate("关闭监听"),
                QuickControlCenter.pendingIntent(this, QuickAction.TOGGLE_LISTENING, 202)
            )
        }
        return builder.build()
    }

    companion object {
        private const val NOTIFICATION_ID = 1001

        private val _running = MutableStateFlow(false)

        /** 服务是否在前台运行，状态页订阅这个值，启动/停止后立刻刷新。 */
        val running: StateFlow<Boolean> = _running.asStateFlow()

        fun isRunning(): Boolean = _running.value

        private fun setRunning(value: Boolean) {
            _running.value = value
        }

        fun start(context: Context) {
            if (UpdatePromptManager.isCriticalBlocked(context)) return
            ContextCompat.startForegroundService(context, Intent(context, RelayService::class.java))
        }

        /**
         * 周期任务等后台入口调用：总开关开着但服务没在跑时，尽力把前台服务拉回来。
         * Android 12+ 后台启动前台服务可能被系统拒绝，这里静默放弃，不影响当前任务。
         */
        fun ensureRunning(context: Context) {
            if (!AppGraph.settings.listening || _running.value) return
            if (UpdatePromptManager.isCriticalBlocked(context)) return
            runCatching { ContextCompat.startForegroundService(context, Intent(context, RelayService::class.java)) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RelayService::class.java))
        }
    }
}
