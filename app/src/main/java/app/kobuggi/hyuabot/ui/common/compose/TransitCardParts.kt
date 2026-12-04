package app.kobuggi.hyuabot.ui.common.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// 버스 · 전철 화면이 함께 쓰는 카드 · 히어로 조각.

/** 카드 안 빈 행(버스 · 전철 공통): 최소 60 · 패딩 16/10 · 13/18 한 줄 가운데, secondary. 구분선은 부르는 쪽이 그린다. */
@Composable
fun CardEmptyLine(text: String) {
    Box(
        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** 히어로 칸의 큰 글자 자리에 숫자 대신 들어가는 말('곧 도착' · '운행 종료'): 32/48, 숫자 줄과 같은 최소 높이 48. */
@Composable
fun HeroWordText(text: String, color: Color) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 32.sp, lineHeight = 48.sp, letterSpacing = (-0.5).sp),
        color = color,
        maxLines = 1,
        modifier = Modifier.heightIn(min = 48.dp),
    )
}
