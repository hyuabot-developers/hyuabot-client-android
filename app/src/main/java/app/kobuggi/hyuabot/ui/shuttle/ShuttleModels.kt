package app.kobuggi.hyuabot.ui.shuttle

import android.content.Context
import app.kobuggi.hyuabot.ui.home.HomeSubwayTransferDestination
import app.kobuggi.hyuabot.util.TransitRow
import java.io.Serializable
import java.time.LocalTime

// 셔틀 실시간 화면이 쓰는 값(DevShuttle2 · 3). 표시 규칙은 [ShuttleDisplayLogic]이 계산하고,
// 이 파일의 값은 Context · R 없이 만들 수 있어 단위 테스트에서 그대로 쓴다.

/** 정류장. 선언 순서가 탭(정류장 칩) 순서다. */
internal enum class ShuttleStop(val id: String) {
    DormitoryOut("dormitory_o"),
    ShuttlecockOut("shuttlecock_o"),
    Station("station"),
    Terminal("terminal"),
    JungangStation("jungang_stn"),
    ShuttlecockIn("shuttlecock_i"),
    ;

    /** 이 정류장 카드의 방면 순서(iOS ShuttleDisplayLogic 카드 순서). */
    val directions: List<ShuttleDirection>
        get() = when (this) {
            DormitoryOut, ShuttlecockOut -> listOf(ShuttleDirection.Station, ShuttleDirection.Terminal, ShuttleDirection.Jungang)
            Station -> listOf(ShuttleDirection.Campus, ShuttleDirection.Terminal, ShuttleDirection.Jungang)
            Terminal, JungangStation, ShuttlecockIn -> listOf(ShuttleDirection.Campus)
        }

    /** 캠퍼스로 돌아오는 정류장(칩이 노선 이름 끝 글자 S · D로 갈린다). */
    val isInbound: Boolean get() = this == Terminal || this == JungangStation || this == ShuttlecockIn

    /** 기숙사 · 셔틀콕 출발(갈아타기 · 다른 교통편 1줄 · 출발 순서 링크가 다른 정류장). */
    val isCampusOut: Boolean get() = this == DormitoryOut || this == ShuttlecockOut

    companion object {
        fun from(id: String?): ShuttleStop? = entries.firstOrNull { it.id == id }
    }
}

/** 방면 카드. [key]는 API의 destination 값이다. */
internal enum class ShuttleDirection(val key: String, val endStopId: String?) {
    Station("STATION", "station"),
    Terminal("TERMINAL", "terminal"),
    Jungang("JUNGANG", "jungang_stn"),
    Campus("CAMPUS", null),
    ;

    /** 카드 행 수(iOS): 기숙사·셔틀콕·한대앞역 카드는 3, 예술인·중앙역·셔틀콕 건너편에서 캠퍼스로 가는 카드는 7. */
    fun rowLimit(stop: ShuttleStop): Int = if (this == Campus && stop != ShuttleStop.Station) 7 else 3

    companion object {
        fun from(key: String?): ShuttleDirection? = entries.firstOrNull { it.key == key }

        /** 딥링크 `to` 값(iOS scrollToDestination): 소문자 · `-`→`_` 뒤 별칭을 방면으로 바꾼다. */
        fun fromDeepLink(value: String?): ShuttleDirection? = when (value?.lowercase()?.replace('-', '_')) {
            "station", "subway" -> Station
            "terminal" -> Terminal
            "jungang", "jungang_stn", "jungang_station" -> Jungang
            "campus", "dormitory", "dormitory_i" -> Campus
            else -> null
        }
    }
}

/**
 * 즐겨찾기 한 칸: 정류장의 한 방면. 저장 키는 `정류장ID|방면키`(예: `dormitory_o|STATION`)이고,
 * 그 정류장에 없는 방면이나 모르는 키는 버린다.
 */
internal data class ShuttleFavorite(val stop: ShuttleStop, val direction: ShuttleDirection) : Serializable {
    val key: String get() = "${stop.id}|${direction.key}"

    companion object {
        fun from(key: String): ShuttleFavorite? {
            val parts = key.split('|')
            if (parts.size != 2) return null
            val stop = ShuttleStop.from(parts[0]) ?: return null
            val direction = ShuttleDirection.from(parts[1])?.takeIf { it in stop.directions } ?: return null
            return ShuttleFavorite(stop, direction)
        }

        /** 저장된 키 → 정류장 칩 순서, 같은 정류장은 카드 순서로 정렬한 목록. */
        fun list(keys: Set<String>): List<ShuttleFavorite> = keys.mapNotNull(::from)
            .distinct()
            .sortedWith(compareBy({ it.stop.ordinal }, { it.stop.directions.indexOf(it.direction) }))
    }
}

