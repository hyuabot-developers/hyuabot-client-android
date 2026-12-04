package app.kobuggi.hyuabot.ui.common.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** fontScale이 이 값 이상이면 큰 글자 배치로 바꾼다(DevRules). */
private const val LARGE_FONT_SCALE = 1.3f

@Composable
@ReadOnlyComposable
internal fun isLargeFont(): Boolean = LocalConfiguration.current.fontScale >= LARGE_FONT_SCALE

/** 시간표 목록 아래 여백: 40 + 내비게이션 바 높이(3버튼 내비에서도 마지막 줄이 바에 가리지 않게). 버스 · 셔틀 · 전철 시간표 공통. */
@Composable
internal fun timetableBottomPadding(): Dp = 40.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/**
 * 시간표 요일 칸 라벨: '평일' 14/20 B(한 줄 고정) + 6 + '36회' 12/16(좁으면 줄바꿈). [countText]가 null이면 이름만 보인다.
 * 버스·셔틀 시간표가 같이 쓴다.
 */
@Composable
internal fun TimetableDayLabel(text: String, countText: String?, selected: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            maxLines = 1,
            softWrap = false,
        )
        if (countText != null) {
            Text(
                countText,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = LocalContentColor.current.copy(alpha = if (selected) 1f else 0.8f),
                maxLines = 2,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}
