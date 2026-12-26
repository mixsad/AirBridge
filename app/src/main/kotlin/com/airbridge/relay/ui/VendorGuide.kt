package com.airbridge.relay.ui

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.i18n.AppLanguage
import com.airbridge.relay.util.DeviceOem
import com.airbridge.relay.util.Perms
import com.airbridge.relay.util.Vendor

/** 一个品牌步骤点开后要跳转的系统页面。 */
enum class BrandAction {
    NONE,
    OPEN_AUTO_START,
    OPEN_APP_DETAILS,
    OPEN_BATTERY_SETTINGS,
    OPEN_WIFI_SETTINGS
}

/**
 * 一个品牌的后台保活步骤；steps 用换行分隔，每条以「1. 」编号，便于拆分渲染。
 * actions 与 steps 的 5 行一一对应，用于引导页里的「去设置」按钮。
 */
data class VendorGuide(
    val vendor: Vendor,
    val name: String,
    val steps: String,
    val actions: List<BrandAction>
)

/**
 * 各品牌完整保活步骤。只放「允许完全后台行为」不够，锁屏后断网/清理还会导致熄屏不转发，
 * 所以每个品牌都覆盖：自启动、后台耗电、关闭省电/睡眠待机、锁屏保持网络、最近任务锁定、清理白名单。
 */
