package com.airbridge.relay.classic

import android.widget.Toast
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneForwarded
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbridge.relay.core.EventType
import com.airbridge.relay.i18n.AppLanguage
import com.airbridge.relay.reply.ReceiverReplySender
import com.airbridge.relay.reply.ReplyProtocol
import com.airbridge.relay.reply.replyErrorText
import com.airbridge.relay.util.TextLinks
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 完整消息详情：来电展示为结构化的来电卡片，短信和通知展示全文、验证码与复制。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageDetailSheet(
    type: EventType,
    title: String,
    body: String,
    code: String?,
    timeMillis: Long,
    note: String? = null,
    imagePath: String? = null,
    imageAnimated: Boolean = false,
    replyId: String? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scroll = rememberScrollState()
    var copiedCode by remember { mutableStateOf(false) }

    LaunchedEffect(copiedCode) {
        if (copiedCode) {
            delay(1_500)
            copiedCode = false
        }
    }

    val call = remember(type, body) {
        if (type == EventType.CALL || type == EventType.MISSED_CALL) parseCallPresentation(body) else null
    }
    val tint = detailTint(type)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetColor(),
        shape = SheetShape,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(scroll)
                .padding(horizontal = 22.dp)
                .padding(bottom = 34.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.revealOnEnter(0)
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tint.copy(alpha = 0.13f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        detailTypeIcon(type),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        detailTypeLabel(type),
                        style = MaterialTheme.typography.labelMedium,
                        color = mutedTextColor()
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        formatDetailTime(timeMillis),
                        style = MaterialTheme.typography.bodySmall,
                        color = mutedTextColor()
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Column(Modifier.revealOnEnter(1)) {
                if (call != null) {
                    CallDetailContent(type = type, call = call)
                } else {
                    val hasImage = imagePath?.let { File(it).exists() } == true
                    Text(title, style = MaterialTheme.typography.headlineSmall)
                    if (hasImage && imagePath != null) {
                        Spacer(Modifier.height(12.dp))
                        EventImageCard(path = imagePath, animateGif = imageAnimated)
                    }
                    val showBody = !hasImage || (body.isNotBlank() && body != "[图片]")
                    if (showBody) {
                        Spacer(Modifier.height(12.dp))
                        DetailPanel {
                            LinkifiedText(
                                text = body,
                                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 27.sp)
                            )
                        }
                    }
                }
            }

            code?.takeIf { it.isNotBlank() }?.let { value ->
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .revealOnEnter(2)
                        .clip(RoundedCornerShape(16.dp))
                        .background(fillColor())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "验证码",
                            style = MaterialTheme.typography.labelSmall,
                            color = mutedTextColor()
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            value,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 4.sp
                            )
                        )
                    }
                    Text(
                        if (copiedCode) "已复制" else "复制",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (copiedCode) SystemGreen else accentColor(),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(accentColor().copy(alpha = 0.12f))
                            .bounceClick {
                                clipboard.setText(AnnotatedString(value))
                                copiedCode = true
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            if (!replyId.isNullOrBlank() && call == null) {
                Spacer(Modifier.height(18.dp))
                ReplyPanel(replyId = replyId, scroll = scroll, modifier = Modifier.revealOnEnter(3))
            }

            Spacer(Modifier.height(18.dp))
            GlassButton(
                text = if (call != null) "复制来电信息" else "复制全文",
                onClick = {
                    clipboard.setText(AnnotatedString(body))
                    Toast.makeText(
                        context.applicationContext,
                        com.airbridge.relay.i18n.AppLanguage.translate(
                            if (call != null) "已复制来电信息" else "已复制全文"
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .revealOnEnter(3),
                icon = Icons.Rounded.ContentCopy
            )

            note?.takeIf { it.isNotBlank() }?.let { text ->
                Spacer(Modifier.height(12.dp))
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedTextColor()
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private const val REPLY_TONE_PENDING = 0
private const val REPLY_TONE_OK = 1
private const val REPLY_TONE_ERROR = 2

/** 远程回复面板：把文字经 ntfy 控制主题发给发送手机，并等待发送手机处理回执。 */
@Composable
private fun ReplyPanel(replyId: String, scroll: ScrollState, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember(replyId) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusTone by remember { mutableStateOf(REPLY_TONE_PENDING) }

    // 状态文案出现时滚到底部，避免被键盘或系统导航条挡住
    LaunchedEffect(status) {
        if (status != null) {
            delay(160)
            scroll.scrollTo(scroll.maxValue)
        }
    }

    val submit: () -> Unit = submit@{
        val body = text.trim()
        if (body.isEmpty() || busy) return@submit
        busy = true
        status = null
        scope.launch {
            val published = ReceiverReplySender.publish(context.applicationContext, replyId, body)
            if (published.isFailure) {
                busy = false
                statusTone = REPLY_TONE_ERROR
                status = AppLanguage.translate("回复发送失败，请检查网络或 ntfy 配置")
                return@launch
            }
            statusTone = REPLY_TONE_PENDING
            status = AppLanguage.translate("已发送，等待发送手机确认…")
            val ack = ReceiverReplySender.awaitAck(published.getOrThrow())
            busy = false
            when {
                ack == null -> {
                    statusTone = REPLY_TONE_ERROR
                    status = AppLanguage.translate("未收到发送手机确认，请检查通知是否仍在")
                }
                ack.ok -> {
                    statusTone = REPLY_TONE_OK
                    status = AppLanguage.translate("已回复")
                    text = ""
                }
                else -> {
                    statusTone = REPLY_TONE_ERROR
                    status = replyErrorText(ack.reason)
                }
            }
        }
    }

    Column(modifier.fillMaxWidth()) {
        Text("回复", style = MaterialTheme.typography.labelMedium, color = mutedTextColor())
        Spacer(Modifier.height(4.dp))
        Text(
            "在发送手机上通过原通知快捷回复",
            style = MaterialTheme.typography.bodySmall,
            color = mutedTextColor()
        )
        Spacer(Modifier.height(10.dp))
        GlassTextField(
            value = text,
            onValueChange = {
                text = it.take(ReplyProtocol.MAX_TEXT_LENGTH)
                status = null
            },
            label = "",
            hint = "输入回复内容…",
            singleLine = false,
            maxLines = 4,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { submit() })
        )
        if (text.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                "${text.length} / ${ReplyProtocol.MAX_TEXT_LENGTH}",
                style = MaterialTheme.typography.labelSmall,
                color = mutedTextColor(),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.End,
                localize = false
            )
        }
        Spacer(Modifier.height(10.dp))
        GlassButton(
            text = if (busy) AppLanguage.translate("发送中…") else AppLanguage.translate("发送回复"),
            onClick = submit,
            enabled = text.isNotBlank() && !busy,
            modifier = Modifier
                .fillMaxWidth()
                .revealOnEnter(4),
            icon = Icons.AutoMirrored.Rounded.Send
        )
        status?.let { value ->
            Spacer(Modifier.height(8.dp))
            Text(
                value,
                style = MaterialTheme.typography.bodySmall,
                color = when (statusTone) {
                    REPLY_TONE_OK -> SystemGreen
                    REPLY_TONE_ERROR -> MaterialTheme.colorScheme.error
                    else -> mutedTextColor()
                }
            )
        }
    }
}

/** 来电详情的结构化展示：大号码 + 一句描述 + 信息面板。 */
@Composable
private fun CallDetailContent(type: EventType, call: CallPresentation) {
    Column(Modifier.fillMaxWidth()) {
        if (!call.contact.isNullOrBlank()) {
            Text(call.contact, style = MaterialTheme.typography.headlineMedium, localize = false)
            Spacer(Modifier.height(4.dp))
            Text(
                call.displayNumber,
                style = MaterialTheme.typography.titleMedium,
                color = mutedTextColor(),
                letterSpacing = 0.6.sp,
                localize = false
            )
        } else {
            Text(
                call.displayNumber,
                style = MaterialTheme.typography.headlineMedium,
                letterSpacing = 0.8.sp,
                localize = false
            )
        }

        val summary = call.summary(type)
        if (summary.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        val rows = buildList {
            call.area?.let { add(CallInfoItem(Icons.Rounded.LocationOn, "归属地", it)) }
            call.time?.let { add(CallInfoItem(Icons.Rounded.Schedule, "来电时间", it)) }
            call.ringDuration?.let { add(CallInfoItem(Icons.Rounded.Timer, "响铃时长", it)) }
            call.contact?.let { add(CallInfoItem(Icons.Rounded.Person, "联系人", it)) }
            call.viaNumber?.let { add(CallInfoItem(Icons.Rounded.Call, "被呼号码", it)) }
            if (call.forwarded) add(CallInfoItem(Icons.Rounded.PhoneForwarded, "呼叫转移", "是"))
        }
        if (rows.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            DetailPanel(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                rows.forEachIndexed { index, item ->
                    CallInfoRow(item.icon, item.label, item.value)
                    if (index < rows.lastIndex) Hairline()
                }
            }
        }
    }
}

private data class CallInfoItem(val icon: ImageVector, val label: String, val value: String)

@Composable
private fun CallInfoRow(icon: ImageVector, label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = accentColor(),
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = mutedTextColor(),
            modifier = Modifier.width(62.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            localize = label != "联系人" && label != "被呼号码"
        )
    }
}

/** 柔和的玻璃信息面板，用来承载正文和来电字段。 */
@Composable
private fun DetailPanel(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = themeMix(0.92f, 0.08f)),
                        fillColor().copy(alpha = themeMix(0.50f, 0.72f))
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = themeMix(0.85f, 0.10f)), shape)
            .padding(padding),
        content = content
    )
}

