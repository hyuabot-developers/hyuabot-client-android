package app.kobuggi.hyuabot.ui.subway

/**
 * 빠른 환승 경로 계산. iOS `SubwayOidoTransfer`와 같은 규칙이다(바꿀 때는 두 플랫폼을 함께 바꾼다).
 *
 * 왕십리 ↔ 인천 직통은 배차가 길고, 수인분당선 인천 ↔ 오이도 · 4호선 오이도 ↔ 서울은 자주 다닌다.
 * 직통을 기다리는 대신 오이도에서 갈아타 더 일찍 닿는 경로를 직통 경로와 함께 보여 준다.
 * 한대앞 출발(인천 방면)은 [toIncheon], 인천 출발(한대앞 방면)은 [toHanyang].
 *
 * 공통 규칙
 * - 목록에 직통으로 보이는 열차는 실시간뿐이다. 환승이 직통보다 빠른지 따질 때는 시간표 직통도 쓴다.
 * - 환승 경로는 둘째 열차가 다음 직통보다 오이도를 먼저 떠날 때만 남긴다.
 * - 같은 둘째 열차로 이어지는 환승 경로는 가장 늦게 타는 하나만 남긴다.
 * - 탑승 시각 순으로 [SubwayDisplayLogic.MAX_TRANSFER_ROUTES]개까지.
 */
object SubwayTransferLogic {
    const val OIDO_STATION_ID = "K258"
    const val OIDO_LINE4_STATION_ID = "K456"
    const val HANYANG_STATION_ID = "K251"

    /** 한대앞 ↔ 오이도 승차 시간(시간표 기준). 두 역의 분(分) 값을 비교할 때 더한다. */
    const val HANYANG_OIDO_RIDE_MINUTES = 19

    /** 오이도에서 갈아타는 여유. 4호선과 수인분당선이 같은 승강장 건너편이라 두지 않는다. */
    const val OIDO_TRANSFER_BUFFER_MINUTES = 0

    private data class Candidate(val take: SubwayArrival, val transfer: SubwayArrival?, val waitMinutes: Int?)

    /**
     * 한대앞 출발 → 인천 방면.
     * 직통: 한대앞(K251) 수인분당선 하행 중 오이도 너머(K2xx > K258)까지 가는 열차.
     * 환승: 4호선(K449) 하행 오이도(K456)행 → 오이도(K258) 수인분당선 하행 중 오이도 너머까지 가는 열차.
     * 둘째 열차는 오이도에서 출발하는 열차다(직통은 따라잡을 수 없으니 둘째 열차가 될 수 없다).
     * 시간표 항목은 출발역(K258)으로 고른다. 실시간 항목은 출발역이 없으니, 한대앞 직통과 열차번호가 같으면 빼고
     * 나머지는 "다음 직통보다 먼저" 규칙에 맡긴다.
     */
    fun toIncheon(
        campusLine4Down: List<SubwayArrival>,
        campusSuinDown: List<SubwayArrival>,
        oidoSuinDown: List<SubwayArrival>,
    ): List<SubwayTransferRoute> {
        val directs = campusSuinDown.sortedByMinutes().filter(::goesPastOido)
        val directTrainNumbers = directs.mapNotNullTo(HashSet()) { it.trainNumber }
        val secondLegs = oidoSuinDown.sortedByMinutes().filter {
            goesPastOido(it) && if (it.isRealtime) {
                it.trainNumber == null || it.trainNumber !in directTrainNumbers
            } else {
                it.originId == OIDO_STATION_ID
            }
        }
        val transfers = campusLine4Down.filter { it.terminalId == OIDO_LINE4_STATION_ID }.mapNotNull { take ->
            val atOido = take.minutes + HANYANG_OIDO_RIDE_MINUTES
            val leg = secondLegs.firstOrNull { it.minutes >= atOido + OIDO_TRANSFER_BUFFER_MINUTES }
                ?: return@mapNotNull null
            // 같은 분에 오는 직통도 '다음 직통'으로 본다(그 직통 자신이 둘째 열차로 짝지어지지 않게).
            val nextDirect = directs.firstOrNull { it.minutes >= take.minutes }
            if (nextDirect != null && leg.minutes >= nextDirect.minutes + HANYANG_OIDO_RIDE_MINUTES) return@mapNotNull null
            Candidate(take, leg, leg.minutes - atOido)
        }
        return routes(directs.filter { it.isRealtime }, transfers, showsPosition = false)
    }

