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
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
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

    private fun createViewModel(scope: TestScope, repository: FakeShuttleRepository): ShuttleViewModel {
        repositoryFactory = UserPreferencesRepositoryTestFactory(scope)
        return ShuttleViewModel(
            repositoryFactory.create(),
            repository,
            ShuttlePresenceService(ApplicationProvider.getApplicationContext()),
        )
    }

    /** 기숙사 정류장 하나만 담은 응답. [noticeTitle]로 어느 응답이 반영됐는지 구분한다. */
    private fun realtimeData(noticeTitle: String, holidayType: String? = null): ShuttleRealtimePageQuery.Data =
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
}