val VENDOR_GUIDES: List<VendorGuide> = listOf(
    VendorGuide(
        Vendor.XIAOMI,
        "小米 / 红米",
        "1. 设置 → 应用设置 → 应用管理 → AirBridge：打开「自启动」，省电策略选「无限制」。\n" +
            "2. 应用详情 → 权限管理 / 其他权限：允许「后台弹出界面」「显示悬浮窗」「锁屏显示」。\n" +
            "3. 设置 → 电池：关闭省电模式；应用智能省电里把 AirBridge 设为「无限制」。\n" +
            "4. 设置 → WLAN → 高级设置：如有「休眠时保持 WLAN 连接」请打开。\n" +
            "5. 最近任务下拉 AirBridge 卡片加锁；手机管家 → 清理加速 加入白名单；不要开启「隐藏后台」。\n" +
            "6. 短信 App → 右上角设置 → 短信智能识别：关闭「锁屏时屏蔽验证码」，否则锁屏验证码通知会变成星号。\n" +
            "7. 手机管家 / 安全中心 → 授权管理 → 应用权限管理 → AirBridge → 短信：打开「通知类短信」，验证码短信才能通过短信通道读到。",
        actions = listOf(BrandAction.OPEN_APP_DETAILS, BrandAction.OPEN_APP_DETAILS, BrandAction.OPEN_BATTERY_SETTINGS, BrandAction.OPEN_WIFI_SETTINGS, BrandAction.NONE, BrandAction.NONE, BrandAction.NONE)
    ),
    VendorGuide(
        Vendor.HUAWEI,
        "华为 / 荣耀",
        "1. 设置 → 应用和服务 → 应用启动管理 → AirBridge：关闭「自动管理」，打开允许自启动、允许关联启动、允许后台活动。\n" +
            "2. 设置 → 电池 → 更多电池设置：打开「休眠时始终保持网络连接」，关闭省电模式。\n" +
            "3. 设置 → 电池 → 耗电管理 → AirBridge：允许后台活动。\n" +
            "4. 最近任务下拉 AirBridge 卡片加锁；不要开启「隐藏后台」，否则无法锁定。\n" +
            "5. 手机管家 → 清理加速：把 AirBridge 加入白名单。",
        actions = listOf(BrandAction.OPEN_AUTO_START, BrandAction.OPEN_BATTERY_SETTINGS, BrandAction.OPEN_APP_DETAILS, BrandAction.NONE, BrandAction.NONE)
    ),
    VendorGuide(
        Vendor.COLOROS,
        "OPPO / 一加 / realme",
        "1. 设置 → 应用 → 应用管理 → AirBridge → 耗电管理：选择「允许完全后台行为」，「耗电异常优化」设为「不优化」。\n" +
            "2. 自启动：ColorOS 15 及以上在 设置 → 应用 → 自启动 打开 AirBridge；旧版在 手机管家 → 权限隐私 → 自启动管理，打开自启动和关联启动。\n" +
            "3. 设置 → 电池 → 省电设置 / 更多电池设置：关闭「睡眠待机优化」和「省电模式」。\n" +
            "4. 最近任务 → 点 AirBridge 卡片右上角「⋮ / 更多」→「锁定」。\n" +
            "5. 手机管家 → 清理加速 加入白名单；不要在最近任务里隐藏 AirBridge。",
        actions = listOf(BrandAction.OPEN_APP_DETAILS, BrandAction.OPEN_AUTO_START, BrandAction.OPEN_BATTERY_SETTINGS, BrandAction.NONE, BrandAction.NONE)
    ),
    VendorGuide(
        Vendor.VIVO,
        "vivo / iQOO",
        "1. 设置 → 电池 → 后台耗电管理 → AirBridge：选择「允许后台高耗电」（或「不限制后台耗电」）。\n" +
            "2. 手机管家 / i 管家 → 应用管理 → 权限管理 → 自启动：打开 AirBridge；设置 → 应用与权限 → 权限管理 → 单项权限：允许「悬浮窗」「锁屏显示」「后台弹出界面」。\n" +
            "3. 设置 → 电池 → 省电管理 / 更多设置：关闭「睡眠待机优化 / 睡眠模式」，选均衡或正常模式；不要开超级省电（会熄屏 5 分钟断网）。\n" +
            "4. i 管家 → 流量管理：关闭「省流量模式」。\n" +
            "5. 最近任务下拉 AirBridge 卡片锁定；不要在最近任务里隐藏 AirBridge。",
        actions = listOf(BrandAction.OPEN_BATTERY_SETTINGS, BrandAction.OPEN_AUTO_START, BrandAction.OPEN_BATTERY_SETTINGS, BrandAction.NONE, BrandAction.NONE)
    ),
    VendorGuide(
        Vendor.SAMSUNG,
        "三星",
        "1. 设置 → 应用程序 → AirBridge → 电池：选择「不受限制」，并打开「允许后台活动」。\n" +
            "2. 设置 → 电池 → 后台使用限制：关闭「让未使用的应用休眠」，把 AirBridge 加入「从不休眠的应用」。\n" +
            "3. 关闭省电模式和自适应省电；设置 → 连接 → WLAN → 高级：如有「休眠时保持 WLAN 连接」请选「始终」。\n" +
            "4. 最近任务 → 点 AirBridge 图标 →「保持打开」。\n" +
            "5. 不要放进「睡眠应用 / 深度睡眠应用」；关闭省流量模式。",
        actions = listOf(BrandAction.OPEN_APP_DETAILS, BrandAction.OPEN_BATTERY_SETTINGS, BrandAction.OPEN_BATTERY_SETTINGS, BrandAction.NONE, BrandAction.NONE)
    ),
    VendorGuide(
        Vendor.MEIZU,
        "魅族",
        "1. 设置 → 手机管家 → 隐私权限 → 后台管理：AirBridge 设为「允许后台运行」。\n" +
            "2. 设置 → 手机管家 → 隐私权限 → 自启动管理：打开 AirBridge 自启动。\n" +
            "3. 设置 → 应用管理 → AirBridge → 电池：设为「不优化」；关闭省电模式。\n" +
            "4. 多任务卡片点 AirBridge 图标 →「锁定」。\n" +
            "5. 手机管家 → 清理加速 加入白名单；如有「休眠保持网络连接」请打开。",
        actions = listOf(BrandAction.OPEN_APP_DETAILS, BrandAction.OPEN_AUTO_START, BrandAction.OPEN_BATTERY_SETTINGS, BrandAction.NONE, BrandAction.NONE)
    ),
    VendorGuide(
        Vendor.PIXEL,
        "原生 Android / Pixel",
        "1. 设置 → 应用 → AirBridge → 电池：关闭「如果应用未使用则暂停」，打开允许后台使用，并选择「不受限制」。\n" +
            "2. 设置 → 应用 → AirBridge → 流量：打开「允许后台数据使用」，关闭「流量节省程序」对本应用的限制。\n" +
            "3. 设置 → 电池：关闭省电模式；设置 → 网络和互联网 → 数据节省程序：设为关闭。\n" +
            "4. 设置 → WLAN → 高级：如有「休眠时保持 WLAN 连接」请打开。\n" +
            "5. 最近任务里不要划掉 AirBridge，也不要在设置里强制停止它。",
        actions = listOf(BrandAction.OPEN_APP_DETAILS, BrandAction.OPEN_APP_DETAILS, BrandAction.OPEN_BATTERY_SETTINGS, BrandAction.OPEN_WIFI_SETTINGS, BrandAction.NONE)
    ),
    VendorGuide(
        Vendor.OTHER,
        "其他安卓",
        "1. 设置 → 应用 → AirBridge → 电池：选择「不限制 / 无限制 / 允许后台活动」。\n" +
            "2. 允许自启动 / 后台启动（不同品牌入口不同，可在设置顶部搜索「自启动」）。\n" +
            "3. 关闭省电模式和睡眠模式；在设置里搜索「保持网络连接 / 休眠联网」，打开锁屏不断网。\n" +
            "4. 最近任务里找到 AirBridge 卡片并锁定（或「更多 → 锁定」、下拉加锁）。\n" +
            "5. 手机管家 / 安全中心 → 清理加速：加入白名单；关闭省流量模式，允许后台数据。",
        actions = listOf(BrandAction.OPEN_APP_DETAILS, BrandAction.OPEN_AUTO_START, BrandAction.OPEN_BATTERY_SETTINGS, BrandAction.NONE, BrandAction.NONE)
    )
)

