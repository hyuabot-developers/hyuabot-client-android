package app.kobuggi.hyuabot.ui.setting

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors

/**
 * 섹션 머리: 13/18 B · 자간 0.02em · secondary (위 28 · 아래 8).
 * 좌우 기본 20. 카드 위에 놓는 머리는 [cardInset]=true 로 카드 모서리 곡선 안쪽(12)만큼 더 들여 32, 아래 간격은 6.
 */
@Composable
internal fun SectionHeader(title: String, modifier: Modifier = Modifier, cardInset: Boolean = false) {
    val side = if (cardInset) 32.dp else 20.dp
    val bottom = if (cardInset) 6.dp else 8.dp
    Text(
        title,
        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.02.em),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = side, end = side, top = 28.dp, bottom = bottom)
            .semantics { heading() },
    )
}

/** 묶음 카드: r16 · surfaceContainerLow · 좌우 20. 행은 [SettingRow]. */
@Composable
internal fun SettingsCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) { content() }
}

/** 아이콘 타일: 32 r9 · brandTint · 아이콘 18 brand. */
@Composable
internal fun IconTile(icon: ImageVector, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(32.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(LocalHyuabotColors.current.brandTint),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
    }
}

/**
 * 설정 한 행: 앞 16 · 타일 32 · 간격 12 · 글자 영역(위에 1dp 구분선, 글자 시작부터) · 뒤 16.
 * 보이는 높이 최소 44(부제가 있으면 60). [content]는 가로 Row 안에 놓인다.
 */
@Composable
internal fun SettingRow(
    icon: ImageVector,
    first: Boolean,
    modifier: Modifier = Modifier,
    tall: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val separator = MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (tall) 60.dp else 44.dp)
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconTile(icon)
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = if (tall) 60.dp else 44.dp)
                .then(
                    if (first) {
                        Modifier
                    } else {
                        Modifier.drawBehind { drawLine(separator, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx()) }
                    },
                )
                .padding(end = 16.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

/** 행 끝 외부 링크 표시 ↗ (14 · tertiary · 장식). */
@Composable
internal fun ExternalMark() {
    Icon(
        SettingIcons.ArrowUpRight,
        contentDescription = null,
        tint = LocalHyuabotColors.current.iconTertiary,
        modifier = Modifier.size(14.dp).clearAndSetSemantics {},
    )
}

/** M3 RadioButton 모양: 20 원 · 테두리 2 · 선택 시 안쪽 점 10. 장식이라 누름은 부모가 받는다. */
@Composable
internal fun RadioMark(selected: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val color = if (selected) scheme.primary else scheme.outline
    Box(
        modifier = modifier.size(20.dp).border(2.dp, color, CircleShape).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(10.dp).clip(CircleShape).background(color))
    }
}

/** 시트 드래그 핸들: 32×4 r2 outline · 위 16 · 아래 16. */
@Composable
internal fun SheetDragHandle() {
    Box(Modifier.padding(top = 16.dp, bottom = 16.dp)) {
        Box(
            Modifier
                .size(width = 32.dp, height = 4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.outline),
        )
    }
}
