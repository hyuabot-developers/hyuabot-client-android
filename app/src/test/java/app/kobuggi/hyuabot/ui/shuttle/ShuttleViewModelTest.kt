package app.kobuggi.hyuabot.ui.shuttle

import android.app.Application
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.test.core.app.ApplicationProvider
import app.kobuggi.hyuabot.ShuttleLocationQuery
import app.kobuggi.hyuabot.ShuttleRealtimePageQuery
import app.kobuggi.hyuabot.ShuttleWidgetQuery
import app.kobuggi.hyuabot.service.ShuttlePresenceService
import app.kobuggi.hyuabot.service.shuttle.ShuttleRepository
import app.kobuggi.hyuabot.test.MainDispatcherRule
import app.kobuggi.hyuabot.test.UserPreferencesRepositoryTestFactory
import com.apollographql.cache.normalized.FetchPolicy
import java.io.IOException
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import app.kobuggi.hyuabot.service.appauth.AppRequestHeadersInterceptor
import app.kobuggi.hyuabot.service.appauth.AppSessionManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 받기 규칙: 한 번의 NetworkOnly 요청, 실패 처리, 늦게 온 이전 응답 무시. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class ShuttleViewModelTest {
    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var repositoryFactory: UserPreferencesRepositoryTestFactory

    @org.junit.Before
    fun resetProcessMemory() {
        ShuttleViewModel.resetProcessMemory()
    }

    @After
    fun tearDown() {
        if (this::repositoryFactory.isInitialized) repositoryFactory.cleanUp()
    }

    @Test
    fun fetchUsesOneNetworkOnlyRealtimeQuery() = runTest {
        val repository = FakeShuttleRepository()
        repository.responses.add(CompletableDeferred(Result.success(realtimeData("a"))))
        val viewModel = createViewModel(this, repository)
        runCurrent()

        viewModel.fetch()
        runCurrent()

        assertEquals(1, repository.realtimeCalls.size)
        assertEquals(FetchPolicy.NetworkOnly, repository.realtimeCalls.single().second)
        assertEquals(
            listOf("dormitory_o", "shuttlecock_o", "station", "terminal", "jungang_stn", "shuttlecock_i"),
            repository.realtimeCalls.single().first.shuttleStops.map { it.name },
        )
        assertEquals(0, repository.departuresCalls)
    }

    @Test
    fun identicalPollAndClockTicksDoNotPublishNewState() = runTest {
        val repository = FakeShuttleRepository()
        val data = realtimeData("a")
        repeat(2) { repository.responses.add(CompletableDeferred(Result.success(data.copy()))) }
        val viewModel = createViewModel(this, repository)
        val published = mutableListOf<ShuttleUiState>()
        backgroundScope.launch { viewModel.state.collect { published += it } }
        runCurrent()

        viewModel.fetch()
        runCurrent()
        val afterFirst = published.size
        // 같은 응답을 다시 받고, 10초 시계가 세 번 돈다(표시는 그대로).
        viewModel.fetch()
        advanceTimeBy(30_001)
        runCurrent()

        assertTrue(published.last() is ShuttleUiState.Ready)
        assertEquals(afterFirst, published.size)
    }

    @Test
    fun homeWeatherFieldsReachReadyState() = runTest {
        val repository = FakeShuttleRepository()
        val weather = ShuttleRealtimePageQuery.HomeWeather(
            __typename = "HomeWeather",
            expiresAt = ZonedDateTime.now().plusHours(1),
            currentTemperature = 3.6,
            currentPrecipitationType = "SNOW",
            primaryCondition = "RAIN",
            precipitationStartAt = null,
            precipitationType = "RAIN",
        )
        repository.responses.add(CompletableDeferred(Result.success(realtimeData("a", homeWeather = weather))))
        val viewModel = createViewModel(this, repository)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.fetch()
        runCurrent()

        val ready = viewModel.state.value as ShuttleUiState.Ready
        assertEquals(ShuttleWeather.Condition.Snow, ready.weather?.condition)
        assertEquals(ShuttleWeather.Precipitation.Now, ready.weather?.precipitation)
        assertEquals(4, ready.weather?.temperature)
    }

    @Test
    fun failureWithoutPriorDataIsFailed() = runTest {
        val repository = FakeShuttleRepository()
        repository.responses.add(CompletableDeferred(Result.failure(IOException())))
        val viewModel = createViewModel(this, repository)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.fetch()
        runCurrent()

        assertEquals(ShuttleUiState.Failed, viewModel.state.value)
    }

    @Test
    fun failureAfterSuccessKeepsDataAsStale() = runTest {
        val repository = FakeShuttleRepository()
        repository.responses.add(CompletableDeferred(Result.success(realtimeData("a"))))
        repository.responses.add(CompletableDeferred(Result.failure(IOException())))
        val viewModel = createViewModel(this, repository)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.fetch()
        runCurrent()
        assertFalse((viewModel.state.value as ShuttleUiState.Ready).isStale)
        viewModel.fetch()
        runCurrent()

        assertTrue((viewModel.state.value as ShuttleUiState.Ready).isStale)
    }

    @Test
    fun staleResponseDoesNotReplaceNewerResponse() = runTest {
        val repository = FakeShuttleRepository()
        val first = CompletableDeferred<Result<ShuttleRealtimePageQuery.Data>>()
        val second = CompletableDeferred<Result<ShuttleRealtimePageQuery.Data>>()
        repository.responses.add(first)
        repository.responses.add(second)
        val viewModel = createViewModel(this, repository)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        backgroundScope.launch { viewModel.fetch() }
        backgroundScope.launch { viewModel.fetch() }
        runCurrent()
        second.complete(Result.success(realtimeData("newer")))
        runCurrent()
        first.complete(Result.success(realtimeData("older")))
        runCurrent()

        val ready = viewModel.state.value as ShuttleUiState.Ready
        assertEquals(listOf("newer"), ready.notices.map { it.title })
    }

    @Test
    fun alternativeRequestIncludesTheFourDashOneStationPair() = runTest {
        val repository = FakeShuttleRepository()
        repository.responses.add(CompletableDeferred(Result.success(realtimeData("a"))))
        val viewModel = createViewModel(this, repository)
        runCurrent()

        viewModel.fetch()
        runCurrent()

        val pairs = repository.realtimeCalls.single().first.alternativeInput.map { it.route to it.stop }
        assertTrue(216000049 to 216000722 in pairs)
        assertTrue(216000068 to 216000138 in pairs)
    }

    @Test
    fun serverHaltHolidayShowsTheHaltStateOnAnyDay() = runTest {
        val repository = FakeShuttleRepository()
        repository.responses.add(CompletableDeferred(Result.success(realtimeData("a", holidayType = "halt"))))
        val viewModel = createViewModel(this, repository)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.fetch()
        runCurrent()

        val content = (viewModel.state.value as ShuttleUiState.Ready).model.content
        assertTrue((content as ShuttleContent.OtherTransitOnly).halted)
    }

    @Test
    fun otherHolidayTypesAndNoHolidayAreNotHalt() = runTest {
        val repository = FakeShuttleRepository()
        repository.responses.add(CompletableDeferred(Result.success(realtimeData("a", holidayType = "weekends"))))
        val viewModel = createViewModel(this, repository)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.fetch()
        runCurrent()

        val content = (viewModel.state.value as ShuttleUiState.Ready).model.content
        assertFalse(content is ShuttleContent.OtherTransitOnly && content.halted)
    }

    // ───────────────────────── 즐겨찾기 ─────────────────────────

    @Test
    fun savedFavoritesOpenTheFavoritesTabByDefault() = runTest {
        val repository = FakeShuttleRepository()
        repository.responses.add(CompletableDeferred(Result.success(realtimeData("a"))))
        val (viewModel, _) = createViewModelWithPreferences(this, repository, "dormitory_o|STATION")
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.fetch()
        runCurrent()

        assertTrue(viewModel.favoritesMode.value)
        val favorites = (viewModel.state.value as ShuttleUiState.Ready).favorites
        assertEquals(listOf(ShuttleFavorite(ShuttleStop.DormitoryOut, ShuttleDirection.Station)), favorites?.map { it.favorite })
    }

    @Test
    fun withoutFavoritesTheStopScreenStaysAndAddingOneDoesNotSwitch() = runTest {
        val repository = FakeShuttleRepository()
        repository.responses.add(CompletableDeferred(Result.success(realtimeData("a"))))
        val (viewModel, _) = createViewModelWithPreferences(this, repository)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        viewModel.fetch()
        runCurrent()
        assertFalse(viewModel.favoritesMode.value)

        viewModel.toggleFavorite(ShuttleStop.DormitoryOut, ShuttleDirection.Station)
        runCurrent()

        assertEquals(1, viewModel.favorites.value.size)
        assertFalse(viewModel.favoritesMode.value)
        assertEquals(null, (viewModel.state.value as ShuttleUiState.Ready).favorites)
    }

    @Test
    fun choosingAStopOrNearestLeavesFavoritesAndTheTabCanBeReselected() = runTest {
        val repository = FakeShuttleRepository()
        val (viewModel, _) = createViewModelWithPreferences(this, repository, "dormitory_o|STATION")
        runCurrent()
        assertTrue(viewModel.favoritesMode.value)

        viewModel.selectStop(ShuttleStop.Station)
        assertFalse(viewModel.favoritesMode.value)
        viewModel.selectFavorites()
        assertTrue(viewModel.favoritesMode.value)
        viewModel.returnToNearest()
        assertFalse(viewModel.favoritesMode.value)
    }

    @Test
    fun removingTheLastFavoriteFallsBackToTheStopScreen() = runTest {
        val repository = FakeShuttleRepository()
        repository.responses.add(CompletableDeferred(Result.success(realtimeData("a"))))
        val (viewModel, _) = createViewModelWithPreferences(this, repository, "dormitory_o|STATION")
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        viewModel.fetch()
        runCurrent()
        assertTrue(viewModel.favoritesMode.value)

        viewModel.toggleFavorite(ShuttleStop.DormitoryOut, ShuttleDirection.Station)
        runCurrent()

        assertFalse(viewModel.favoritesMode.value)
        val ready = viewModel.state.value as ShuttleUiState.Ready
        assertEquals(null, ready.favorites)
        assertEquals(ShuttleStop.DormitoryOut, ready.model.stop)
    }

    @Test
    fun favoritesTabSurvivesANewViewModelInTheSameProcess() = runTest {
        val repository = FakeShuttleRepository()
        val (first, preferences) = createViewModelWithPreferences(this, repository, "dormitory_o|STATION")
        runCurrent()
        assertTrue(first.favoritesMode.value)
        first.selectStop(ShuttleStop.Station)

        val second = ShuttleViewModel(preferences, repository, presenceService())
        runCurrent()

        // 직접 고른 정류장이 남고, 즐겨찾기 탭으로 다시 바뀌지 않는다.
        assertFalse(second.favoritesMode.value)
        assertEquals(ShuttleStop.Station, second.selectedStop.value)
    }

    @Test
    fun stateStaysLoadingUntilFavoritesAreRead() = runTest {
        val repository = FakeShuttleRepository()
        repository.responses.add(CompletableDeferred(Result.success(realtimeData("a"))))
        val (viewModel, _) = createViewModelWithPreferences(this, repository, "station|CAMPUS")
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        viewModel.fetch()
        runCurrent()

        // 응답에는 기숙사만 있어 즐겨찾기(한대앞) 카드를 만들 수 없다: 빈 본문 대신 실패.
        assertTrue(viewModel.favoritesMode.value)
        assertEquals(ShuttleUiState.Failed, viewModel.state.value)
    }

    private suspend fun createViewModelWithPreferences(
        scope: TestScope,
        repository: FakeShuttleRepository,
        vararg favorites: String,
    ): Pair<ShuttleViewModel, app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository> {
        repositoryFactory = UserPreferencesRepositoryTestFactory(scope)
        val preferences = repositoryFactory.create()
        favorites.forEach { preferences.toggleShuttleFavorite(it) }
        val viewModel = ShuttleViewModel(preferences, repository, presenceService())
        return viewModel to preferences
    }

    private fun createViewModel(scope: TestScope, repository: FakeShuttleRepository): ShuttleViewModel {
        repositoryFactory = UserPreferencesRepositoryTestFactory(scope)
        return ShuttleViewModel(
            repositoryFactory.create(),
            repository,
            presenceService(),
        )
    }

    /** 기숙사 정류장 하나만 담은 응답. [noticeTitle]로 어느 응답이 반영됐는지 구분한다. */
    private fun realtimeData(
        noticeTitle: String,
        holidayType: String? = null,
        homeWeather: ShuttleRealtimePageQuery.HomeWeather? = null,
    ): ShuttleRealtimePageQuery.Data =
        ShuttleRealtimePageQuery.Data(
            notices = listOf(
                ShuttleRealtimePageQuery.Notice(
                    __typename = "Notices",
                    notices = listOf(
                        ShuttleRealtimePageQuery.Notice1(
                            __typename = "Notice", title = noticeTitle, url = "https://hyuabot.app",
                            expiredAt = ZonedDateTime.now().plusDays(1),
                        ),
                    ),
                ),
            ),
            homeWeather = homeWeather,
            shuttle = ShuttleRealtimePageQuery.Shuttle(
                __typename = "Shuttle",
                holiday = holidayType?.let { ShuttleRealtimePageQuery.Holiday(__typename = "ShuttleHoliday", type = it) },
                stops = listOf(
                    ShuttleRealtimePageQuery.Stop(
                        __typename = "ShuttleStop",
                        latitude = 37.3,
                        longitude = 126.8,
                        name = "dormitory_o",
                        timetable = ShuttleRealtimePageQuery.Timetable(
                            __typename = "Timetable", order = emptyList(), destination = emptyList(),
                        ),
                    ),
                ),
            ),
            subway = emptyList(),
            subwayTimetable = emptyList(),
            transferBus = emptyList(),
            busAlternative = emptyList(),
        )

    private class FakeShuttleRepository : ShuttleRepository {
        val realtimeCalls = mutableListOf<Pair<ShuttleRealtimePageQuery, FetchPolicy>>()
        val responses = ArrayDeque<CompletableDeferred<Result<ShuttleRealtimePageQuery.Data>>>()
        var departuresCalls = 0

        override suspend fun fetchRealtimePage(
            query: ShuttleRealtimePageQuery,
            fetchPolicy: FetchPolicy,
        ): Result<ShuttleRealtimePageQuery.Data> {
            realtimeCalls += query to fetchPolicy
            return responses.removeFirst().await()
        }

        override suspend fun fetchDepartures(
            after: LocalTime,
            fetchPolicy: FetchPolicy,
        ): Result<List<ShuttleWidgetQuery.Stop>> {
            departuresCalls++
            return Result.failure(AssertionError("widget query must not be used"))
        }

        override suspend fun fetchLocations(fetchPolicy: FetchPolicy): Result<ShuttleLocationQuery.Shuttle> =
            Result.failure(IllegalStateException("offline"))
    }

    private fun presenceService(): ShuttlePresenceService {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        return ShuttlePresenceService(context, AppRequestHeadersInterceptor(AppSessionManager(context)))
    }
}