/** 칩 색(방면별 모드: 직행 · 순환 · 중앙역, 그 밖 terminal · fallback). */
internal enum class ShuttleChipKind { Direct, Circular, Jungang, Terminal, Fallback }

/** 칩 글자. 화면이 문자열 리소스로 바꾼다. */
internal enum class ShuttleChipLabel { Direct, Circular, Jungang, Terminal, Station, Shuttlecock, Dormitory, ShuttlecockFinish }

internal data class ShuttleChip(val kind: ShuttleChipKind, val label: ShuttleChipLabel) : Serializable

/** 한 편이 서는 정류장과 시각. [stop]은 API 정류장 ID(dormitory_i 같은 종착 정류장 포함). */
internal data class ShuttleVia(val stop: String, val time: LocalTime) : Serializable

/** API가 주는 한 편. */
internal data class ShuttleTrip(
    val seq: Int,
    val routeTag: String,
    val routeName: String,
    val time: LocalTime,
    val stops: List<ShuttleVia>,
    /** 정규 시간표에 없이 정해진 날짜에만 다니는 임시 편. */
    val temporary: Boolean = false,
) : Serializable

/** 한 정류장의 하루치 응답: 출발 순서 목록과 방면 묶음. */
internal data class ShuttleStopFeed(
    val stop: ShuttleStop,
    val latitude: Double,
    val longitude: Double,
    val order: List<ShuttleTrip>,
    val destinations: Map<ShuttleDirection, List<ShuttleTrip>>,
)

/** 설정(DataStore)에서 읽은 값. [orderMode]가 `shuttle_show_by_destination`의 반대다. */
internal data class ShuttleSettings(
    /** 정렬 = 출발 순서. 기본(false)은 방면별. */
    val orderMode: Boolean = false,
    /** 크게 보여 줄 시간 = 출발 시각. 기본(false)은 남은 시간. */
    val showDeparture: Boolean = false,
    val showPresence: Boolean = true,
    val showSubway: Boolean = true,
    val showBus: Boolean = true,
    val subwayDestination: HomeSubwayTransferDestination = HomeSubwayTransferDestination.SEOUL,
    /** 다른 교통편 보기(`shuttle_alternative_display_mode`가 hidden이 아니면 켬). */
    val showAlt: Boolean = true,
)

// ───────────────────────── 다른 교통편 ─────────────────────────

/** 방면 카드 아래에 붙는 시내버스 한 자리. 서버 요청 (노선, 정류장) 짝과 1:1이다. */
internal enum class ShuttleAltSlot { DormitoryStation, Dormitory80, ShuttlecockStation, Shuttlecock62, StationCampus, Terminal80, Terminal62, Jungang80, Jungang62 }

/** 배지 색: General = 시내버스 일반(초록), Trunk = 간선(파랑). */
internal enum class ShuttleAltTone { General, Trunk }

/** 노선 이름 옆 방면 글자. */
internal enum class ShuttleAltLabel { SangnoksuToward, SangnoksuFrom, Seonganil, TechnoPark, Dormitory, Shuttlecock }

internal data class ShuttleAltArrival(
    val minutes: Int?,
    val stopsBefore: Int?,
    val isRealtime: Boolean,
    val time: LocalTime?,
) : Serializable

internal data class ShuttleAltRow(
    val slot: ShuttleAltSlot,
    /** 배지 글자(10-1 · 62 · 80A · N80A · 80B · N80B). */
    val badge: String,
    val tone: ShuttleAltTone,
    val label: ShuttleAltLabel,
    val busStopName: String,
    val busLatitude: Double,
    val busLongitude: Double,
    val arrivals: List<ShuttleAltArrival>,
) : Serializable {
    /** 행에 'n분'으로 보이는 가장 빠른 도착(실시간 · 시간표 중 먼저 오는 쪽). 없으면 '도착 정보 없음'. */
    val next: ShuttleAltArrival? get() = arrivals.filter { it.minutes != null }.minByOrNull { it.minutes!! }
}

// ───────────────────────── 화면 모델 ─────────────────────────

/** 방면 카드 · 출발 순서 카드의 한 줄. */
internal data class ShuttleRow(
    val stop: ShuttleStop,
    /** 출발 순서 모드면 null. */
    val direction: ShuttleDirection?,
    val trip: ShuttleTrip,
    val chip: ShuttleChip,
    /** 남은 분(내림, 0 이상). */
    val minutes: Int,
    /** 1분 이하: 큰 값이 '곧 출발'이고 accentText 색이다. */
    val isSoon: Boolean,
    /** 그 카드(출발 순서는 정류장 전체)에 남은 마지막 편. */
    val isLast: Boolean,
    /** 셔틀콕 정류장 + DY: '탑승 위치 확인'. */
    val needsBoardingCheck: Boolean,
    val isAlarmOn: Boolean,
    /** 출발 시각(epoch ms): 알림 시트가 쓴다. 행을 만든 틱의 시계로 정해 보이는 동안 바뀌지 않는다. */
    val departureMillis: Long,
) {
    val key: String get() = "${stop.id}|${direction?.key ?: "order"}|${trip.seq}|${trip.time}"
}

