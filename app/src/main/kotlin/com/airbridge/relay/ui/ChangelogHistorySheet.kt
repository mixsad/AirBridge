package com.airbridge.relay.ui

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
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.airbridge.relay.BuildConfig
import com.airbridge.relay.feedback.FeedbackSender
import com.airbridge.relay.update.AppChangelog

/** 历史更新日志弹层：按时间倒序展示最近三个版本的更新内容。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangelogHistorySheet(onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val entries = remember { AppChangelog.recent }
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
                .fillMaxHeight(0.86f)
                .padding(horizontal = 24.dp)
                .padding(bottom = 26.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.revealOnEnter(0)
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accentColor().copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.History,
                        contentDescription = null,
                        tint = accentColor(),
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f)) {
                    Text("历史更新日志", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "最近 ${entries.size} 个版本 · 按时间倒序",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Hairline()
            Spacer(Modifier.height(4.dp))

            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                entries.forEachIndexed { index, entry ->
                    val blocks = remember(entry.version) { parseReleaseNotes(entry.notes) }
                    val current = entry.version == BuildConfig.VERSION_NAME
                    Column(
                        Modifier
                            .padding(top = 14.dp)
                            .revealOnEnter(index = index + 1)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "v${entry.version}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            if (current) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "当前版本",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentColor(),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(accentColor().copy(alpha = 0.12f))
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                entry.date,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        ReleaseNotes(blocks)
                    }
                    if (index < entries.lastIndex) {
                        Spacer(Modifier.height(18.dp))
                        Hairline()
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            Spacer(Modifier.height(12.dp))
            Text(
                "查看 GitHub 上的全部更新记录",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .revealOnEnter(index = entries.size + 1)
                    .clip(RoundedCornerShape(10.dp))
                    .bounceClick { uriHandler.openUri("${FeedbackSender.REPO_URL}/releases") }
                    .padding(vertical = 8.dp)
            )
        }
    }
}
