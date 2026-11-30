package app.kobuggi.hyuabot.ui.subway

/**
 * 빠른 환승 경로 계산(iOS SubwayHanyangTransfer · SubwayRealtimeVC를 옮김). 새 규칙은 만들지 않는다.
 * 한대앞 출발(인천 방면)은 [toIncheon], 인천 출발(한대앞 방면)은 [toHanyang].
 */
object SubwayTransferLogic {
    const val OIDO_STATION_ID = "K258"
    const val OIDO_LINE4_STATION_ID = "K456"
    const val HANYANG_STATION_ID = "K251"
    const val TRANSFER_BUFFER_MINUTES = 2

    /** 첫 열차 도착 뒤 이 시간 안에 출발하는 열차는 갈아타는 열차로 보지 않는다(iOS 20분 규칙). */
    private const val INCHEON_TRANSFER_MARGIN_MINUTES = 20

    private data class Candidate(val take: SubwayArrival, val transfer: SubwayArrival?)

    /**
     * 한대앞 출발 → 인천 방면.
     * 직통: 수인분당선(K251) 하행 중 종착이 오이도 너머(K2xx)인 실시간 열차.
     * 환승: 4호선(K449) 하행 오이도(K456)행 + 오이도(K258) 출발 수인분당선 하행.
     * 둘째 열차는 첫 열차 도착 + 20분 뒤여야 하고, 다음 직통 + 20분보다 앞서야 한다. 짝이 없는 경로는 버린다.
     */
    fun toIncheon(
        campusLine4Down: List<SubwayArrival>,
        campusSuinDown: List<SubwayArrival>,
        oidoSuinDown: List<SubwayArrival>,
    ): List<SubwayTransferRoute> {
        val direct = campusSuinDown.filter {
            it.terminalId > OIDO_STATION_ID && it.isRealtime && it.terminalId.startsWith("K2")
        }
        val fromOido = oidoSuinDown.filter { it.originId == OIDO_STATION_ID }
        val viaOido = campusLine4Down.filter { it.terminalId == OIDO_LINE4_STATION_ID }.mapNotNull { take ->
            val nextDirect = direct.firstOrNull { it.minutes > take.minutes }
            val transfer = fromOido.firstOrNull { leg ->
                leg.minutes > take.minutes + INCHEON_TRANSFER_MARGIN_MINUTES &&
                    (nextDirect == null || leg.minutes < nextDirect.minutes + INCHEON_TRANSFER_MARGIN_MINUTES)
            } ?: return@mapNotNull null
            Candidate(take, transfer)
        }
        return (direct.map { Candidate(it, null) } + viaOido)
            .sortedBy { it.take.minutes }
            .take(SubwayDisplayLogic.MAX_TRANSFER_ROUTES)
            .map { candidate -> route(candidate.take, candidate.transfer, showsPosition = false) }
    }

    /**
     * 인천 출발 → 한대앞 방면. 오이도(K258) 상행 실시간만 쓴다.
     * 오이도 종착이면 4호선(K456) 상행(2분 여유)으로 갈아타고, 종착이 K251 이하이면 직통이다.
     */
    fun toHanyang(oidoSuinUp: List<SubwayArrival>, oidoLine4Up: List<SubwayArrival>): List<SubwayTransferRoute> {
        val candidates = oidoSuinUp.withIndex().filter { it.value.isRealtime }
            .sortedWith(compareBy({ it.value.minutes }, { it.index })).map { it.value }
        val departures = oidoLine4Up.withIndex().sortedWith(compareBy({ it.value.minutes }, { it.index })).map { it.value }
        return candidates.mapNotNull { candidate ->
            val terminal = candidate.terminalId
            when {
                terminal == OIDO_STATION_ID -> {
                    val departure = departures.firstOrNull { it.minutes >= candidate.minutes + TRANSFER_BUFFER_MINUTES }
                        ?: return@mapNotNull null
                    candidate to departure
                }
                terminal.startsWith("K2") && terminal <= HANYANG_STATION_ID -> candidate to null
                else -> null
            }
        }.take(SubwayDisplayLogic.MAX_TRANSFER_ROUTES).map { (take, transfer) -> route(take, transfer, showsPosition = true) }
    }

    private fun route(take: SubwayArrival, transfer: SubwayArrival?, showsPosition: Boolean): SubwayTransferRoute {
        val first = SubwayTransferLeg(
            line = SubwayRouteLine.from(take.terminalId),
            terminalName = take.terminalName,
            minutes = take.minutes,
            position = if (showsPosition) SubwayDisplayLogic.position(take.location, take.status) else null,
        )
        return SubwayTransferRoute(
            first = first,
            waitMinutes = transfer?.let { it.minutes - take.minutes },
            second = transfer?.let {
                SubwayTransferLeg(SubwayRouteLine.from(it.terminalId), it.terminalName, it.minutes)
            },
        )
    }
}