internal enum class ShuttleDirectionStatus { Running, Ended, NoService }

/** 노선도 한 줄: 서는 정류장 ID(탑승 정류장부터 방면 끝까지). */
internal data class ShuttleMatrixRow(val chip: ShuttleChip, val stops: List<String>)

/** 노선도: [columns]는 방면에 나오는 정류장 ID(경로 순서), 한 줄은 노선 종류 하나. */
internal data class ShuttleMatrix(val columns: List<String>, val rows: List<ShuttleMatrixRow>)

internal data class ShuttleDirectionCard(
    val direction: ShuttleDirection,
    val status: ShuttleDirectionStatus,
    /** [status]가 Running일 때만 비어 있지 않다. */
    val rows: List<ShuttleRow>,
    val matrix: ShuttleMatrix?,
    val alts: List<ShuttleAltRow>,
)

internal data class ShuttleOrderCard(
    val status: ShuttleDirectionStatus,
    val rows: List<ShuttleRow>,
    /** 바닥 '… 방면 시간표' 링크 방면들. */
    val links: List<ShuttleDirection>,
)

/** 즐겨찾기 카드: 카드와 그 정류장의 모델(행 · 시트 · 시간표 링크가 정류장 값을 읽는다). */
internal data class ShuttleFavoriteCard(
    val favorite: ShuttleFavorite,
    val model: ShuttleStopModel,
    val card: ShuttleDirectionCard,
)

/** 히어로 칸 하나. 출발 순서 모드는 [direction]이 null('다음 셔틀'). */
internal data class ShuttleHeroCell(val direction: ShuttleDirection?, val row: ShuttleRow)

/** 정류장 본문. Late · Halt면 공지 · 히어로 · 방면 카드를 숨기고 '다른 교통편' 카드 하나만 둔다. */
internal sealed interface ShuttleContent {
    data class Directions(val cards: List<ShuttleDirectionCard>) : ShuttleContent

    /** 출발 순서 모드. 다른 교통편 행과 갈아타기는 없다. */
    data class Order(val card: ShuttleOrderCard) : ShuttleContent

    /** [halted]가 true면 운휴(서버 holiday.type == "halt"), false면 오늘 운행이 모두 끝남. */
    data class OtherTransitOnly(val halted: Boolean, val alts: List<ShuttleAltRow>) : ShuttleContent
}

/**
 * 한 정류장 화면. 현재 시각은 담지 않는다: 10초 시계가 돌아도 남은 분 · 행이 같으면 같은 값이라
 * 상태가 다시 나가지 않고 화면도 다시 그리지 않는다. 시각이 필요한 알림 시트는 누를 때 시계를 읽는다.
 */
internal data class ShuttleStopModel(
    val stop: ShuttleStop,
    val latitude: Double,
    val longitude: Double,
    val hero: List<ShuttleHeroCell>,
    val content: ShuttleContent,
    val isWeekend: Boolean,
)

internal data class ShuttleNotice(val title: String, val url: String)

/** 정류장 ID → 좌표(알람 · 지도가 쓴다). */
internal data class ShuttleLatLng(val latitude: Double, val longitude: Double) : Serializable

/** 갈아타기 행 계산. 실제는 Apollo 응답으로, 디버그 픽스처는 정해 둔 행으로 답한다. */
internal fun interface ShuttleTransferSource {
    fun rows(context: Context, row: ShuttleRow): List<TransitRow>
}

/** 화면이 그릴 전체 상태. 정류장에 상관없는 값과 선택한 정류장의 [model]을 함께 둔다. */
internal sealed interface ShuttleUiState {
    data object Loading : ShuttleUiState

    /** 데이터를 한 번도 받지 못했을 때만. 받아 둔 값이 있으면 그대로 두고 다음 갱신을 기다린다. */
    data object Failed : ShuttleUiState

    data class Ready(
        val model: ShuttleStopModel,
        val notices: List<ShuttleNotice>,
        val locations: Map<String, ShuttleLatLng>,
        val transfer: ShuttleTransferSource?,
        /** 마지막 갱신이 실패해 이전 데이터를 흐리게 보여 주는 중(갱신 실패 배너). */
        val isStale: Boolean = false,
        /** 즐겨찾기 탭을 보고 있으면 즐겨찾기 카드(정류장 칩 순서). null이면 [model]의 정류장 화면. */
        val favorites: List<ShuttleFavoriteCard>? = null,
        /** 상단바 날씨. 만료됐거나 받지 못했으면 null. */
        val weather: ShuttleWeather? = null,
    ) : ShuttleUiState
}

