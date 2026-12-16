package app.kobuggi.hyuabot.ui.bus.alternative

import app.kobuggi.hyuabot.ui.bus.realtime.BusSeoulTargetStop
import kotlin.math.abs

/** 받은 값으로 구간을 하나씩 만든다. 모든 시각은 지금부터의 분. */
class BusAlternativePlanner(private val snapshot: BusAlternativeSnapshot) {
    /** 구간을 차례로 잇는 단계. 각 단계는 앞 구간의 도착 분을 받는다. */
    class Chain {
        internal val steps = mutableListOf<(Int) -> BusAlternativeLeg?>()

        fun leg(step: (Int) -> BusAlternativeLeg?) {
            steps += step
        }
    }

    /** 단계를 차례로 실행한다. 한 구간이라도 운행이 없으면 null. */
    fun chain(destination: BusAlternativePlace, build: Chain.() -> Unit): BusAlternativeOption? {
        val legs = mutableListOf<BusAlternativeLeg>()
        var arrival = 0
        for (step in Chain().apply(build).steps) {
            val leg = step(arrival) ?: return null
            legs += leg
            arrival = leg.arrive
        }
        return if (legs.isEmpty()) null else BusAlternativeOption(legs, destination)
    }

    /** 가장 먼저 도착하는 운행(늦게 떠나도 직행이 순환보다 빠를 수 있다). */
    fun shuttle(query: String, board: String, alight: String, from: BusAlternativePlace, earliest: Int): BusAlternativeLeg? {
        val trip = snapshot.shuttle[query].orEmpty().mapNotNull { trip ->
            val depart = trip.stops[board] ?: return@mapNotNull null
            val arrive = trip.stops[alight] ?: return@mapNotNull null
            if (arrive > depart && depart >= earliest) depart to arrive else null
        }.minWithOrNull(compareBy({ it.second }, { it.first })) ?: return null
        return BusAlternativeLeg(BusAlternativeMode.Shuttle, from, trip.first, trip.second, isRealtime = false, isEstimated = false)
    }

    fun subway(
        mode: BusAlternativeMode,
        station: String,
        direction: String,
        target: String,
        from: BusAlternativePlace,
        earliest: Int,
    ): BusAlternativeLeg? {
        val start = minutes(station) ?: return null
        val end = minutes(target) ?: return null
        val train = snapshot.subway[BusAlternativeSnapshot.subwayKey(station, direction)].orEmpty()
            .filter { it.minutes >= earliest }
            .filter { BusAlternativeRoute.reaches(it.terminalId, target, direction) }
            .minByOrNull { it.minutes } ?: return null
        return BusAlternativeLeg(
            mode, from, train.minutes, train.minutes + abs(end - start), isRealtime = train.isRealtime, isEstimated = false,
        )
    }

    /** 여러 노선 중 가장 먼저 도착하는 버스. [destination]이 없으면 [estimatedRide]로 탄 시간을 잡는다. */
    fun bus(
        routes: List<Pair<Int, String>>,
        stop: Int,
        from: BusAlternativePlace,
        destination: Int?,
        earliest: Int,
        estimatedRide: Int? = null,
    ): BusAlternativeLeg? {
        data class Pick(val name: String, val departure: BusAlternativeSnapshot.BusDeparture, val ride: Int) {
            val arrive get() = departure.minutes + ride
        }
        var best: Pick? = null
        for ((route, name) in routes) {
            val departures = snapshot.bus[BusAlternativeSnapshot.busKey(route, stop)].orEmpty().filter { it.minutes >= earliest }
            for (departure in departures) {
                val ride = destination?.let { departure.travel[it] } ?: estimatedRide ?: continue
                val pick = Pick(name, departure, ride)
                if (best == null || pick.arrive < best.arrive) best = pick
            }
        }
        val chosen = best ?: return null
        return BusAlternativeLeg(
            BusAlternativeMode.Bus(chosen.name), from, chosen.departure.minutes, chosen.arrive,
            isRealtime = chosen.departure.isRealtime, isEstimated = estimatedRide != null,
        )
    }

    fun line2(from: BusAlternativePlace, stop: BusSeoulTargetStop, earliest: Int): BusAlternativeLeg {
        val depart = earliest + BusAlternativeRoute.LINE2_WAIT
        return BusAlternativeLeg(
            BusAlternativeMode.Line2, from, depart, depart + BusAlternativeRoute.line2RideMinutes(stop),
            isRealtime = false, isEstimated = true,
        )
    }

    fun walk(from: BusAlternativePlace, minutes: Int, earliest: Int): BusAlternativeLeg =
        BusAlternativeLeg(BusAlternativeMode.Walk, from, earliest, earliest + minutes, isRealtime = false, isEstimated = false)

    private fun minutes(station: String): Int? =
        snapshot.stationMinutes[station] ?: BusAlternativeRoute.fallbackStationMinutes[station]
}