fun currentVendorGuide(): VendorGuide =
    VENDOR_GUIDES.firstOrNull { it.vendor == DeviceOem.vendor } ?: VENDOR_GUIDES.last()

/** 自动检测项 1：忽略电池优化、未限制后台活动、未开启省电模式，全部满足才算放行。 */
fun backgroundBatteryCheckDone(snapshot: Perms.Snapshot): Boolean =
    snapshot.ignoreBatteryOptimizations && !snapshot.backgroundRestricted && !snapshot.powerSaveMode

/** 自动检测项 2：通知权限、横幅与响铃可用、后台数据未被省流量限制。 */
fun backgroundNotificationCheckDone(snapshot: Perms.Snapshot): Boolean =
    snapshot.postNotifications &&
        snapshot.notificationsEnabled &&
        snapshot.inboxChannelEnabled &&
        snapshot.inboxChannelHigh &&
        snapshot.notificationsAlerting &&
        !snapshot.backgroundDataRestricted

/** 后台引导完成进度：自动检测 2 项 + 当前品牌需手动确认的步骤。 */
fun backgroundGuideProgress(snapshot: Perms.Snapshot, confirmed: Set<String>): Pair<Int, Int> {
    val guide = currentVendorGuide()
    val brandDone = guide.actions.indices.count { "${guide.vendor.name}:$it" in confirmed }
    val autoDone = listOf(
        backgroundBatteryCheckDone(snapshot),
        backgroundNotificationCheckDone(snapshot)
    ).count { it }
    return (autoDone + brandDone) to (2 + guide.actions.size)
}

/** 当前品牌的后台引导是否全部完成。 */
fun backgroundGuideComplete(snapshot: Perms.Snapshot, confirmed: Set<String>): Boolean {
    val (done, total) = backgroundGuideProgress(snapshot, confirmed)
    return done >= total
}

