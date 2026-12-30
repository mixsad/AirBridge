package com.airbridge.relay.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Smartphone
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.airbridge.relay.BuildConfig
import com.airbridge.relay.core.AppGraph
import com.airbridge.relay.core.DeviceSignature
import com.airbridge.relay.data.DeviceTagOptions
import com.airbridge.relay.i18n.AppLanguage
import com.airbridge.relay.util.DeviceOem

/** 设备信息弹层：选择转发消息末尾附带哪些设备信息，并实时预览通知里的样子。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeviceTagSheet(revision: Long, onDismiss: () -> Unit) {
    val options = remember(revision) { AppGraph.settings.deviceTag }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun update(block: (DeviceTagOptions) -> DeviceTagOptions) {
        AppGraph.settings.updateDeviceTag(block)
    }

    ModalBottomSheet(
        scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = .23f),
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetColor(),
        shape = SheetShape,
        dragHandle = { SheetHandle() }
    ) {
        SettingsSheetBody(
            title = "设备信息",
            subtitle = "让主力机认出发消息的是哪一台备用机",
            onBack = onDismiss,
            modifier = signalSheetModifier()
        ) {
            Spacer(Modifier.height(16.dp))
            Text(
                "通知预览",
                style = MaterialTheme.typography.labelMedium,
                color = mutedTextColor()
            )
            Spacer(Modifier.height(8.dp))
            DevicePreview(
                previewTag = DeviceSignature.tagLine(
                    options = options.copy(enabled = true),
                    model = DeviceOem.deviceModel.ifBlank { "Android" },
                    systemParts = listOf(DeviceOem.osLabel, DeviceOem.androidLabel),
                    appVersion = BuildConfig.VERSION_NAME,
                    localize = AppLanguage::translate
                ),
                showTag = options.enabled
            )

            Spacer(Modifier.height(20.dp))
            Text(
                "显示内容",
                style = MaterialTheme.typography.labelMedium,
                color = mutedTextColor()
            )
            Spacer(Modifier.height(8.dp))
            GlassCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                DeviceOptionRow(
                    icon = Icons.Rounded.Smartphone,
                    title = "附带设备信息",
                    subtitle = "在转发消息末尾附上这台备用机的信息",
                    checked = options.enabled,
                    onChange = { value -> update { it.copy(enabled = value) } }
                )
                AnimatedVisibility(visible = options.enabled) {
                    Column {
                        Hairline(start = 30.dp)
                        DeviceOptionRow(
                            icon = Icons.Rounded.Android,
                            title = "系统版本",
                            subtitle = "在机型后面附上系统版本",
                            checked = options.showSystem,
                            onChange = { value -> update { it.copy(showSystem = value) } }
                        )
                        Hairline(start = 30.dp)
                        DeviceOptionRow(
                            icon = Icons.Rounded.Build,
                            title = "App 版本",
                            subtitle = "在末尾附上 AirBridge 版本号",
                            checked = options.showApp,
                            onChange = { value -> update { it.copy(showApp = value) } }
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accentColor().copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Smartphone,
                        contentDescription = null,
                        tint = accentColor(),
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("当前设备", style = MaterialTheme.typography.labelSmall, color = mutedTextColor())
                    Spacer(Modifier.height(2.dp))
                    Text(
                        DeviceOem.deviceSummary,
                        style = MaterialTheme.typography.bodySmall,
                        localize = false,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                "修改后立即生效，只影响之后发送的消息。",
                style = MaterialTheme.typography.labelSmall,
                color = mutedTextColor()
            )
            Spacer(Modifier.height(12.dp))
            GlassButton(
                text = "恢复默认",
                onClick = { update { DeviceTagOptions() } },
                modifier = Modifier.fillMaxWidth(),
                primary = false,
                icon = Icons.Rounded.Refresh
            )
        }
    }
}

@Composable
private fun DeviceOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (checked) accentColor() else mutedTextColor(),
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(1.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        GlassSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun DevicePreview(previewTag: String?, showTag: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(fillColor())
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accentColor().copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Sms,
                    contentDescription = null,
                    tint = accentColor(),
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("短信 · 138 0013 8000", style = MaterialTheme.typography.titleSmall)
                Text(
                    "AirBridge · 现在",
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedTextColor()
                )
            }
            Text(
                "预览",
                style = MaterialTheme.typography.labelSmall,
                color = accentColor(),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(accentColor().copy(alpha = 0.12f))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        Text("您的验证码是 123456，5 分钟内有效。", style = MaterialTheme.typography.bodyMedium)
        AnimatedVisibility(
            visible = showTag && previewTag != null,
            enter = fadeIn(tween(120)) + expandVertically(tween(160)),
            exit = fadeOut(tween(90)) + shrinkVertically(tween(130))
        ) {
            Box(Modifier.padding(top = 6.dp)) {
                Text(
                    previewTag.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedTextColor(),
                    localize = false
                )
            }
        }
    }
}
