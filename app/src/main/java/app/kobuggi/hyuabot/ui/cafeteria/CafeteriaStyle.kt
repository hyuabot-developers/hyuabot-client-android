package app.kobuggi.hyuabot.ui.cafeteria

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// 학식 화면 · 정보 시트가 함께 쓰는 치수와 문자열 매핑.

/** 화면 좌우 여백. */
internal val CafeteriaGutter = 20.dp

/** 최소 터치 영역. */
internal val CafeteriaTouch = 48.dp

internal val CafeteriaCardRadius = 16.dp

/** 숫자 폭을 고정하는 OpenType 기능(날짜 · 시각 · 가격이 흔들리지 않게). */
internal const val TABULAR_NUMBERS = "tnum"

/** 식당 seq → 식당 이름 문자열. 모르는 번호는 학생회관 이름을 쓴다(기존 동작). */
@StringRes
fun cafeteriaNameRes(seq: Int): Int = when (seq) {
    2 -> R.string.cafeteria_2
    4 -> R.string.cafeteria_4
    6 -> R.string.cafeteria_6
    7 -> R.string.cafeteria_7
    8 -> R.string.cafeteria_8
    11 -> R.string.cafeteria_11
    12 -> R.string.cafeteria_12
    13 -> R.string.cafeteria_13
    14 -> R.string.cafeteria_14
    15 -> R.string.cafeteria_15
    else -> R.string.cafeteria_1
}

@StringRes
internal fun statusLabelRes(status: CafeteriaCardStatus): Int = when (status) {
    CafeteriaCardStatus.Open -> R.string.cafeteria_status_open
    CafeteriaCardStatus.ClosingSoon -> R.string.cafeteria_status_closing_soon
    CafeteriaCardStatus.BeforeOpen -> R.string.cafeteria_status_soon
    CafeteriaCardStatus.Closed -> R.string.cafeteria_status_closed
}

@Composable
@ReadOnlyComposable
internal fun currentLocale(): Locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()

/** [patternRes] 날짜 형식으로 [date]를 적는다. 날짜 · 언어 · 형식이 그대로면 다시 만들지 않는다. */
@Composable
internal fun rememberDateText(date: LocalDate, patternRes: Int = R.string.cafeteria_full_date_pattern): String {
    val locale = currentLocale()
    val pattern = stringResource(patternRes)
    return remember(date, locale, pattern) { date.format(DateTimeFormatter.ofPattern(pattern, locale)) }
}