/** 首页的后台保活 / 放行卡片：保活状态与放行进度合在同一张卡片里，完成后不再显示「去设置」。 */
@Composable
fun BackgroundKeepAliveCard(
    done: Int,
    total: Int,
    serviceWarning: Boolean,
    huaweiLike: Boolean,
    onClick: () -> Unit
) {
    val ready = done >= total && !serviceWarning
    val tint = when {
        serviceWarning -> SystemOrange
        ready -> SystemGreen
        else -> accentColor()
    }
    val title = when {
        serviceWarning && huaweiLike -> "鸿蒙服务可能被回收"
        serviceWarning -> "后台服务未运行"
        ready -> "后台保活已放行"
        else -> "后台保活与放行"
    }
    val subtitle = when {
        serviceWarning -> "按步骤检查后台权限，避免锁屏后掉服务"
        ready -> "后台权限清单已全部确认，点开可查看步骤"
        else -> "还有后台项未放行，熄屏后可能不转发、亮屏才补发"
    }
    GlassCard(
        onClick = onClick,
        padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(3.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            if (ready) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = "已完成",
                    tint = SystemGreen,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Text(
                    "$done / $total",
                    style = MaterialTheme.typography.labelMedium,
                    color = tint,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(tint.copy(alpha = 0.12f))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = mutedTextColor().copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** 首页点开后台保活卡片后的底部弹层，直接复用自动识别的逐项权限清单。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackgroundGuideSheet(onDismiss: () -> Unit, onPermissionChanged: () -> Unit = {}) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetColor(),
        shape = SheetShape,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                Modifier.revealOnEnter(0),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(accentColor().copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = accentColor(),
                        modifier = Modifier.size(23.dp)
                    )
                }
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f)) {
                    Text("后台保活与放行", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "按识别到的手机品牌和系统版本逐项开启",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.revealOnEnter(1)) {
                DevicePermissionGuide(onPermissionChanged = onPermissionChanged)
            }
            Spacer(Modifier.height(16.dp))
            GlassButton(
                text = "知道了",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Rounded.Check
            )
        }
    }
}

