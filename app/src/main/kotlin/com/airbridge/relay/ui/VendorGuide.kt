package com.airbridge.relay.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbridge.relay.i18n.AppLanguage
import com.airbridge.relay.util.DeviceOem
import com.airbridge.relay.util.Vendor

/** 一个品牌的后台保活步骤；steps 用换行分隔，每条以「1. 」编号，便于拆分渲染。 */
data class VendorGuide(val vendor: Vendor, val name: String, val steps: String)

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
            "5. 最近任务下拉 AirBridge 卡片加锁；手机管家 → 清理加速 加入白名单；不要开启「隐藏后台」。"
    ),
    VendorGuide(
        Vendor.HUAWEI,
        "华为 / 荣耀",
        "1. 设置 → 应用和服务 → 应用启动管理 → AirBridge：关闭「自动管理」，打开允许自启动、允许关联启动、允许后台活动。\n" +
            "2. 设置 → 电池 → 更多电池设置：打开「休眠时始终保持网络连接」，关闭省电模式。\n" +
            "3. 设置 → 电池 → 耗电管理 → AirBridge：允许后台活动。\n" +
            "4. 最近任务下拉 AirBridge 卡片加锁；不要开启「隐藏后台」，否则无法锁定。\n" +
            "5. 手机管家 → 清理加速：把 AirBridge 加入白名单。"
    ),
    VendorGuide(
        Vendor.COLOROS,
        "OPPO / 一加 / realme",
        "1. 设置 → 应用 → 应用管理 → AirBridge → 耗电管理：选择「允许完全后台行为」，「耗电异常优化」设为「不优化」。\n" +
            "2. 自启动：ColorOS 15 及以上在 设置 → 应用 → 自启动 打开 AirBridge；旧版在 手机管家 → 权限隐私 → 自启动管理，打开自启动和关联启动。\n" +
            "3. 设置 → 电池 → 省电设置 / 更多电池设置：关闭「睡眠待机优化」和「省电模式」。\n" +
            "4. 最近任务 → 点 AirBridge 卡片右上角「⋮ / 更多」→「锁定」。\n" +
            "5. 手机管家 → 清理加速 加入白名单；不要在最近任务里隐藏 AirBridge。"
    ),
    VendorGuide(
        Vendor.VIVO,
        "vivo / iQOO",
        "1. 设置 → 电池 → 后台耗电管理 → AirBridge：选择「允许后台高耗电」（或「不限制后台耗电」）。\n" +
            "2. 手机管家 / i 管家 → 应用管理 → 权限管理 → 自启动：打开 AirBridge；设置 → 应用与权限 → 权限管理 → 单项权限：允许「悬浮窗」「锁屏显示」「后台弹出界面」。\n" +
            "3. 设置 → 电池 → 省电管理 / 更多设置：关闭「睡眠待机优化 / 睡眠模式」，选均衡或正常模式；不要开超级省电（会熄屏 5 分钟断网）。\n" +
            "4. i 管家 → 流量管理：关闭「省流量模式」。\n" +
            "5. 最近任务下拉 AirBridge 卡片锁定；不要在最近任务里隐藏 AirBridge。"
    ),
    VendorGuide(
        Vendor.SAMSUNG,
        "三星",
        "1. 设置 → 应用程序 → AirBridge → 电池：选择「不受限制」，并打开「允许后台活动」。\n" +
            "2. 设置 → 电池 → 后台使用限制：关闭「让未使用的应用休眠」，把 AirBridge 加入「从不休眠的应用」。\n" +
            "3. 关闭省电模式和自适应省电；设置 → 连接 → WLAN → 高级：如有「休眠时保持 WLAN 连接」请选「始终」。\n" +
            "4. 最近任务 → 点 AirBridge 图标 →「保持打开」。\n" +
            "5. 不要放进「睡眠应用 / 深度睡眠应用」；关闭省流量模式。"
    ),
    VendorGuide(
        Vendor.MEIZU,
        "魅族",
        "1. 设置 → 手机管家 → 隐私权限 → 后台管理：AirBridge 设为「允许后台运行」。\n" +
            "2. 设置 → 手机管家 → 隐私权限 → 自启动管理：打开 AirBridge 自启动。\n" +
            "3. 设置 → 应用管理 → AirBridge → 电池：设为「不优化」；关闭省电模式。\n" +
            "4. 多任务卡片点 AirBridge 图标 →「锁定」。\n" +
            "5. 手机管家 → 清理加速 加入白名单；如有「休眠保持网络连接」请打开。"
    ),
    VendorGuide(
        Vendor.PIXEL,
        "原生 Android / Pixel",
        "1. 设置 → 应用 → AirBridge → 电池：关闭「如果应用未使用则暂停」，打开允许后台使用，并选择「不受限制」。\n" +
            "2. 设置 → 应用 → AirBridge → 流量：打开「允许后台数据使用」，关闭「流量节省程序」对本应用的限制。\n" +
            "3. 设置 → 电池：关闭省电模式；设置 → 网络和互联网 → 数据节省程序：设为关闭。\n" +
            "4. 设置 → WLAN → 高级：如有「休眠时保持 WLAN 连接」请打开。\n" +
            "5. 最近任务里不要划掉 AirBridge，也不要在设置里强制停止它。"
    ),
    VendorGuide(
        Vendor.OTHER,
        "其他安卓",
        "1. 设置 → 应用 → AirBridge → 电池：选择「不限制 / 无限制 / 允许后台活动」。\n" +
            "2. 允许自启动 / 后台启动（不同品牌入口不同，可在设置顶部搜索「自启动」）。\n" +
            "3. 关闭省电模式和睡眠模式；在设置里搜索「保持网络连接 / 休眠联网」，打开锁屏不断网。\n" +
            "4. 最近任务里找到 AirBridge 卡片并锁定（或「更多 → 锁定」、下拉加锁）。\n" +
            "5. 手机管家 / 安全中心 → 清理加速：加入白名单；关闭省流量模式，允许后台数据。"
    )
)

fun currentVendorGuide(): VendorGuide =
    VENDOR_GUIDES.firstOrNull { it.vendor == DeviceOem.vendor } ?: VENDOR_GUIDES.last()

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
