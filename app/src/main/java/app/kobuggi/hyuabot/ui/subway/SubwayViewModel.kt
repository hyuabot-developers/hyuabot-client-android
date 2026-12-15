package app.kobuggi.hyuabot.ui.subway

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kobuggi.hyuabot.SubwayRealtimePageQuery
import app.kobuggi.hyuabot.service.translation.DynamicTextTranslator
import app.kobuggi.hyuabot.type.SubwayStationInput
import app.kobuggi.hyuabot.ui.subway.SubwayDisplayLogic.LINE4_STATION_ID
import app.kobuggi.hyuabot.ui.subway.SubwayDisplayLogic.SUIN_STATION_ID
import app.kobuggi.hyuabot.ui.subway.SubwayTransferLogic.OIDO_LINE4_STATION_ID
import app.kobuggi.hyuabot.ui.subway.SubwayTransferLogic.OIDO_STATION_ID
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 전철 실시간 화면이 그릴 값. 방면별 행과 빠른 환승 경로를 미리 계산해 둔다. */
data class SubwayScreenModel(
    val line4Up: List<SubwayArrivalRow>,
    val line4Down: List<SubwayArrivalRow>,
    val suinUp: List<SubwayArrivalRow>,
    val suinDown: List<SubwayArrivalRow>,
    val toIncheon: List<SubwayTransferRoute>,
    val toHanyang: List<SubwayTransferRoute>,
    /**
     * 이 값을 받은 시각(분 단위로 자름). 환승 둘째 열차의 출발 시각 = 받은 시각 + 남은 분이고 화면은 HH:mm만 보인다.
     * 초를 버려 두면 같은 분 안의 20초 갱신이 같은 열차를 주었을 때 같은 값이라 화면을 다시 그리지 않는다.
     */
    val loadedAt: LocalDateTime,
)

sealed interface SubwayUiState {
    data object Loading : SubwayUiState

    /** 데이터를 한 번도 받지 못했을 때만. 받아 둔 값이 있으면 그대로 두고 다음 갱신을 기다린다. */
    data object Failed : SubwayUiState

    data class Ready(val model: SubwayScreenModel) : SubwayUiState
}

@HiltViewModel
class SubwayViewModel @Inject constructor(private val apolloClient: ApolloClient) : ViewModel() {
    private val _state = MutableStateFlow<SubwayUiState>(SubwayUiState.Loading)
    val state: StateFlow<SubwayUiState> = _state.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private var loadedLanguage: String? = null
    private var requestGeneration = 0
    private var lastAppliedGeneration = 0