/** 위치 줄 상태: 위치로 고른 가장 가까운 정류장 / 직접 고른 정류장. */
internal enum class ShuttleLocationMode { Nearest, Manual }

/** presence 알약. 남은 좌석 추정 = 45 − 보는 사람(DevShuttle3). */
internal enum class ShuttlePresenceLevel { Relaxed, Normal, Crowded }

internal data class ShuttlePresence(val viewers: Int) {
    val level: ShuttlePresenceLevel
        get() = when (ShuttleDisplayLogic.PRESENCE_CAPACITY - viewers) {
            in 26..Int.MAX_VALUE -> ShuttlePresenceLevel.Relaxed
            in 11..25 -> ShuttlePresenceLevel.Normal
            else -> ShuttlePresenceLevel.Crowded
        }
}

// ───────────────────────── 시트에 넘기는 값 ─────────────────────────

/** 차량별 시간표 시트: 한 편의 경유 정류장 전체. [alarm]이 있으면(실시간 화면에서 열 때) '이 셔틀 알림 받기' 버튼을 보인다. */
internal data class ShuttleViaSpec(
    val chip: ShuttleChip,
    val boardingStopId: String,
    /** 하차(방면 끝) 정류장 ID. 캠퍼스 방면은 마지막 정류장. */
    val destinationStopId: String?,
    val stops: List<ShuttleVia>,
    val alarm: ShuttleAlarmSpec?,
) : Serializable

/**
 * 셔틀 알림 시트: 승차 정류장과 한 편 정보. 체크포인트 · 하차 정류장은 시트가
 * `buildShuttleAlarm*` 도우미(ShuttleAlarmCheckpointSupport)에 [routeStops]를 넘겨 만든다.
 */
internal data class ShuttleAlarmSpec(
    val boardingStopId: String,
    val boardingStopLocation: ShuttleLatLng?,
    val chip: ShuttleChip,
    val trip: ShuttleTrip,
    /** `ShuttleAlarmService.buildAlarmKey(boardingStopId, trip.seq)`. */
    val alarmKey: String,
    /** 열 때 기준 출발 epoch millis(지났으면 다음 날). */
    val departureTimeMillis: Long,
    /** 열 때 기준 남은 분(올림). 시트가 시계로 다시 계산한다. */
    val minutes: Int,
    /** 경유 정류장 (ID, 시각). */
    val routeStops: List<Pair<String, LocalTime>>,
    /** 경유 정류장 ID → 좌표(dormitory_i는 dormitory_o 좌표로 이미 바꿔 둠). */
    val locations: Map<String, ShuttleLatLng>,
    /** 하차 정류장 기본 선택(그 방면 끝, 캠퍼스는 종착). 없으면 탑승 다음 정류장. */
    val defaultDestinationId: String? = null,
) : Serializable

/** 정류장 정보 시트: 선택한 정류장과 지도 중심. 방면별 첫차·막차는 시트가 불러온다. */
internal data class ShuttleStopSpec(val stop: ShuttleStop, val latitude: Double, val longitude: Double) : Serializable

/** 정류장 위치 시트(다른 교통편 ⓘ): 지도에 셔틀 정류장과 버스 정류장, 아래에 도착 예정 목록. */
internal data class ShuttleAltStopSpec(
    val shuttleStop: ShuttleStop,
    val shuttleLatitude: Double,
    val shuttleLongitude: Double,
    val row: ShuttleAltRow,
) : Serializable

/** 열려 있는 시트. 같은 종류가 둘 열리지 않는다. */
internal sealed interface OpenSheet : Serializable {
    data object Settings : OpenSheet

    data object Help : OpenSheet

    data class Notice(val url: String) : OpenSheet

    data class Stop(val spec: ShuttleStopSpec) : OpenSheet

    data class Via(val spec: ShuttleViaSpec) : OpenSheet

    data class Alarm(val spec: ShuttleAlarmSpec) : OpenSheet

    data class AltStop(val spec: ShuttleAltStopSpec) : OpenSheet
}

/** 화면 전체의 다른 교통편 행(방면 카드마다 · 운휴 카드의 것). */
internal fun ShuttleStopModel.allAlts(): List<ShuttleAltRow> = when (val c = content) {
    is ShuttleContent.Directions -> c.cards.flatMap { it.alts }
    is ShuttleContent.Order -> emptyList()
    is ShuttleContent.OtherTransitOnly -> c.alts
}
