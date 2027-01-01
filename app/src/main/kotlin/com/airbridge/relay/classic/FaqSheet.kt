package com.airbridge.relay.classic

import com.airbridge.relay.ui.SubpageHeader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class FaqItem(val question: String, val answer: String)

private data class FaqSection(val title: String, val items: List<FaqItem>)

/** 常见问题解答弹层：按「发送与转发」「接收与通知」分组，每条给出对应解法。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FaqSheet(onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sections = remember {
        listOf(
            FaqSection(
                title = "发送与转发",
                items = listOf(
                    FaqItem(
                        question = "消息一直显示待发送，接收端收不到",
                        answer = "先到通道页确认至少启用了一个通道，测试发送成功会自动保存并启用。多个通道需要全部成功才算已发送，可在日志里查看已送达的通道和失败原因；同时确认没有暂停转发。"
                    ),
                    FaqItem(
                        question = "锁屏后不转发，亮屏才补发",
                        answer = "到首页「后台保活与放行」按本机品牌逐项放行：忽略电池优化、允许后台活动和自启动、关闭省电模式与睡眠待机、打开锁屏保持网络，并在最近任务里锁定 AirBridge。"
                    ),
                    FaqItem(
                        question = "锁屏收到的验证码变成星号或看不到验证码",
                        answer = "锁屏显示星号是系统的验证码保护，按品牌关闭或改用短信通道：\n" +
                            "小米 / 红米：短信 App → 设置 → 短信智能识别 → 关闭「锁屏时屏蔽验证码」；手机管家 → 授权管理 → 应用权限管理 → AirBridge → 短信 → 打开「通知类短信」。\n" +
                            "华为 / 荣耀：信息 → 更多 → 设置 → 关闭「验证码安全保护」；并在应用权限里允许 AirBridge 读取和接收短信。\n" +
                            "OPPO / 一加 / realme：信息 → 右上角三点 → 设置 → 隐私保护 → 关闭「验证码安全保护」。\n" +
                            "vivo / iQOO：信息 → 右上角三点 → 设置 → 隐私保护 → 关闭「验证码安全保护」。\n" +
                            "三星：设置 → 锁定屏幕 → 通知 → 选择「显示内容」；信息 → 设置 → 通知 → 关闭锁屏隐藏内容。\n" +
                            "魅族：信息 → 设置 → 关闭锁屏隐藏验证码或验证码安全保护；并在权限里允许 AirBridge 读取和接收短信。\n" +
                            "原生 Android / Pixel：Android 15 起系统会隐藏含验证码的通知内容，无法关闭；请保留短信权限，AirBridge 会用短信通道转发。\n" +
                            "iPhone（Bark）：设置 → 通知 → Bark → 显示预览选「始终」，并打开锁屏通知、横幅和时间敏感。\n" +
                            "通用：确认 AirBridge 已允许读取与接收短信，并按首页「后台保活与放行」放行后台。"
                    ),
                    FaqItem(
                        question = "普通短信能转发，验证码短信收不到或转发不了",
                        answer = "普通短信能转发、验证码短信不行，通常是系统的「验证码安全保护」把验证码当成敏感短信，拦截第三方 App 读取或脱敏了内容。请按品牌关闭后再试：\n" +
                            "小米 / 红米（MIUI / HyperOS）：短信 App → 设置 → 短信智能识别 → 关闭「锁屏时屏蔽验证码」等验证码保护；手机管家 → 授权管理 → 应用权限管理 → AirBridge → 短信 → 允许「通知类短信」；再确认 AirBridge 已授予「接收短信」权限。\n" +
                            "华为 / 荣耀：信息 → 更多 → 设置 → 关闭「验证码安全保护」；设置 → 应用 → 权限 → AirBridge → 短信 → 允许读取和接收短信。\n" +
                            "OPPO / 一加 / realme：信息 → 右上角三点 → 设置 → 隐私保护 → 关闭「验证码安全保护」；应用权限里允许 AirBridge 读取短信。\n" +
                            "vivo / iQOO：信息 → 右上角三点 → 设置 → 隐私保护 → 关闭「验证码安全保护」；i管家 → 应用管理 → 权限管理 → AirBridge → 短信 → 允许。\n" +
                            "三星：信息 → 设置 → 通知 → 关闭锁屏隐藏内容；应用权限里允许 AirBridge 读取短信。\n" +
                            "魅族：信息 → 设置 → 关闭「锁屏隐藏验证码」或「验证码安全保护」。\n" +
                            "原生 Android / Pixel：Android 15 起系统会隐藏含验证码的通知，无法关闭；请保留短信权限，AirBridge 会通过短信通道读取原文。\n" +
                            "最后到 AirBridge「状态 → 运行状况」确认短信权限已授予，并在「规则 → 短信过滤」检查排除词和「只转发验证码短信」开关是否符合预期。"
                    ),
                    FaqItem(
                        question = "呼叫转移设置失败或提示 MMI 无效",
                        answer = "确认 SIM 卡已开通呼叫转移业务；号码填写 11 位本地手机号；双卡时选对通话卡。失败后按提示在系统拨号盘确认，或到系统设置 → 网络与通话 → 呼叫转移手动开启，并先关闭已有冲突的转移。"
                    ),
                    FaqItem(
                        question = "通知或短信没有触发转发",
                        answer = "到首页确认监听开关和对应的转发类型已开启，并已授予通知使用权、短信和电话权限；再到规则页检查关键词、App 白名单和免打扰时段是否把它过滤掉了。"
                    ),
                    FaqItem(
                        question = "局域网传输一直连不上",
                        answer = "让两台手机连接同一个 Wi-Fi，或其中一台开热点；关闭路由器的 AP 隔离和访客网络，关闭 VPN 或代理后重试；也可以直接用二维码配对。"
                    ),
                    FaqItem(
                        question = "通知里的图片或动图怎么转发？",
                        answer = "通知附带图片时会自动提取并随消息转发：ntfy 作为附件发送（支持 GIF 动图），Telegram 发送图片或动图，邮箱作为附件，企业微信补发静态图片，自定义 Webhook 在 JSON 的 image 字段里携带 base64。Bark、飞书、钉钉和电脑端暂不支持直接显示图片，会在正文标注 [图片]；接收端 AirBridge 可在消息列表和详情里查看图片，打开详情可播放 GIF 动图。"
                    )
                )
            ),
            FaqSection(
                title = "接收与通知",
                items = listOf(
                    FaqItem(
                        question = "接收端有记录但不弹出通知",
                        answer = "确认已授予通知权限并打开系统通知总开关；在系统通知设置里打开横幅、锁屏通知和响铃，不要把「接收消息」渠道设为静音或低重要性。接收页会提示并可直接跳转通知设置。"
                    ),
                    FaqItem(
                        question = "接收端只有打开 App 才收到推送，锁屏或切后台收不到",
                        answer = "接收端靠前台服务维持 ntfy 连接，锁屏或切到后台后如果后台被系统冻结或清理，连接就会断开，重新打开 App 才会恢复。请到接收页「后台保活与放行」按本机品牌逐项开启：忽略电池优化、允许后台活动和自启动、关闭省电模式与睡眠待机、打开锁屏保持网络，并在最近任务里锁定 AirBridge。接收端建议不要开启「隐藏前台通知」，同时确认已授予通知权限并允许横幅、锁屏通知和响铃。"
                    ),
                    FaqItem(
                        question = "Bark 收到的内容只有 title / body",
                        answer = "Bark 通道只需填写 App 首页的 Device Key，整条推送地址会自动提取 Key；服务器地址留空或只填 https://api.day.app。不要把带占位符的完整地址填进服务器地址，也不要和自定义 Webhook 混用。"
                    ),
                    FaqItem(
                        question = "接收时一直显示连接失败或掉线",
                        answer = "检查服务器地址和 Topic 是否与发送端一致，是否误填了 Access Token；切换网络或飞行模式后会自动重连。部分服务器需要 https / wss，公共 ntfy.sh 不需要填写 Token。"
                    ),
                    FaqItem(
                        question = "想重新选择发送端或接收端，或者彻底重来",
                        answer = "到设置 → 引导与重置：「重走引导」只重新选择角色并检查配置，保留已有数据；「恢复出厂设置」会清除所有设置、记录和权限并退出，重新打开即进入首次引导。"
                    )
                )
            )
        )
    }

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
                .fillMaxHeight(0.9f)
                .padding(horizontal = 24.dp)
                .padding(bottom = 26.dp)
        ) {
            SubpageHeader("常见问题解答", onDismiss, "转发失败、收不到通知、后台掉线等常见情况")

            Spacer(Modifier.height(16.dp))
            Hairline()
            Spacer(Modifier.height(2.dp))

            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                var index = 1
                sections.forEach { section ->
                    Spacer(Modifier.height(16.dp))
                    SectionCaption(section.title)
                    Spacer(Modifier.height(8.dp))
                    section.items.forEach { item ->
                        FaqCard(item, index)
                        index++
                        Spacer(Modifier.height(8.dp))
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .revealOnEnter(6)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accentColor().copy(alpha = 0.08f))
                        .padding(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Rounded.Info,
                        contentDescription = null,
                        tint = accentColor(),
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        "没有找到你要的答案？可以在设置页下方「期望功能」里反馈，或到 GitHub 提交 Issue。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 19.sp
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(14.dp))
            GlassButton(
                text = "知道了",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Rounded.Check
            )
        }
    }
}

@Composable
private fun FaqCard(item: FaqItem, index: Int) {
    Column(
        Modifier
            .fillMaxWidth()
            .revealOnEnter(index)
            .clip(RoundedCornerShape(16.dp))
            .background(fillColor().copy(alpha = 0.55f))
            .padding(horizontal = 14.dp, vertical = 13.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            QaBadge("Q", accentColor(), accentColor().copy(alpha = 0.14f))
            Spacer(Modifier.width(10.dp))
            Text(
                item.question,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 1.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        Hairline(start = 32.dp)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Top) {
            QaBadge("A", SystemGreen, SystemGreen.copy(alpha = 0.16f))
            Spacer(Modifier.width(10.dp))
            Text(
                item.answer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp,
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 1.dp)
            )
        }
    }
}

@Composable
private fun QaBadge(letter: String, tint: Color, bg: Color) {
    Box(
        Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            letter,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = FontWeight.Bold,
            localize = false
        )
    }
}