    /** 화면이 보이는 동안 주기적으로 부른다. 늦게 온 이전 응답 · 언어가 바뀐 응답은 버린다. */
    suspend fun fetch() {
        val language = DynamicTextTranslator.currentAppLanguageTag()
        if (loadedLanguage != language) {
            loadedLanguage = language
            _state.value = SubwayUiState.Loading
        }
        val generation = ++requestGeneration
        val keys = subwayRequestKeys(SubwayDayType.of(LocalDate.now()).api)
        val response = try {
            apolloClient.query(SubwayRealtimePageQuery(keys = keys, language = language))
                .fetchPolicy(FetchPolicy.NetworkOnly).execute()
        } catch (cancelled: CancellationException) {
            // 화면을 떠나 반복이 취소된 것은 실패가 아니다. 오류 화면을 남기지 않는다.
            throw cancelled
        } catch (_: Exception) {
            null
        }
        val stale = generation <= lastAppliedGeneration ||
            keys != subwayRequestKeys(SubwayDayType.of(LocalDate.now()).api) ||
            language != DynamicTextTranslator.currentAppLanguageTag()
        if (stale) return
        val data = response?.data?.subway
        if (data != null && response.exception == null) {
            lastAppliedGeneration = generation
            _state.value = SubwayUiState.Ready(buildModel(data, LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES)))
        } else if (_state.value !is SubwayUiState.Ready) {
            _state.value = SubwayUiState.Failed
        }
    }

    /** 당겨서 새로고침 · 다시 시도 · 새로고침 FAB. 화면의 갱신 반복(AutoRefreshController)이 수동 요청을 받으면 부른다. */
    suspend fun manualFetch() {
        if (_state.value is SubwayUiState.Failed) _state.value = SubwayUiState.Loading
        _isRefreshing.value = true
        try {
            fetch()
        } finally {
            _isRefreshing.value = false
        }
    }

    internal fun buildModel(subway: List<SubwayRealtimePageQuery.Subway>, now: LocalDateTime): SubwayScreenModel {
        fun entries(stationId: String, heading: SubwayHeading): List<SubwayArrival> =
            subway.firstOrNull { it.stationID == stationId }
                ?.arrival?.firstOrNull { it.direction == heading.api }
                ?.entries.orEmpty().map { entry ->
                    SubwayArrival(
                        terminalId = entry.terminal.stationID,
                        terminalName = entry.terminal.name,
                        originId = entry.origin?.stationID,
                        minutes = entry.minutes,
                        isRealtime = entry.isRealtime,
                        isLast = entry.isLast ?: false,
                        status = entry.status,
                        location = entry.location,
                        delayMinutes = entry.delayMinutes,
                        trainNumber = entry.trainNumber,
                    )
                }

        val line4Up = entries(LINE4_STATION_ID, SubwayHeading.Up)
        val line4Down = entries(LINE4_STATION_ID, SubwayHeading.Down)
        val suinUp = entries(SUIN_STATION_ID, SubwayHeading.Up)
        val suinDown = entries(SUIN_STATION_ID, SubwayHeading.Down)
        val hasTransferData = listOf(LINE4_STATION_ID, SUIN_STATION_ID, OIDO_STATION_ID).all { id -> subway.any { it.stationID == id } }
        return SubwayScreenModel(
            line4Up = SubwayDisplayLogic.directionRows(line4Up),
            // 안산 · 오이도 방면은 수인분당선 하행(인천행)을 합친 한 목록이다(시간표 페이지와 같다). 환승 계산은 노선별 원본을 쓴다.
            line4Down = SubwayDisplayLogic.directionRows(SubwayDisplayLogic.mergedArrivals(line4Down, suinDown)),
            suinUp = SubwayDisplayLogic.directionRows(suinUp),
            suinDown = SubwayDisplayLogic.directionRows(suinDown),
            toIncheon = if (hasTransferData) {
                SubwayTransferLogic.toIncheon(line4Down, suinDown, entries(OIDO_STATION_ID, SubwayHeading.Down))
            } else {
                emptyList()
            },
            toHanyang = if (hasTransferData) {
                SubwayTransferLogic.toHanyang(entries(OIDO_STATION_ID, SubwayHeading.Up), entries(OIDO_LINE4_STATION_ID, SubwayHeading.Up))
            } else {
                emptyList()
            },
            loadedAt = now,
        )
    }
}

/**
 * 4호선 · 수인분당선 방면 카드, 빠른 환승이 쓰는 역들(iOS 키 구성). 방면 카드 역은 4편까지, 오이도는 상하행 전부,
 * 4호선 오이도는 상행만. [dayType]은 [SubwayDayType.api] 값이다.
 */
internal fun subwayRequestKeys(dayType: String): List<SubwayStationInput> {
    val both = SubwayHeading.entries.map { it.api }
    fun station(id: String, directions: List<String>, limit: Int?) = SubwayStationInput(
        stationID = id,
        direction = directions,
        weekdays = listOf(dayType),
        limit = Optional.present(limit),
    )
    return listOf(
        station(LINE4_STATION_ID, both, SubwayDisplayLogic.MAX_ROWS_PER_DIRECTION),
        station(SUIN_STATION_ID, both, SubwayDisplayLogic.MAX_ROWS_PER_DIRECTION),
        station(OIDO_STATION_ID, both, null),
        station(OIDO_LINE4_STATION_ID, listOf(SubwayHeading.Up.api), null),
    )
}