/** 引导「后台放行」步骤里的本机品牌完整设置步骤。 */
@Composable
fun VendorKeepAliveCard() {
    val guide = remember { currentVendorGuide() }
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(accentColor().copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = accentColor(),
                    modifier = Modifier.size(23.dp)
                )
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text("按你的手机品牌设置", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Text(
                    "熄屏后收不到转发，通常是下面几项没放行",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            guide.name,
            style = MaterialTheme.typography.labelMedium,
            color = accentColor(),
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(accentColor().copy(alpha = 0.10f))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
        Spacer(Modifier.height(12.dp))
        VendorSteps(guide.steps)
    }
}

private data class StepStatus(val label: String, val value: String, val ok: Boolean)

private data class StepChip(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/** 引导页「后台放行」的交互步骤：自动检测真实权限状态，品牌特有项需手动确认。 */
@Composable
fun DevicePermissionGuide(onPermissionChanged: () -> Unit = {}) {
    val context = LocalContext.current
    val guide = remember { currentVendorGuide() }
    val resumeTick = rememberResumeTick()
    var permissionTick by remember { mutableIntStateOf(0) }
    val snapshot = remember(resumeTick, permissionTick) { Perms.snapshot(context) }
    val revision = AppGraph.settings.revision.collectAsStateWithLifecycle().value
    val confirmed = remember(revision) { AppGraph.settings.backgroundConfirmed }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        permissionTick++
        onPermissionChanged()
    }

    val localized = AppLanguage.translate(guide.steps)
    val brandDetails = remember(localized) {
        localized.split('\n').filter { it.isNotBlank() }.map { line ->
            val trimmed = line.trim()
            STEP_PATTERN.matchEntire(trimmed)?.groupValues?.get(2) ?: trimmed
        }
    }
    val batteryDone = backgroundBatteryCheckDone(snapshot)
    val notificationDone = backgroundNotificationCheckDone(snapshot)
    val brandDone = brandDetails.indices.map { index -> stepKey(guide, index) in confirmed }
    val doneStates = listOf(batteryDone, notificationDone) + brandDone
    val total = doneStates.size
    val doneCount = doneStates.count { it }
    val nextIndex = doneStates.indexOfFirst { !it }
    val allDone = doneCount == total

    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(accentColor().copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.BatteryChargingFull,
                    contentDescription = null,
                    tint = accentColor(),
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text("已自动识别本机", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(3.dp))
                Text(
                    DeviceOem.deviceSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            val tint = if (allDone) SystemGreen else accentColor()
            Text(
                "$doneCount / $total",
                style = MaterialTheme.typography.labelMedium,
                color = tint,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(tint.copy(alpha = 0.12f))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "前 2 项自动检测真实权限状态；品牌设置项系统无法读取，设置好后请点「我已完成」确认。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val batteryActions = buildList {
                if (!batteryDone) {
                    if (!snapshot.ignoreBatteryOptimizations) {
                        add(StepChip("去开启", Icons.Rounded.OpenInNew) {
                            Perms.requestIgnoreBatteryOptimizations(context)
                        })
                    } else if (snapshot.backgroundRestricted) {
                        add(StepChip("去设置", Icons.Rounded.OpenInNew) {
                            Perms.openAppDetails(context)
                        })
                    }
                    add(StepChip("电池设置", Icons.Rounded.OpenInNew) {
                        Perms.openBatterySettings(context)
                    })
                }
            }
            PermissionStepCard(
                number = 1,
                title = "电池与后台限制",
                badge = "自动检测",
                statusLines = listOf(
                    StepStatus(
                        "忽略电池优化",
                        if (snapshot.ignoreBatteryOptimizations) "已允许" else "未允许",
                        snapshot.ignoreBatteryOptimizations
                    ),
                    StepStatus(
                        "后台活动限制",
                        if (snapshot.backgroundRestricted) "被限制" else "正常",
                        !snapshot.backgroundRestricted
                    ),
                    StepStatus(
                        "省电模式",
                        if (snapshot.powerSaveMode) "已开启" else "未开启",
                        !snapshot.powerSaveMode
                    )
                ),
                done = batteryDone,
                current = nextIndex == 0,
                actions = batteryActions
            )

            val notificationPermitted = snapshot.postNotifications && snapshot.notificationsEnabled
            val alerting = snapshot.inboxChannelEnabled && snapshot.inboxChannelHigh && snapshot.notificationsAlerting
            val dataOk = !snapshot.backgroundDataRestricted
            val notificationActions = buildList {
                if (!notificationDone) {
                    if (!notificationPermitted) {
                        add(StepChip("去开启", Icons.Rounded.OpenInNew) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !snapshot.postNotifications) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                Perms.openAppNotificationSettings(context)
                            }
                        })
                    }
                    if (!alerting || !notificationPermitted) {
                        add(StepChip("通知设置", Icons.Rounded.OpenInNew) {
                            Perms.openAppNotificationSettings(context)
                        })
                    }
                    if (!dataOk) {
                        add(StepChip("流量设置", Icons.Rounded.OpenInNew) {
                            Perms.openAppDetails(context)
                        })
                    }
                }
            }
            PermissionStepCard(
                number = 2,
                title = "通知与后台联网",
                badge = "自动检测",
                statusLines = listOf(
                    StepStatus(
                        "通知权限",
                        if (notificationPermitted) "已允许" else "未允许",
                        notificationPermitted
                    ),
                    StepStatus(
                        "横幅与响铃",
                        if (alerting) "已开启" else "未开启",
                        alerting
                    ),
                    StepStatus(
                        "后台数据",
                        if (dataOk) "已允许" else "被限制",
                        dataOk
                    )
                ),
                done = notificationDone,
                current = nextIndex == 1,
                actions = notificationActions
            )

            brandDetails.forEachIndexed { index, detail ->
                val done = brandDone[index]
                val action = guide.actions.getOrNull(index) ?: BrandAction.NONE
                val actions = buildList {
                    if (!done) {
                        if (action != BrandAction.NONE) {
                            add(StepChip("去设置", Icons.Rounded.OpenInNew) {
                                runBrandAction(context, action)
                            })
                        }
                        add(StepChip("我已完成", Icons.Rounded.Check) {
                            AppGraph.settings.setBackgroundStepConfirmed(stepKey(guide, index), true)
                        })
                    }
                }
                PermissionStepCard(
                    number = 3 + index,
                    title = null,
                    badge = "手动确认",
                    detail = detail,
                    done = done,
                    current = nextIndex == 2 + index,
                    actions = actions
                )
            }
        }
    }
}

