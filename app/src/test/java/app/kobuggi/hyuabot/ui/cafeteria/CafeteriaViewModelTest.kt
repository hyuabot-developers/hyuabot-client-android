package app.kobuggi.hyuabot.ui.cafeteria

import app.kobuggi.hyuabot.CafeteriaPageQuery
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaRepository
import app.kobuggi.hyuabot.service.time.CampusTime
import app.kobuggi.hyuabot.service.time.MealPeriod
import app.kobuggi.hyuabot.test.MainDispatcherRule
import app.kobuggi.hyuabot.test.UserPreferencesRepositoryTestFactory
import com.apollographql.cache.normalized.FetchPolicy
import java.io.IOException
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CafeteriaViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var factory: UserPreferencesRepositoryTestFactory
    private val repository = FakeCafeteriaRepository()
    private var now: ZonedDateTime = at(2026, 11, 9, 12, 50)

    @After
    fun tearDown() {
        if (::factory.isInitialized) factory.cleanUp()
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int) =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, CampusTime.ZONE)

    private fun TestScope.viewModel(): CafeteriaViewModel {
        factory = UserPreferencesRepositoryTestFactory(this)
        return CafeteriaViewModel(repository, factory.create()) { now }.also { vm ->
            backgroundScope.launch { vm.state.collect {} }
        }
    }

    @Test
    fun startPicksMealByTimeOfDay() = runTest {
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()

        assertEquals(LocalDate.of(2026, 11, 9), vm.state.value.date)
        assertEquals(MealPeriod.LUNCH, vm.state.value.meal)
        assertTrue(vm.state.value.isToday)
    }

    @Test
    fun startAfterTwentyOpensTomorrowBreakfast() = runTest {
        now = at(2026, 11, 9, 20, 30)
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()

        assertEquals(LocalDate.of(2026, 11, 10), vm.state.value.date)
        assertEquals(MealPeriod.BREAKFAST, vm.state.value.meal)
        assertEquals(false, vm.state.value.isToday)
    }

    @Test
    fun externalTabSkipsAutomaticSelection() = runTest {
        now = at(2026, 11, 9, 20, 30)
        val vm = viewModel()
        vm.start("dinner")
        advanceUntilIdle()

        assertEquals(LocalDate.of(2026, 11, 9), vm.state.value.date)
        assertEquals(MealPeriod.DINNER, vm.state.value.meal)
    }

    @Test
    fun startRunsOnlyOnce() = runTest {
        val vm = viewModel()
        vm.start("dinner")
        vm.selectMeal(MealPeriod.BREAKFAST)
        vm.start("lunch")
        advanceUntilIdle()

        assertEquals(MealPeriod.BREAKFAST, vm.state.value.meal)
    }

    @Test
    fun selectingDateRepicksMealFromNow() = runTest {
        val vm = viewModel()
        vm.start("breakfast")
        vm.select(LocalDate.of(2026, 11, 12))
        advanceUntilIdle()

        assertEquals(LocalDate.of(2026, 11, 12), vm.state.value.date)
        assertEquals(MealPeriod.LUNCH, vm.state.value.meal)
    }

    @Test
    fun loadsRequestedDateWithCampusFallbackToErica() = runTest {
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()

        assertEquals(LocalDate.of(2026, 11, 9) to 2, repository.calls.first())
        repository.calls.clear()
        vm.select(LocalDate.of(2026, 11, 20))
        advanceUntilIdle()
        assertEquals(LocalDate.of(2026, 11, 20) to 2, repository.calls.first())
    }

    @Test
    fun successPrefetchesNeighbourDays() = runTest {
        repository.result = Result.success(listOf(cafeteria(12, "중식", "김치찌개")))
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()

        val dates = repository.calls.map { it.first }
        assertEquals(LocalDate.of(2026, 11, 9), dates.first())
        assertTrue(LocalDate.of(2026, 11, 8) in dates)
        assertTrue(LocalDate.of(2026, 11, 10) in dates)
    }

    @Test
    fun movingToPrefetchedDayNeverShowsLoading() = runTest {
        repository.result = Result.success(listOf(cafeteria(12, "중식", "김치찌개")))
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()

        val loads = mutableListOf<CafeteriaLoad>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect { if (it.date == LocalDate.of(2026, 11, 10)) loads += it.load } }
        vm.select(LocalDate.of(2026, 11, 10))
        advanceUntilIdle()

        assertTrue(loads.isNotEmpty())
        assertTrue(loads.none { it is CafeteriaLoad.Loading })
    }

    @Test
    fun failedLoadDoesNotPrefetch() = runTest {
        repository.result = Result.failure(IOException())
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()

        assertEquals(listOf(LocalDate.of(2026, 11, 9) to 2), repository.calls)
    }

    @Test
    fun successBecomesReadyWithSources() = runTest {
        repository.result = Result.success(listOf(cafeteria(12, "중식", "김치찌개")))
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()

        val load = vm.state.value.load as CafeteriaLoad.Ready
        assertEquals(listOf(12), load.sources.map { it.seq })
        assertEquals("11:00-14:00", load.sources.single().runningTime(MealPeriod.LUNCH))
    }

    @Test
    fun failureBecomesFailedAndRetryReloads() = runTest {
        repository.result = Result.failure(IOException())
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()
        assertEquals(CafeteriaLoad.Failed, vm.state.value.load)

        repository.result = Result.success(listOf(cafeteria(12, "중식", "김치찌개")))
        vm.retry()
        advanceUntilIdle()
        assertTrue(vm.state.value.load is CafeteriaLoad.Ready)
    }

    @Test
    fun tickMovesTodayAndNowMinutes() = runTest {
        val vm = viewModel()
        vm.start(null)
        now = at(2026, 11, 10, 0, 5)
        vm.tick()
        advanceUntilIdle()

        assertEquals(LocalDate.of(2026, 11, 10), vm.state.value.today)
        assertEquals(5, vm.state.value.nowMinutes)
    }

    @Test
    fun todaySourcesAreFetchedForToday() = runTest {
        repository.result = Result.failure(IOException())
        val vm = viewModel()
        vm.start(null)
        vm.select(LocalDate.of(2026, 11, 12))
        advanceUntilIdle()

        repository.result = Result.success(listOf(cafeteria(13, "중식", "비빔밥")))
        val sources = vm.todaySources()
        assertEquals(listOf(13), sources?.map { it.seq })
        assertEquals(LocalDate.of(2026, 11, 9), repository.calls.last().first)
    }

    @Test
    fun todaySourcesReuseLoadedToday() = runTest {
        repository.result = Result.success(listOf(cafeteria(13, "중식", "비빔밥")))
        val vm = viewModel()
        vm.start(null)
        vm.select(LocalDate.of(2026, 11, 12))
        advanceUntilIdle()
        repository.calls.clear()

        assertEquals(listOf(13), vm.todaySources()?.map { it.seq })
        assertTrue(repository.calls.isEmpty())
    }

    @Test
    fun todaySourcesAreNullWhenFetchFails() = runTest {
        repository.result = Result.failure(IOException())
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()

        assertNull(vm.todaySources())
    }

    @Test
    fun retryKeepsLastReadyWhenReloadFails() = runTest {
        repository.result = Result.success(listOf(cafeteria(12, "중식", "김치찌개")))
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()
        val ready = vm.state.value.load

        repository.result = Result.failure(IOException())
        vm.retry()
        advanceUntilIdle()
        assertEquals(ready, vm.state.value.load)
    }

    private fun cafeteria(seq: Int, type: String, food: String) = CafeteriaPageQuery.Cafeterium(
        __typename = "Cafeterium",
        seq = seq,
        name = "Cafeteria $seq",
        latitude = 0.0,
        longitude = 0.0,
        runningTime = CafeteriaPageQuery.RunningTime(
            __typename = "RunningTime",
            breakfast = null,
            lunch = "11:00-14:00",
            dinner = "17:00-19:00",
        ),
        menus = listOf(CafeteriaPageQuery.Menu(__typename = "Menu", type = type, food = food, price = "0")),
    )

    private class FakeCafeteriaRepository : CafeteriaRepository {
        var result: Result<List<CafeteriaPageQuery.Cafeterium>> = Result.success(emptyList())
        val calls = mutableListOf<Pair<LocalDate, Int>>()

        override suspend fun fetchCafeterias(
            date: LocalDate,
            campusId: Int,
            fetchPolicy: FetchPolicy,
        ): Result<List<CafeteriaPageQuery.Cafeterium>> {
            calls += date to campusId
            return result
        }
    }
}
