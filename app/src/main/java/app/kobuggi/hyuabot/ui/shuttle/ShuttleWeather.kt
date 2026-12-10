package app.kobuggi.hyuabot.ui.shuttle

import androidx.compose.runtime.Immutable
import app.kobuggi.hyuabot.service.time.CampusTime
import java.time.ZonedDateTime
import kotlin.math.roundToInt

/**
 * 셔틀 상단바 날씨 표시("☁ 4° · 비"). 공지 줄 대신 상단바 빈 자리에 둬 목록 높이를 차지하지 않는다.
 * 틱마다 새로 만들어도 값이 같으면 상단바가 다시 그려지지 않도록 @Immutable(봉인 인터페이스는 기본이 불안정).
 */
@Immutable
internal data class ShuttleWeather(
    val condition: Condition,
    val precipitation: Precipitation,
    /** 반올림한 현재 기온. */
    val temperature: Int?,
    /** 맑음 · 구름 많음인 밤에는 해 대신 달을 그린다. */
    val isNight: Boolean,
) {
    enum class Condition(val raw: String) {
        Clear("CLEAR"), MostlyCloudy("MOSTLY_CLOUDY"), Cloudy("CLOUDY"), Rain("RAIN"), Sleet("SLEET"), Snow("SNOW");

        val isPrecipitation: Boolean get() = this == Rain || this == Sleet || this == Snow

        companion object {
            fun from(raw: String?): Condition? = entries.firstOrNull { it.raw == raw }
        }
    }

    /** 강수를 어떻게 읽을지. 상단바는 종류만, 접근성 설명은 시각까지 읽는다. */
    @Immutable
    sealed interface Precipitation {
        /** 맑음 · 흐림: 알릴 것 없음. */
        data object None : Precipitation

        /** 지금 오는 중. */
        data object Now : Precipitation

        /** [hour]시(서울)부터 올 예정. */
        data class StartsAt(val hour: Int) : Precipitation

        /** 오늘 예보는 있지만 보여 줄 시작 시각이 없음. */
        data object Expected : Precipitation
    }

    /** 비 · 진눈깨비 · 눈은 강조색, 맑음 · 흐림은 조용한 회색. */
    val isEmphasized: Boolean get() = precipitation != Precipitation.None
}

internal object ShuttleWeatherLogic {
    /** 만료됐거나 보여 줄 것이 없으면 null. 서버는 만료된 값을 주지 않지만 폴링 사이에 만료를 넘길 수 있다. */
    @Suppress("LongParameterList")
    fun make(
        expiresAt: ZonedDateTime,
        currentTemperature: Double?,
        currentPrecipitationType: String?,
        primaryCondition: String,
        precipitationStartAt: ZonedDateTime?,
        precipitationType: String,
        now: ZonedDateTime,
    ): ShuttleWeather? {
        if (!expiresAt.isAfter(now)) return null
        val temperature = currentTemperature?.roundToInt()
        val night = now.withZoneSameInstant(CampusTime.ZONE).hour.let { it < 6 || it >= 18 }
        fun weather(condition: ShuttleWeather.Condition, precipitation: ShuttleWeather.Precipitation) =
            ShuttleWeather(condition, precipitation, temperature, night)

        val current = ShuttleWeather.Condition.from(currentPrecipitationType)
        if (current != null && current.isPrecipitation) return weather(current, ShuttleWeather.Precipitation.Now)
        val forecast = ShuttleWeather.Condition.from(precipitationType)
        if (forecast != null && forecast.isPrecipitation && precipitationStartAt != null && precipitationStartAt.isAfter(now)) {
            val hour = precipitationStartAt.withZoneSameInstant(CampusTime.ZONE).hour
            return weather(forecast, ShuttleWeather.Precipitation.StartsAt(hour))
        }
        // 모르는 상태는 중립 구름 아래 기온만 보인다.
        val primary = ShuttleWeather.Condition.from(primaryCondition)
            ?: return if (temperature == null) null else weather(ShuttleWeather.Condition.Cloudy, ShuttleWeather.Precipitation.None)
        return weather(primary, if (primary.isPrecipitation) ShuttleWeather.Precipitation.Expected else ShuttleWeather.Precipitation.None)
    }
}
