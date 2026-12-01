package app.kobuggi.hyuabot.ui.shuttle

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.kobuggi.hyuabot.R

// 셔틀 화면 · 시트가 함께 쓰는 이름 글자(노선 칩 · 정류장 · 방면 · 다른 교통편). 모델 값은 R 없이 만들고 여기서 문자열 리소스로 바꾼다.

@Composable
internal fun ShuttleChipLabel.text(): String = stringResource(
    when (this) {
        ShuttleChipLabel.Direct -> R.string.shuttle_type_direct
        ShuttleChipLabel.Circular -> R.string.shuttle_type_circular
        ShuttleChipLabel.Jungang -> R.string.shuttle_type_jungang
        ShuttleChipLabel.Terminal -> R.string.shuttle_tab_terminal
        ShuttleChipLabel.Station -> R.string.shuttle_tab_station
        ShuttleChipLabel.Shuttlecock -> R.string.shuttle_type_shuttlecock
        ShuttleChipLabel.Dormitory -> R.string.shuttle_type_dormitory
        ShuttleChipLabel.ShuttlecockFinish -> R.string.shuttle_type_shuttlecock_finishing
    },
)

/** 정류장 칩 · 시트 제목에 쓰는 정류장 이름. */
@Composable
internal fun ShuttleStop.displayName(): String = stringResource(
    when (this) {
        ShuttleStop.DormitoryOut -> R.string.shuttle_tab_dormitory_out
        ShuttleStop.ShuttlecockOut -> R.string.shuttle_tab_shuttlecock_out
        ShuttleStop.Station -> R.string.shuttle_tab_station
        ShuttleStop.Terminal -> R.string.shuttle_tab_terminal
        ShuttleStop.JungangStation -> R.string.shuttle_tab_jungang_station
        ShuttleStop.ShuttlecockIn -> R.string.shuttle_tab_shuttlecock_in
    },
)

/** 방면 이름('한대앞' · '캠퍼스'). 카드 머리와 히어로는 여기에 '방면'을 붙여 쓴다. */
@Composable
internal fun ShuttleDirection.displayName(): String = stringResource(
    when (this) {
        ShuttleDirection.Station -> R.string.shuttle_tab_station
        ShuttleDirection.Terminal -> R.string.shuttle_tab_terminal
        ShuttleDirection.Jungang -> R.string.shuttle_tab_jungang_station
        ShuttleDirection.Campus -> R.string.shuttle_c_campus
    },
)

/** 노선도 · 경유 줄 정류장 이름: '셔틀콕 건너편'은 '건너편'으로 줄인다. 모르는 ID는 그대로. */
@Composable
internal fun shuttleStopName(id: String, short: Boolean = false): String {
    val res = when (id) {
        "dormitory_o", "dormitory_i" -> R.string.shuttle_tab_dormitory_out
        "shuttlecock_o" -> R.string.shuttle_tab_shuttlecock_out
        "station" -> R.string.shuttle_tab_station
        "terminal" -> R.string.shuttle_tab_terminal
        "jungang_stn" -> R.string.shuttle_tab_jungang_station
        "shuttlecock_i" -> if (short) R.string.shuttle_c_stop_short_in else R.string.shuttle_tab_shuttlecock_in
        else -> return id
    }
    return stringResource(res)
}

@Composable
internal fun ShuttleAltLabel.text(): String = stringResource(
    when (this) {
        ShuttleAltLabel.SangnoksuToward -> R.string.shuttle_c_alt_sangnoksu_toward
        ShuttleAltLabel.SangnoksuFrom -> R.string.shuttle_c_alt_sangnoksu_from
        ShuttleAltLabel.Seonganil -> R.string.shuttle_c_alt_seonganil
        ShuttleAltLabel.TechnoPark -> R.string.shuttle_c_alt_techno
        ShuttleAltLabel.Dormitory -> R.string.shuttle_c_alt_dormitory
        ShuttleAltLabel.Shuttlecock -> R.string.shuttle_c_alt_shuttlecock
    },
)
