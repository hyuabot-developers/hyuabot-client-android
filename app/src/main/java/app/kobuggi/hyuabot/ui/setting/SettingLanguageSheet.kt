package app.kobuggi.hyuabot.ui.setting

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.sheetTitle

/** Android 12 이하에서만 쓰는 앱 안 언어 시트. 13+는 시스템 앱 언어 화면으로 보낸다. */
enum class AppLanguage(val code: String, val tag: String, val native: String, val localized: Int, val analyticsName: String) {
    Korean("ko", "ko-KR", "한국어", R.string.language_korean, "korean"),
    English("en", "en-US", "English", R.string.language_english, "english"),
    Japanese("ja", "ja-JP", "日本語", R.string.language_japanese, "japanese"),
    Chinese("zh", "zh-CN", "中文", R.string.language_chinese, "chinese"),
}

/** 시트 공통 규칙: 바탕 surfaceContainer · 위 모서리 28 · 핸들 32×4 · 안쪽 묶음은 sheetCard. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageSheet(currentCode: String, onSelect: (AppLanguage) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        dragHandle = { SheetDragHandle() },
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 34.dp)) {
            Text(
                stringResource(R.string.language_settings),
                style = MaterialTheme.typography.sheetTitle,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.setting_language_sheet_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Column(
                modifier = Modifier
                    .padding(top = 16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(LocalHyuabotColors.current.sheetCard)
                    .selectableGroup(),
            ) {
                AppLanguage.entries.forEach { language ->
                    val selected = language.code == currentCode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(language) })
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioMark(selected)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                language.native,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
                            )
                            Text(
                                stringResource(language.localized),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
