package app.kobuggi.hyuabot.ui.shuttle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons

/** 상단바의 날씨 표시. 누르는 컨트롤이 아니라 날씨를 알려 주는 글이다. 날씨가 없으면 그리지 않는다. */
@Composable
internal fun ShuttleWeatherToken(weather: ShuttleWeather?, modifier: Modifier = Modifier) {
    weather ?: return
    val tint = if (weather.isEmphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val temperature = weather.temperature?.let { stringResource(R.string.shuttle_weather_temperature, it) }
    // 상단바는 종류만("비"). 몇 시부터인지 · 예보인지는 접근성 설명에만 둔다.
    val text = listOfNotNull(temperature, if (weather.isEmphasized) conditionName(weather.condition) else null)
        .takeIf { it.isNotEmpty() }?.joinToString(" · ")
    val description = accessibilityDescription(weather)
    Row(
        modifier = modifier
            .padding(horizontal = 4.dp)
            .testTag("shuttle.weather.token")
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(weather.icon(), contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        if (text != null) {
            Text(
                text,
                color = tint,
                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
        }
    }
}

private fun ShuttleWeather.icon(): ImageVector = when (condition) {
    ShuttleWeather.Condition.Clear -> if (isNight) HyuabotIcons.Bedtime else HyuabotIcons.ClearDay
    ShuttleWeather.Condition.MostlyCloudy -> if (isNight) HyuabotIcons.PartlyCloudyNight else HyuabotIcons.PartlyCloudyDay
    ShuttleWeather.Condition.Cloudy -> HyuabotIcons.Cloud
    ShuttleWeather.Condition.Rain -> HyuabotIcons.Rainy
    ShuttleWeather.Condition.Sleet -> HyuabotIcons.WeatherMix
    ShuttleWeather.Condition.Snow -> HyuabotIcons.WeatherSnowy
}

@Composable
private fun conditionName(condition: ShuttleWeather.Condition): String = stringResource(
    when (condition) {
        ShuttleWeather.Condition.Clear -> R.string.shuttle_weather_condition_clear
        ShuttleWeather.Condition.MostlyCloudy -> R.string.shuttle_weather_condition_mostly_cloudy
        ShuttleWeather.Condition.Cloudy -> R.string.shuttle_weather_condition_cloudy
        ShuttleWeather.Condition.Rain -> R.string.shuttle_weather_condition_rain
        ShuttleWeather.Condition.Sleet -> R.string.shuttle_weather_condition_sleet
        ShuttleWeather.Condition.Snow -> R.string.shuttle_weather_condition_snow
    },
)

/** "날씨, 현재 기온 4도, 15시부터 비". 상단바 글이 짧은 대신 화면 읽기는 전체를 읽는다. */
@Composable
private fun accessibilityDescription(weather: ShuttleWeather): String {
    val precipitation = when (val p = weather.precipitation) {
        ShuttleWeather.Precipitation.None, ShuttleWeather.Precipitation.Now -> conditionName(weather.condition)
        is ShuttleWeather.Precipitation.StartsAt -> stringResource(
            when (weather.condition) {
                ShuttleWeather.Condition.Sleet -> R.string.shuttle_weather_from_sleet
                ShuttleWeather.Condition.Snow -> R.string.shuttle_weather_from_snow
                else -> R.string.shuttle_weather_from_rain
            },
            p.hour,
        )
        ShuttleWeather.Precipitation.Expected -> stringResource(
            when (weather.condition) {
                ShuttleWeather.Condition.Sleet -> R.string.shuttle_weather_forecast_sleet
                ShuttleWeather.Condition.Snow -> R.string.shuttle_weather_forecast_snow
                else -> R.string.shuttle_weather_forecast_rain
            },
        )
    }
    return listOfNotNull(
        stringResource(R.string.shuttle_weather_a11y_title),
        weather.temperature?.let { stringResource(R.string.shuttle_weather_a11y_temperature, it) },
        precipitation,
    ).joinToString(", ")
}
