package app.kobuggi.hyuabot.ui.bus

import androidx.annotation.StringRes
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.bus.realtime.BusSeoulTargetStop

/** 실시간 화면의 세 탭: 시내버스 · 강남역(서울) · 수원역. */
enum class BusTab { City, Seoul, Suwon }

/** 카드 하나(정류장 + 노선들 + 도착 목적지). */
data class BusSectionSpec(
    val stopId: Int,
    val routeIds: List<Int>,
    val routeNames: List<String>,
    val destinationStopId: Int? = null,
)

/** 탭 3개의 카드 배치와 기본 탭(iOS BusRealtimeLayout). */
data class BusRealtimeLayout(
    val defaultTab: BusTab,
    val city: List<BusSectionSpec>,
    val seoul: List<BusSectionSpec>,
    val suwon: List<BusSectionSpec>,
) {
    fun sections(tab: BusTab): List<BusSectionSpec> = when (tab) {
        BusTab.City -> city
        BusTab.Seoul -> seoul
        BusTab.Suwon -> suwon
    }

    val allSections: List<BusSectionSpec> get() = city + seoul + suwon

    companion object {
        const val ROUTE_10_1 = 216000068
        const val ROUTE_3102 = 216000061
        const val ROUTE_3100 = 216000026
        const val ROUTE_3101 = 216000043
        const val ROUTE_3100N = 216000096
        const val ROUTE_7070 = 216000104
        const val ROUTE_9090 = 200000015
        const val ROUTE_50 = 216000075
        const val ROUTE_62 = 216000016
        const val ROUTE_80A = 216000081
        const val ROUTE_80B = 216000082
        const val ROUTE_4_1 = 216000049

        private val routeNameById = mapOf(
            ROUTE_10_1 to "10-1", ROUTE_3102 to "3102", ROUTE_3100 to "3100", ROUTE_3101 to "3101",
            ROUTE_3100N to "3100N", ROUTE_7070 to "7070", ROUTE_9090 to "9090", ROUTE_50 to "50",
            ROUTE_62 to "62", ROUTE_80A to "80A", ROUTE_80B to "80B", ROUTE_4_1 to "4-1",
        )

        private fun section(stop: Int, routes: List<Int>, destination: Int? = null) = BusSectionSpec(
            stopId = stop,
            routeIds = routes,
            routeNames = routes.map { routeNameById.getValue(it) },
            destinationStopId = destination,
        )

        private fun seoul3100Family(stop: Int, destination: Int) =
            section(stop, listOf(ROUTE_3100, ROUTE_3101, ROUTE_3100N), destination)

        private fun uiwang3100Family() = section(226000038, listOf(ROUTE_3100, ROUTE_3100N), 216000048)

        fun forGroup(group: BusLocationGroup?, seoulTarget: BusSeoulTargetStop): BusRealtimeLayout {
            val target = seoulTarget.stopID
            return when (group) {
                BusLocationGroup.Seocho -> seoulStation(121000060)
                BusLocationGroup.Yangjae -> seoulStation(121000970)
                BusLocationGroup.Gyodae -> seoulStation(121000929)
                BusLocationGroup.Gangnam -> seoulStation(121000974)
                BusLocationGroup.YangjaeForest -> seoulStation(121000220)
                BusLocationGroup.SuwonStation -> suwonStation()
                BusLocationGroup.UiwangTollgate -> uiwang()
                BusLocationGroup.Artist -> cityOnly(artistCity(), target)
                BusLocationGroup.Jungang -> cityOnly(jungangCity(), target)
                BusLocationGroup.Campus -> cityOnly(campusCity(), target)
                BusLocationGroup.SangnoksuHandae -> cityOnly(sangnoksuCity(), target)
                BusLocationGroup.Kitech -> kitech(target)
                BusLocationGroup.Dormitory -> dormitory(target)
                BusLocationGroup.Gwangmyeong -> cityOnly(listOf(section(213000487, listOf(ROUTE_50), 216000117)), target)
                null -> default(target)
            }
        }

        private fun default(target: Int): BusRealtimeLayout = BusRealtimeLayout(
            defaultTab = BusTab.City,
            city = listOf(
                section(216000379, listOf(ROUTE_10_1), 216000138),
                section(216000138, listOf(ROUTE_10_1), 216000378),
            ),
            seoul = listOf(section(216000379, listOf(ROUTE_3102), target), seoul3100Family(216000719, target)),
            suwon = listOf(section(216000070, listOf(ROUTE_7070, ROUTE_9090), 202000208)),
        )

        private fun cityOnly(city: List<BusSectionSpec>, target: Int): BusRealtimeLayout =
            default(target).copy(city = city)

        private fun artistCity() = listOf(
            section(216000759, listOf(ROUTE_50), 213000487),
            section(216000074, listOf(ROUTE_62)),
            section(216000077, listOf(ROUTE_80B)),
        )

        private fun jungangCity() = listOf(
            section(217000264, listOf(ROUTE_62)),
            section(217000140, listOf(ROUTE_80B)),
        )

        private fun campusCity() = listOf(
            section(216000379, listOf(ROUTE_10_1), 216000138),
            section(216000152, listOf(ROUTE_62)),
        )

        private fun sangnoksuCity() = listOf(
            section(216000138, listOf(ROUTE_10_1), 216000378),
            section(216000722, listOf(ROUTE_4_1), 216000691),
        )

        private fun kitech(target: Int) = default(target).copy(
            city = listOf(
                section(216000381, listOf(ROUTE_10_1), 216000138),
                section(216000691, listOf(ROUTE_4_1)),
            ),
            seoul = seoulCampusSections(216000381, target),
        )

        private fun dormitory(target: Int) = default(target).copy(
            city = listOf(
                section(216000383, listOf(ROUTE_10_1), 216000138),
                section(216000028, listOf(ROUTE_80A)),
            ),
            seoul = seoulCampusSections(216000383, target),
        )

        private fun seoulStation(stop: Int) = default(BusSeoulTargetStop.GANGNAM.stopID).copy(
            defaultTab = BusTab.Seoul,
            seoul = listOf(
                section(stop, listOf(ROUTE_3102), 216000378),
                seoul3100Family(stop, 216000048),
            ),
        )

        private fun suwonStation() = default(BusSeoulTargetStop.GANGNAM.stopID).copy(
            defaultTab = BusTab.Suwon,
            suwon = listOf(section(202000106, listOf(ROUTE_7070, ROUTE_9090), 216000141)),
        )

        private fun uiwang() = default(BusSeoulTargetStop.GANGNAM.stopID).copy(
            defaultTab = BusTab.Seoul,
            seoul = listOf(section(226000038, listOf(ROUTE_3102), 216000378), uiwang3100Family()),
        )

        private fun seoulCampusSections(stop: Int, target: Int) = listOf(
            section(stop, listOf(ROUTE_3102), target),
            seoul3100Family(216000719, target),
        )
    }
}

