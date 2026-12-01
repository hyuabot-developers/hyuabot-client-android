package app.kobuggi.hyuabot.service.alarm

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Live Update 알림의 단계. wait = 승차 알림, ride = 하차 알림(운행 중), alight = 하차 알림(곧 내려요). */
enum class ShuttleLivePhase { WAIT, RIDE, ALIGHT }

enum class ShuttleLiveKind { BOARDING, ALIGHTING }

/** 하차 알림에서 도착까지 이 시간 이하로 남으면 `ALIGHT`(곧 내려요) 단계가 된다. */
const val SHUTTLE_LIVE_ALIGHT_SOON_MS = 2 * 60_000L

/** 출발 후에도 이 시간 동안 승차 알림을 유지하고, 그래도 타지 않았으면 지운다. */
const val SHUTTLE_LIVE_BOARDING_GRACE_MS = 5 * 60_000L

/** 도착 시각이 지난 하차 알림을 유지하는 시간(위치 확인이 늦을 때를 위한 여유). */
const val SHUTTLE_LIVE_ALIGHTING_GRACE_MS = 60_000L

/** 알림 카드 · 상태 표시줄 칩에 한 번에 그릴 값. 같은 값이면 다시 notify하지 않는다. */
data class ShuttleLiveModel(
    val kind: ShuttleLiveKind,
    val phase: ShuttleLivePhase,
    /** 대상(출발 또는 도착)까지 남은 분(올림, 0 이상). 칩 글자 'n분'. */
    val minutes: Int,
    /** 0..100 */
    val progress: Int,
    /** 합이 100인 진행 막대 구간. */
    val segments: List<Int>,
    /** 구간 사이 정류장 점 위치(0..100 안쪽). */
    val points: List<Int>,
    /** 시간표 기준 이미 지난 마지막 정류장(ride 단계 보조 문구). */
    val passedStopName: String?,
    /** 다음 정류장 이름(alight 단계 제목). */
    val nextStopName: String?,
)

/** 대상 시각까지 남은 분(올림). 지났으면 0. */
fun shuttleLiveMinutes(targetMillis: Long, nowMillis: Long): Int =
    ceil((targetMillis - nowMillis) / 60_000.0).toInt().coerceAtLeast(0)

fun shuttleLivePhase(kind: ShuttleLiveKind, targetMillis: Long, nowMillis: Long): ShuttleLivePhase = when {
    kind == ShuttleLiveKind.BOARDING -> ShuttleLivePhase.WAIT
    targetMillis - nowMillis <= SHUTTLE_LIVE_ALIGHT_SOON_MS -> ShuttleLivePhase.ALIGHT
    else -> ShuttleLivePhase.RIDE
}

/** 시각 목록의 처음~끝 구간에서 지금 위치(0..100). 구간이 없으면 0. */
fun shuttleLiveCheckpointProgress(checkpointTimes: LongArray, nowMillis: Long): Int {
    if (checkpointTimes.size < 2) return 0
    val start = checkpointTimes.first()
    val total = checkpointTimes.last() - start
    if (total <= 0) return 0
    val elapsed = (nowMillis - start).coerceIn(0, total)
    return ((elapsed * 100) / total).toInt().coerceIn(0, 100)
}

/** 시각표가 없을 때 쓰는 거리 기반 진행률(2km 안쪽부터 채운다). */
fun shuttleLiveDistanceProgress(distanceM: Int): Int = (100 - min(distanceM, 2_000) / 20).coerceIn(0, 100)