    /**
     * 인천 출발 → 한대앞 방면. 오이도(K258) 수인분당선 상행 기준이다.
     * 직통: 종착이 한대앞(K251) 이하인 열차. 오이도에서 출발하는 열차(시간표상 출발역 K258)는 인천 쪽에서 탈 수 없으니 뺀다.
     * 환승: 오이도 종착 열차(실시간) → 4호선 오이도(K456) 상행.
     */
    fun toHanyang(oidoSuinUp: List<SubwayArrival>, oidoLine4Up: List<SubwayArrival>): List<SubwayTransferRoute> {
        val arrivals = oidoSuinUp.sortedByMinutes()
        val directs = arrivals.filter { reachesHanyang(it) && it.originId != OIDO_STATION_ID }
        val departures = oidoLine4Up.sortedByMinutes()
        val transfers = arrivals.filter { it.isRealtime && it.terminalId == OIDO_STATION_ID }.mapNotNull { take ->
            val leg = departures.firstOrNull { it.minutes >= take.minutes + OIDO_TRANSFER_BUFFER_MINUTES }
                ?: return@mapNotNull null
            val nextDirect = directs.firstOrNull { it.minutes >= take.minutes }
            if (nextDirect != null && leg.minutes >= nextDirect.minutes) return@mapNotNull null
            Candidate(take, leg, leg.minutes - take.minutes)
        }
        return routes(directs.filter { it.isRealtime }, transfers, showsPosition = true)
    }

    private fun goesPastOido(arrival: SubwayArrival) =
        arrival.terminalId.startsWith("K2") && arrival.terminalId > OIDO_STATION_ID

    private fun reachesHanyang(arrival: SubwayArrival) =
        arrival.terminalId.startsWith("K2") && arrival.terminalId <= HANYANG_STATION_ID

    /** 분 순으로 정렬하되 같은 분이면 API 순서를 지킨다(sortedBy는 안정 정렬). */
    private fun List<SubwayArrival>.sortedByMinutes() = sortedBy { it.minutes }

    private fun routes(directs: List<SubwayArrival>, transfers: List<Candidate>, showsPosition: Boolean): List<SubwayTransferRoute> {
        // 같은 둘째 열차로 이어지면 늦게 타는 경로가 기다림이 적으므로 그것만 남긴다.
        val latestPerLeg = transfers.sortedByDescending { it.take.minutes }.distinctBy { it.transfer }
        return (directs.map { Candidate(it, null, null) } + latestPerLeg)
            .sortedBy { it.take.minutes }
            .take(SubwayDisplayLogic.MAX_TRANSFER_ROUTES)
            .map { route(it, showsPosition) }
    }

    private fun route(candidate: Candidate, showsPosition: Boolean): SubwayTransferRoute {
        val take = candidate.take
        return SubwayTransferRoute(
            first = SubwayTransferLeg(
                line = SubwayRouteLine.from(take.terminalId),
                terminalName = take.terminalName,
                minutes = take.minutes,
                position = if (showsPosition) SubwayDisplayLogic.position(take.location, take.status) else null,
            ),
            waitMinutes = candidate.waitMinutes,
            second = candidate.transfer?.let {
                SubwayTransferLeg(SubwayRouteLine.from(it.terminalId), it.terminalName, it.minutes)
            },
        )
    }
}
