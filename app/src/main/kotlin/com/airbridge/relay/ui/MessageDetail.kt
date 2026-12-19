package com.airbridge.relay.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbridge.relay.core.EventType
import com.airbridge.relay.util.TextLinks
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 完整消息详情：正文可滚动、链接可点、验证码与全文可复制。发送日志和接收记录共用。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageDetailSheet(
    type: EventType,
    title: String,
    body: String,
    code: String?,
    timeMillis: Long,
    note: String? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var copiedCode by remember { mutableStateOf(false) }

    LaunchedEffect(copiedCode) {
        if (copiedCode) {
            delay(1_500)
            copiedCode = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetColor(),
        shape = SheetShape,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 34.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor().copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        detailTypeIcon(type),
                        contentDescription = null,
                        tint = accentColor(),
                        modifier = Modifier.size(20.dp)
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

            Spacer(Modifier.height(16.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall)

            Spacer(Modifier.height(12.dp))
            LinkifiedText(
                text = body,
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 27.sp)
            )

            code?.takeIf { it.isNotBlank() }?.let { value ->
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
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

            Spacer(Modifier.height(18.dp))
            GlassButton(
                text = "复制全文",
                onClick = {
                    clipboard.setText(AnnotatedString(body))
                    Toast.makeText(context.applicationContext, "已复制全文", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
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
                            Toast.makeText(context.applicationContext, "没有可用的浏览器", Toast.LENGTH_SHORT).show()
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

private fun detailTypeIcon(type: EventType): ImageVector = when (type) {
    EventType.SMS -> Icons.Rounded.Sms
    EventType.CALL -> Icons.Rounded.Call
    EventType.MISSED_CALL -> Icons.Rounded.CallEnd
    EventType.TEST -> Icons.Rounded.Bolt
    EventType.NOTIFICATION -> Icons.Rounded.Notifications
}

private fun detailTypeLabel(type: EventType): String = when (type) {
    EventType.SMS -> "短信"
    EventType.CALL -> "来电"
    EventType.MISSED_CALL -> "未接来电"
    EventType.TEST -> "测试通知"
    EventType.NOTIFICATION -> "通知"
}

private fun formatDetailTime(timestamp: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
