package app.kobuggi.hyuabot.ui.map

import android.os.SystemClock
import app.kobuggi.hyuabot.MapBuildingCatalogQuery
import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex

/** 모든 건물과 강의실. 실패하면 예외를 던진다. */
fun interface MapCatalogFetcher {
    suspend fun fetch(): List<CatalogBuilding>
}

/**
 * 건물 목록(모든 건물과 강의실). 앱이 떠 있는 동안 한 번만 받아 메모리에 두고, 24시간이 지나면 지도 화면이 뜰 때 다시 받는다.
 * 받기 전이나 처음부터 실패했으면 null이라 검색은 서버 검색으로 돌아간다. 다시 받다가 실패하면 가지고 있던 목록을 그대로 쓴다.
 */
@Singleton
class MapBuildingCatalog(private val fetcher: MapCatalogFetcher, private val now: () -> Long) {
    @Inject
    constructor(apolloClient: ApolloClient) : this(ApolloMapCatalogFetcher(apolloClient), SystemClock::elapsedRealtime)

    private val _buildings = MutableStateFlow<List<CatalogBuilding>?>(null)
    val buildings: StateFlow<List<CatalogBuilding>?> = _buildings.asStateFlow()

    private var loadedAt: Long? = null
    private val loading = Mutex()

    /** 목록이 없거나 24시간이 지났고 받는 중이 아닐 때만 받는다. */
    suspend fun refreshIfNeeded() {
        loadedAt?.let { if (now() - it < MapCatalogLogic.CATALOG_TTL_MS) return }
        if (!loading.tryLock()) return
        try {
            _buildings.value = fetcher.fetch()
            loadedAt = now()
        } catch (cancelled: kotlin.coroutines.cancellation.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // 실패: 다음에 지도 화면이 뜨거나 검색을 다시 시도할 때 다시 받는다.
        } finally {
            loading.unlock()
        }
    }
}

internal class ApolloMapCatalogFetcher(private val apolloClient: ApolloClient) : MapCatalogFetcher {
    override suspend fun fetch(): List<CatalogBuilding> {
        // 목록은 이 클래스가 들고 있으므로 Apollo 캐시에는 넣지 않는다(캐시 우선으로 읽으면 다시 받지 않는다).
        val response = apolloClient.query(MapBuildingCatalogQuery())
            .fetchPolicy(FetchPolicy.NetworkOnly).doNotStore(true).execute()
        val data = response.data?.building
        if (response.exception != null || data.isNullOrEmpty()) error("building catalog failed")
        return data.map { building ->
            CatalogBuilding(
                key = MapCatalogLogic.buildingKey(building.seq, building.name),
                name = building.name,
                latitude = building.latitude,
                longitude = building.longitude,
                url = building.url,
                rooms = building.rooms.map { CatalogRoom(it.name, it.number) },
            )
        }
    }
}