/** 正文文本，自动识别链接并允许点击打开浏览器。 */
@Composable
fun LinkifiedText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val linkColor = accentColor()
    val annotated = remember(text, linkColor) {
        buildAnnotatedString {
            var cursor = 0
            for (link in TextLinks.find(text)) {
                if (link.start > cursor) append(text.substring(cursor, link.start))
                val listener = object : LinkInteractionListener {
                    override fun onClick(linkAnnotation: LinkAnnotation) {
                        val opened = runCatching { uriHandler.openUri(link.url) }.isSuccess
                        if (!opened) {
                            Toast.makeText(
                                context.applicationContext,
                                com.airbridge.relay.i18n.AppLanguage.translate("没有可用的浏览器"),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
                val annotation = LinkAnnotation.Url(
                    url = link.url,
                    styles = TextLinkStyles(
                        style = SpanStyle(
                            color = linkColor,
                            textDecoration = TextDecoration.Underline
                        )
                    ),
                    linkInteractionListener = listener
                )
                withLink(annotation) {
                    append(text.substring(link.start, link.end))
                }
                cursor = link.end
            }
            if (cursor < text.length) append(text.substring(cursor))
        }
    }
    Text(annotated, style = style, modifier = modifier)
}

@Composable
private fun detailTint(type: EventType): Color = when (type) {
    EventType.MISSED_CALL -> SystemRed
    else -> accentColor()
}

private fun detailTypeIcon(type: EventType): ImageVector = when (type) {
    EventType.SMS -> Icons.Rounded.Sms
    EventType.CALL -> Icons.Rounded.Call
    EventType.MISSED_CALL -> Icons.Rounded.CallEnd
    EventType.TEXT -> Icons.AutoMirrored.Rounded.Send
    EventType.TEST -> Icons.Rounded.Bolt
    EventType.NOTIFICATION -> Icons.Rounded.Notifications
}

private fun detailTypeLabel(type: EventType): String = when (type) {
    EventType.SMS -> "短信"
    EventType.CALL -> "来电"
    EventType.MISSED_CALL -> "未接来电"
    EventType.TEXT -> "文字消息"
    EventType.TEST -> "测试通知"
    EventType.NOTIFICATION -> "通知"
}

private fun formatDetailTime(timestamp: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
