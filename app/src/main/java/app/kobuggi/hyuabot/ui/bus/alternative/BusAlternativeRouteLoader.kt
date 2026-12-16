package app.kobuggi.hyuabot.ui.bus.alternative

import app.kobuggi.hyuabot.BusAlternativeRouteQuery
import app.kobuggi.hyuabot.type.BusRouteStopInput
import app.kobuggi.hyuabot.type.ShuttleLimitInput
import app.kobuggi.hyuabot.type.ShuttleStopInput
import app.kobuggi.hyuabot.type.SubwayStationInput
import app.kobuggi.hyuabot.ui.shuttle.ShuttleDisplayLogic
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.coroutines.cancellation.CancellationException

/** 시나리오에 필요한 값을 받아(BusAlternativeRouteQuery) 계획에 쓸 '지금부터의 분'으로 바꾼다. */
object BusAlternativeRouteLoader {
    private const val SHUTTLE_TRIP_LIMIT = 40
    private const val SUBWAY_LIMIT = 10
    private const val BUS_LIMIT = 8

    /** 받지 못하면 null. [now]는 서울 시각. */
    suspend fun fetch(
        apolloClient: ApolloClient,
        scenario: BusAlternativeScenario,
        language: String,
        now: LocalDateTime,
    ): List<BusAlternativeOption>? {
        val request = BusAlternativeRoute.request(scenario)
        val weekday = if (ShuttleDisplayLogic.isWeekend(now)) "weekends" else "weekdays"
        val query = BusAlternativeRouteQuery(
            shuttleStops = request.shuttleStops.map {
                ShuttleStopInput(name = it, limit = ShuttleLimitInput(order = Optional.present(SHUTTLE_TRIP_LIMIT)))
            },
            after = Optional.present(now.toLocalTime().withSecond(0).withNano(0)),
            date = Optional.present(ShuttleDisplayLogic.serviceDate(now)),
            subwayLanguage = language,
            subwayKeys = request.subwayKeys.map {
                SubwayStationInput(it.station, listOf(it.direction), listOf(weekday), Optional.present(SUBWAY_LIMIT))
            },
            busInput = request.bus.map {
                BusRouteStopInput(
                    route = it.route,
                    stop = it.stop,
                    destinationStops = if (it.destinations.isEmpty()) Optional.Absent else Optional.present(it.destinations),
                    limit = Optional.present(BUS_LIMIT),
                )
            },
        )
        val data = try {
            val response = apolloClient.query(query).fetchPolicy(FetchPolicy.NetworkOnly).doNotStore(true).execute()
            response.data?.takeIf { response.exception == null }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } ?: return null
        return BusAlternativeRoute.options(scenario, snapshot(data, now))
    }

    fun snapshot(data: BusAlternativeRouteQuery.Data, now: LocalDateTime): BusAlternativeSnapshot {
        val nowMinute = now.hour * 60 + now.minute
        val shuttle = data.shuttle.stops.associate { stop ->
            stop.name to stop.timetable.order.map { entry ->
                BusAlternativeSnapshot.ShuttleTrip(
                    entry.stops.mapNotNull { arrival -> minutesFromNow(arrival.time, nowMinute)?.let { arrival.stop to it } }.toMap(),
                )
            }
        }
        val subway = mutableMapOf<String, List<BusAlternativeSnapshot.SubwayDeparture>>()
        val stationMinutes = mutableMapOf<String, Int>()
        for (station in data.subway) {
            stationMinutes[station.stationID] = station.minutes
            for (group in station.arrival) {
                subway[BusAlternativeSnapshot.subwayKey(station.stationID, group.direction)] = group.entries.map {
                    BusAlternativeSnapshot.SubwayDeparture(it.minutes, it.terminal.stationID, it.isRealtime)
                }
            }
        }
        val bus = mutableMapOf<String, List<BusAlternativeSnapshot.BusDeparture>>()
        for (routeStop in data.bus) {
            val key = BusAlternativeSnapshot.busKey(routeStop.route.seq, routeStop.stop.seq)
            bus[key] = bus[key].orEmpty() + routeStop.arrival.mapNotNull { busDeparture(it, routeStop.minutes, nowMinute) }
        }
        return BusAlternativeSnapshot(shuttle, subway, stationMinutes, bus)
    }

    private fun busDeparture(
        arrival: BusAlternativeRouteQuery.Arrival1,
        stopOffset: Int,
        nowMinute: Int,
    ): BusAlternativeSnapshot.BusDeparture? {
        val live = arrival.minutes
        val arrivalTime = arrival.arrivalTime
        val time = arrival.time
        val minutes = when {
            arrival.isRealtime && live != null -> live
            arrivalTime != null -> minutesFromNow(arrivalTime, nowMinute)
            // `time`은 노선 기점 출발: 이 정류장까지 오는 시간을 더한 뒤 지났는지 본다.
            time != null -> minutesFromNow(time, nowMinute, stopOffset)
            else -> null
        }
        if (minutes == null || minutes < 0) return null
        return BusAlternativeSnapshot.BusDeparture(
            minutes,
            arrival.isRealtime,
            arrival.destinationTravelMinutes.associate { it.destinationStopId to it.minutes },
        )
    }

    /**
     * [time] + [offset]분을 [nowMinute]부터의 분으로. 차이를 4시간 전부터 시작하는 하루로 접어,
     * 지난 4시간 안의 시각은 버리고 나머지는 다음에 오는 시각으로 본다.
     */
    fun minutesFromNow(time: LocalTime, nowMinute: Int, offset: Int = 0): Int? {
        val raw = time.hour * 60 + time.minute + offset - nowMinute
        val diff = Math.floorMod(raw + 240, 1440) - 240
        return if (diff >= 0) diff else null
    }
}