/** 체크포인트 간격을 합이 100인 구간으로 나눈다(구간마다 최소 1). */
fun shuttleLiveSegments(checkpointTimes: LongArray): List<Int> {
    if (checkpointTimes.size < 2) return listOf(100)
    val intervals = (0 until checkpointTimes.lastIndex).map { (checkpointTimes[it + 1] - checkpointTimes[it]).coerceAtLeast(1L) }
    val total = intervals.sum()
    val segments = intervals.map { max(1, ((it * 100) / total).toInt()) }.toIntArray()
    var diff = 100 - segments.sum()
    var index = segments.lastIndex
    var guard = 0
    while (diff != 0 && guard++ < 1_000) {
        val step = if (diff > 0) 1 else -1
        if (segments[index] + step > 0) {
            segments[index] += step
            diff -= step
        }
        index = if (index == 0) segments.lastIndex else index - 1
    }
    return segments.toList()
}

/** 구간 경계(정류장 점) 위치. 시작 · 끝은 제외한다. */
fun shuttleLivePoints(segments: List<Int>): List<Int> {
    val points = mutableListOf<Int>()
    var acc = 0
    segments.dropLast(1).forEach {
        acc += it
        points += acc
    }
    return points
}

/** 시간표 기준으로 이미 출발한 마지막 정류장 index(끝 정류장 제외). 아직 첫 정류장 전이면 -1. */
fun shuttleLivePassedIndex(checkpointTimes: LongArray, nowMillis: Long): Int {
    for (index in checkpointTimes.lastIndex - 1 downTo 0) {
        if (checkpointTimes[index] <= nowMillis) return index
    }
    return -1
}

/** 아직 도착하지 않은 첫 정류장 index. 모두 지났으면 마지막. 정류장이 없으면 -1. */
fun shuttleLiveNextIndex(checkpointTimes: LongArray, nowMillis: Long): Int {
    if (checkpointTimes.isEmpty()) return -1
    return checkpointTimes.indices.firstOrNull { checkpointTimes[it] > nowMillis } ?: checkpointTimes.lastIndex
}

/**
 * 알림 한 장에 필요한 값을 모두 계산한다. wait 단계 진행률은 항상 0(추적 아이콘 숨김),
 * ride · alight는 출발~도착 시각표 진행률이고 시각표가 없으면 [distanceM]으로 대신한다.
 */
fun buildShuttleLiveModel(
    kind: ShuttleLiveKind,
    targetMillis: Long,
    checkpointNames: List<String>,
    checkpointTimes: LongArray,
    nowMillis: Long,
    distanceM: Int? = null,
): ShuttleLiveModel {
    val phase = shuttleLivePhase(kind, targetMillis, nowMillis)
    val hasRoute = kind == ShuttleLiveKind.ALIGHTING && checkpointTimes.size >= 2
    val segments = if (hasRoute) shuttleLiveSegments(checkpointTimes) else listOf(100)
    val progress = when {
        phase == ShuttleLivePhase.WAIT -> 0
        hasRoute -> shuttleLiveCheckpointProgress(checkpointTimes, nowMillis)
        distanceM != null -> shuttleLiveDistanceProgress(distanceM)
        else -> 0
    }
    val named = hasRoute && checkpointNames.size == checkpointTimes.size
    val passed = if (named) shuttleLivePassedIndex(checkpointTimes, nowMillis) else -1
    val next = if (named) shuttleLiveNextIndex(checkpointTimes, nowMillis) else -1
    return ShuttleLiveModel(
        kind = kind,
        phase = phase,
        minutes = shuttleLiveMinutes(targetMillis, nowMillis),
        progress = progress,
        segments = segments,
        points = if (hasRoute) shuttleLivePoints(segments) else emptyList(),
        passedStopName = checkpointNames.getOrNull(passed),
        nextStopName = checkpointNames.getOrNull(next),
    )
}

/** 서비스를 멈춰야 하는 시각이 지났는지. */
fun shuttleLiveExpired(kind: ShuttleLiveKind, targetMillis: Long, nowMillis: Long): Boolean = when (kind) {
    ShuttleLiveKind.BOARDING -> nowMillis >= targetMillis + SHUTTLE_LIVE_BOARDING_GRACE_MS
    ShuttleLiveKind.ALIGHTING -> nowMillis >= targetMillis + SHUTTLE_LIVE_ALIGHTING_GRACE_MS
}