@Composable
private fun PermissionStepCard(
    number: Int,
    title: String?,
    badge: String? = null,
    detail: String? = null,
    statusLines: List<StepStatus> = emptyList(),
    done: Boolean,
    current: Boolean,
    actions: List<StepChip> = emptyList()
) {
    val accent = accentColor()
    val shape = RoundedCornerShape(16.dp)
    val background = when {
        done -> SystemGreen.copy(alpha = 0.08f)
        current -> accent.copy(alpha = 0.10f)
        else -> fillColor().copy(alpha = 0.78f)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .then(if (current) Modifier.border(1.dp, accent.copy(alpha = 0.32f), shape) else Modifier)
            .padding(13.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (done) SystemGreen.copy(alpha = 0.16f) else accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                if (done) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = SystemGreen,
                        modifier = Modifier.size(14.dp)
                    )
                } else {
                    Text(
                        number.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                if (current || badge != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (current) {
                            StepTag("下一步", accent, accent.copy(alpha = 0.12f))
                        }
                        if (badge != null) {
                            StepTag(badge, mutedTextColor(), fillColor())
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                if (title != null) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(3.dp))
                }
                if (statusLines.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        statusLines.forEach { line ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusDot(
                                    if (line.ok) SystemGreen else SystemOrange,
                                    size = 6.dp
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    line.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    line.value,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (line.ok) SystemGreen else SystemOrange
                                )
                            }
                        }
                    }
                    if (detail != null) Spacer(Modifier.height(5.dp))
                }
                if (detail != null) {
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 19.sp
                    )
                }
                if (done) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = SystemGreen,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "已完成",
                            style = MaterialTheme.typography.labelMedium,
                            color = SystemGreen
                        )
                    }
                } else if (actions.isNotEmpty()) {
                    Spacer(Modifier.height(9.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        actions.forEach { chip ->
                            PermissionActionChip(chip.label, chip.icon, chip.onClick)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepTag(text: String, color: Color, background: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(background)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    )
}

@Composable
private fun PermissionActionChip(label: String, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accentColor().copy(alpha = 0.12f))
            .bounceClick(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = accentColor(),
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = accentColor()
        )
    }
}

private fun runBrandAction(context: Context, action: BrandAction) {
    when (action) {
        BrandAction.OPEN_AUTO_START -> Perms.openAutoStart(context)
        BrandAction.OPEN_APP_DETAILS -> Perms.openAppDetails(context)
        BrandAction.OPEN_BATTERY_SETTINGS -> Perms.openBatterySettings(context)
        BrandAction.OPEN_WIFI_SETTINGS -> Perms.openWifiSettings(context)
        BrandAction.NONE -> Unit
    }
}

private fun stepKey(guide: VendorGuide, index: Int): String = "${guide.vendor.name}:$index"

/** 把所有品牌的后台设置步骤平铺在折叠区里。 */
@Composable
fun VendorGuideList() {
    Column(Modifier.padding(start = 2.dp, end = 2.dp, top = 2.dp, bottom = 16.dp)) {
        VENDOR_GUIDES.forEachIndexed { index, guide ->
            if (index > 0) Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    guide.name,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (guide.vendor == DeviceOem.vendor) {
                    Text(
                        "本机",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor(),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(accentColor().copy(alpha = 0.10f))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            VendorSteps(guide.steps)
        }
    }
}

private val STEP_PATTERN = Regex("^(\\d+)[.、]\\s*(.+)$")

/** 把「1. xxx」形式的步骤拆成编号圆点 + 说明，翻译后仍按行拆分。 */
@Composable
private fun VendorSteps(steps: String) {
    val localized = AppLanguage.translate(steps)
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        localized.split('\n').filter { it.isNotBlank() }.forEach { line ->
            val match = STEP_PATTERN.matchEntire(line.trim())
            if (match != null) {
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(accentColor().copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            match.groupValues[1],
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor(),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.width(9.dp))
                    Text(
                        match.groupValues[2],
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 19.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Text(
                    line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 19.sp
                )
            }
        }
    }
}
