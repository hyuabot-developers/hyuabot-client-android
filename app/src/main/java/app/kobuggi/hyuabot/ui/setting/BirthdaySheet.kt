package app.kobuggi.hyuabot.ui.setting

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import kotlinx.coroutines.launch

/**
 * 12월 12일 개발자 생일 공지 (ModalBottomSheet).
 *
 * @param year 올해(Asia/Seoul). 본문의 '남은 {연도}년'에 쓴다.
 * @param onDismiss 닫기 버튼 · scrim · 아래로 끌기 · 뒤로 모두 여기로 오고, '올해는 다시 보지 않기' 체크 값을 함께 넘긴다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BirthdaySheet(
    year: Int,
    onDismiss: (doNotShowAgain: Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var doNotShow by rememberSaveable { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = { onDismiss(doNotShow) },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = scheme.surfaceContainer,
        tonalElevation = 0.dp,
        dragHandle = { SheetDragHandle() },
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = 34.dp)) {
            Text(
                stringResource(R.string.dialog_title),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.2).sp),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 9.dp).semantics { heading() },
            )
            BirthdayHero()
            Text(
                stringResource(R.string.birthday_body, year),
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp),
            )
            Row(
                modifier = Modifier
                    .padding(start = 8.dp, end = 8.dp, top = 16.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .toggleable(
                        value = doNotShow,
                        role = Role.Checkbox,
                        onValueChange = {
                            doNotShow = it
                        },
                    )
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Checkbox(
                    checked = doNotShow,
                    onCheckedChange = null,
                    colors = CheckboxDefaults.colors(
                        checkedColor = scheme.primary,
                        uncheckedColor = scheme.outline,
                        checkmarkColor = scheme.onPrimary,
                    ),
                )
                Text(stringResource(R.string.do_not_show_again_this_year), style = MaterialTheme.typography.bodyLarge)
            }
            Button(
                onClick = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss(doNotShow) } },
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp).fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
            ) {
                Text(stringResource(R.string.close), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** 히어로: 높이 92 · r20 · brandDeep · 케이크 타일 52 r14 + 문구 18/24 B 흰색. */
@Composable
private fun BirthdayHero() {
    val colors = LocalHyuabotColors.current
    Row(
        modifier = Modifier
            .padding(start = 20.dp, end = 20.dp, top = 16.dp)
            .fillMaxWidth()
            .heightIn(min = 92.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.brandDeep)
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.14f))
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            Icon(HyuabotIcons.Cake, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset(x = 24.dp, y = 9.dp)
                    .size(width = 5.dp, height = 7.dp)
                    .clip(RoundedCornerShape(50))
                    .background(colors.accent),
            )
        }
        Text(
            stringResource(R.string.birthday_hero),
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 24.sp, lineBreak = LineBreak.Heading),
            color = Color.White,
            modifier = Modifier.weight(1f),
        )
    }
}
