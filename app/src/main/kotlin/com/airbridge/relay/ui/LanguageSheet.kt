package com.airbridge.relay.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.airbridge.relay.i18n.AppLanguage

/** 设置页的语言选择弹层：列出常见语言，点一下就切换。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageSheet(
    current: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedCode = AppLanguage.normalize(current)
    ModalBottomSheet(
        scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = .23f),
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetColor(),
        shape = SheetShape,
        dragHandle = { SheetHandle() }
    ) {
        SettingsSheetBody(
            title = "选择语言",
            subtitle = "界面会立即切换到所选语言",
            onBack = onDismiss,
            modifier = signalSheetModifier()
        ) {
            Spacer(Modifier.height(18.dp))
            GlassCard(padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                AppLanguage.options.forEachIndexed { index, option ->
                    val selected = option.code == selectedCode
                    SurfaceRow(onClick = { onSelect(option.code) }) {
                        Text(
                            option.nativeName,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (selected) accentColor() else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                            localize = false
                        )
                        if (selected) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = accentColor(),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    if (index < AppLanguage.options.lastIndex) Hairline(start = 4.dp)
                }
            }
        }
    }
}