/** 카드 머리의 정류장 이름 · 방면(목적지) 이름. 리소스가 아직 없는 정류장은 null이라 호출하는 쪽이 대체 글자를 쓴다. */
object BusStopNames {
    @StringRes
    fun stopNameRes(stopId: Int): Int? = when (stopId) {
        216000138 -> R.string.bus_stop_sangnoksu_station
        216000759 -> R.string.bus_stop_terminal
        213000487 -> R.string.bus_stop_gwangmyeong_station
        216000379 -> R.string.bus_stop_convention
        216000381 -> R.string.bus_stop_cluster
        216000383 -> R.string.bus_stop_dormitory
        216000719 -> R.string.bus_stop_main_gate
        216000070 -> R.string.bus_stop_entrance
        226000038 -> R.string.bus_stop_uiwang_tollgate
        216000074 -> R.string.bus_stop_seongeo_park
        216000077 -> R.string.bus_stop_ansan_terminal
        217000264 -> R.string.bus_stop_jungang_exit2
        217000140 -> R.string.bus_stop_jungang_exit1
        216000152 -> R.string.bus_stop_seongan_entrance
        216000722 -> R.string.bus_stop_hanyangdae_exit2
        216000690, 216000691 -> R.string.bus_stop_daengigol
        216000028 -> R.string.bus_stop_technopark
        202000106 -> R.string.bus_stop_suwon_station
        121000060 -> R.string.bus_stop_seocho
        121000929 -> R.string.bus_stop_gyodae
        121000974 -> R.string.bus_stop_gangnam
        121000970 -> R.string.bus_stop_yangjae
        121000220 -> R.string.bus_stop_yangjae_forest
        else -> null
    }

    /** 목적지 정류장이 정해져 있지 않은 카드의 방면(정류장별). */
    @StringRes
    fun defaultDirectionRes(stopId: Int): Int? = when (stopId) {
        216000074, 217000264 -> R.string.bus_stop_seongan_entrance
        216000077, 217000140 -> R.string.bus_stop_technopark
        216000152 -> R.string.bus_direction_jungang
        216000691 -> R.string.bus_direction_hanyangdae_station
        216000028 -> R.string.bus_direction_jungang_terminal
        216000690 -> R.string.bus_direction_ansan
        else -> null
    }

    /** 방면 문구용 짧은 이름. 짧은 이름이 따로 있는 정류장은 그것을, 없으면 [stopNameRes]. */
    @StringRes
    fun destinationNameRes(stopId: Int): Int? = when (stopId) {
        216000138 -> R.string.home_bus_destination_sangnoksu_button
        216000378 -> R.string.home_bus_stop_convention_short
        216000048 -> R.string.bus_stop_main_gate
        202000208 -> R.string.bus_stop_suwon_station
        216000141 -> R.string.bus_stop_entrance
        216000117 -> R.string.bus_stop_terminal
        else -> stopNameRes(stopId)
    }
}
