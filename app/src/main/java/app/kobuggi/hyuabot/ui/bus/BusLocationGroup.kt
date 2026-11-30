package app.kobuggi.hyuabot.ui.bus

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** 현재 위치에 맞춰 카드 배치를 고르는 위치 그룹(iOS BusLocationGroup). */
enum class BusLocationGroup(val anchors: List<BusAnchor>) {
    Seocho(listOf(BusAnchor(37.4919667, 127.0086833))),
    Yangjae(listOf(BusAnchor(37.4827, 127.0355333))),
    Gyodae(listOf(BusAnchor(37.4940833, 127.01565))),
    Gangnam(listOf(BusAnchor(37.49575, 127.02835))),
    YangjaeForest(listOf(BusAnchor(37.4708, 127.0383833))),
    SuwonStation(listOf(BusAnchor(37.2673667, 127.0008833))),
    UiwangTollgate(listOf(BusAnchor(37.3485167, 126.9845))),
    Artist(listOf(BusAnchor(37.31945164682341, 126.8455453372041))),
    Jungang(listOf(BusAnchor(37.3147818, 126.8397399))),
    Campus(
        listOf(
            BusAnchor(37.29875417910844, 126.83784054072336),
            BusAnchor(37.2995897, 126.8372216),
            BusAnchor(37.3007667, 126.8372333),
            BusAnchor(37.3033333, 126.8442833),
        ),
    ),
    SangnoksuHandae(listOf(BusAnchor(37.3023167, 126.8652667), BusAnchor(37.308494476826155, 126.85310236423418))),
    Kitech(listOf(BusAnchor(37.2952667, 126.8384667))),
    Dormitory(listOf(BusAnchor(37.2939833, 126.83535), BusAnchor(37.29339607529377, 126.83630604103446))),
    Gwangmyeong(listOf(BusAnchor(37.41755, 126.8843167))),
    ;

    companion object {
        const val MATCH_RADIUS_METERS = 2_500.0

        /** 가장 가까운 기준점이 2.5km 안에 있으면 그 그룹, 아니면 null. */
        fun resolve(latitude: Double, longitude: Double): BusLocationGroup? {
            var nearest: BusLocationGroup? = null
            var nearestDistance = Double.POSITIVE_INFINITY
            for (group in entries) {
                for (anchor in group.anchors) {
                    val distance = distanceMeters(latitude, longitude, anchor.latitude, anchor.longitude)
                    if (distance < nearestDistance) {
                        nearestDistance = distance
                        nearest = group
                    }
                }
            }
            return if (nearestDistance <= MATCH_RADIUS_METERS) nearest else null
        }

        private const val EARTH_RADIUS_METERS = 6_371_000.0

        internal fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
            return 2 * EARTH_RADIUS_METERS * asin(sqrt(a))
        }
    }
}

data class BusAnchor(val latitude: Double, val longitude: Double)

/** 위치 확인 결과가 현재 그룹에 주는 영향(iOS BusLocationGroupEvent). */
sealed interface BusLocationEvent {
    data class Located(val group: BusLocationGroup?) : BusLocationEvent

    data object AuthorizationUnavailable : BusLocationEvent

    data class Failed(val isTransient: Boolean) : BusLocationEvent

    fun nextGroup(current: BusLocationGroup?): BusLocationGroup? = when (this) {
        is Located -> group
        AuthorizationUnavailable -> null
        is Failed -> if (isTransient) current else null
    }
}
