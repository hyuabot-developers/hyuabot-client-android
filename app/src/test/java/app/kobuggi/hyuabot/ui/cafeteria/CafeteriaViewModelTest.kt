package app.kobuggi.hyuabot.ui.cafeteria

import app.kobuggi.hyuabot.CafeteriaPageQuery
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuReportSnapshot
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuReportTarget
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReportException
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReportFailure
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReportKind
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReportKindState
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReportRepository
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReports
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaRepository
import app.kobuggi.hyuabot.service.time.CampusTime
import app.kobuggi.hyuabot.service.time.MealPeriod
import app.kobuggi.hyuabot.test.MainDispatcherRule
import app.kobuggi.hyuabot.test.UserPreferencesRepositoryTestFactory
import com.apollographql.cache.normalized.FetchPolicy
import java.io.IOException
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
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
    private val reportRepository = FakeReportRepository()
    private var now: ZonedDateTime = at(2026, 11, 9, 12, 50)

    @After
    fun tearDown() {
        if (::factory.isInitialized) factory.cleanUp()
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int) =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, CampusTime.ZONE)

    private fun TestScope.viewModel(): CafeteriaViewModel {
        factory = UserPreferencesRepositoryTestFactory(this)
        return CafeteriaViewModel(repository, reportRepository, factory.create()) { now }.also { vm ->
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

        assertEquals(setOf(LocalDate.of(2026, 11, 9) to 2), repository.calls.toSet())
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

    /** Opens today's lunch, forgets the calls so far and returns the policies used once [minutes] have passed. */
    private fun TestScope.policiesAfter(minutes: Long, vm: CafeteriaViewModel): List<FetchPolicy> {
        vm.start(null)
        advanceUntilIdle()
        repository.policies.clear()
        now = now.plusMinutes(minutes)
        vm.tick()
        advanceUntilIdle()
        return repository.policies.toList()
    }

    @Test
    fun todayIsShownFromCacheThenCheckedOnTheServer() = runTest {
        repository.result = Result.success(listOf(cafeteria(12, "중식", "김치찌개")))
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()

        assertEquals(listOf(FetchPolicy.CacheOnly, FetchPolicy.NetworkOnly), repository.policies.take(2))
    }

    @Test
    fun photoUploadedLaterAppearsAfterFiveMinutes() = runTest {
        repository.result = Result.success(listOf(cafeteria(12, "중식", "김치찌개")))
        val vm = viewModel()
        assertTrue(policiesAfter(4, vm).isEmpty())

        repository.result = Result.success(listOf(cafeteria(12, "중식", "김치찌개", "https://example.com/a.jpg")))
        assertTrue(FetchPolicy.NetworkOnly in policiesAfter(1, vm))
        val menu = (vm.state.value.load as CafeteriaLoad.Ready).sources.single().menus.single()
        assertEquals("https://example.com/a.jpg", menu.imageUrl)
    }

    @Test
    fun failedRefreshKeepsMenusAndWaitsAgain() = runTest {
        repository.result = Result.success(listOf(cafeteria(12, "중식", "김치찌개")))
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()
        val ready = vm.state.value.load

        repository.result = Result.failure(IOException())
        assertTrue(FetchPolicy.NetworkOnly in policiesAfter(5, vm))
        assertEquals(ready, vm.state.value.load)
        assertTrue(policiesAfter(1, vm).isEmpty())
    }

    @Test
    fun onlyTheCampusOnScreenIsRefreshed() = runTest {
        repository.result = Result.success(listOf(cafeteria(12, "중식", "김치찌개")))
        factory = UserPreferencesRepositoryTestFactory(this)
        val preferences = factory.create()
        val vm = CafeteriaViewModel(repository, reportRepository, preferences) { now }
        backgroundScope.launch { vm.state.collect {} }
        vm.start(null)
        advanceUntilIdle()
        now = now.plusMinutes(4)
        preferences.setCampusID(1)
        advanceUntilIdle()

        // Erica's menus are six minutes old, Seoul's two.
        assertTrue(policiesAfter(2, vm).isEmpty())
    }

    @Test
    fun otherDaysAreNotRefreshed() = runTest {
        repository.result = Result.success(listOf(cafeteria(12, "중식", "김치찌개")))
        val vm = viewModel()
        vm.start(null)
        vm.select(LocalDate.of(2026, 11, 12))
        advanceUntilIdle()

        assertTrue(policiesAfter(10, vm).isEmpty())
    }

    private val today = LocalDate.of(2026, 11, 9)
    private val target = CafeteriaMenuReportTarget(11, "중식", "닭곰탕, 김치")
    private fun snapshot(soldOutCount: Int? = null, mine: Set<CafeteriaReportKind> = emptySet()) = CafeteriaMenuReportSnapshot(
        soldOut = soldOutCount?.let { CafeteriaReportKindState(visible = true, confirmed = false, count = it) } ?: CafeteriaReportKindState.None,
        changed = CafeteriaReportKindState.None,
        mine = mine,
    )

    @Test
    fun reportsShowOnlyOnTheirOwnDate() = runTest {
        reportRepository.reports = CafeteriaReports(today, mapOf(target to snapshot(soldOutCount = 2)))
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()
        assertEquals(snapshot(soldOutCount = 2), vm.state.value.reports[target])
        val fetches = reportRepository.fetches

        vm.select(today.plusDays(1))
        advanceUntilIdle()
        assertTrue(vm.state.value.reports.isEmpty())
        // Reports exist only for today; another date does not ask for them.
        assertEquals(fetches, reportRepository.fetches)
    }

    @Test
    fun sentReportReplacesOnlyItsRowAndIsAnnounced() = runTest {
        val other = target.copy(food = "만두카츠")
        reportRepository.reports = CafeteriaReports(today, mapOf(other to snapshot(soldOutCount = 4)))
        reportRepository.reply = Result.success(snapshot(mine = setOf(CafeteriaReportKind.SoldOut)))
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()
        val events = mutableListOf<CafeteriaReportEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }

        vm.sendReport(CafeteriaReportKind.SoldOut, target, withdraw = false)
        advanceUntilIdle()

        assertEquals(setOf(CafeteriaReportKind.SoldOut), vm.state.value.reports[target]?.mine)
        assertEquals(snapshot(soldOutCount = 4), vm.state.value.reports[other])
        assertEquals(listOf(CafeteriaReportEvent.Sent), events)
        assertEquals(listOf(Triple(CafeteriaReportKind.SoldOut, target, false)), reportRepository.sent)
    }

    @Test
    fun fetchStartedBeforeAReportCannotOverwriteItsReply() = runTest {
        reportRepository.reports = CafeteriaReports(today, emptyMap())
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()
        val gate = CompletableDeferred<Unit>()
        reportRepository.gate = gate
        reportRepository.reports = CafeteriaReports(today, mapOf(target to snapshot()))
        vm.refreshReports()
        advanceUntilIdle()

        reportRepository.reply = Result.success(snapshot(mine = setOf(CafeteriaReportKind.SoldOut)))
        vm.sendReport(CafeteriaReportKind.SoldOut, target, withdraw = false)
        advanceUntilIdle()
        // The server has saved the report by now; the stale fetch is dropped and fetched again.
        reportRepository.reports = CafeteriaReports(today, mapOf(target to snapshot(mine = setOf(CafeteriaReportKind.SoldOut))))
        val fetches = reportRepository.fetches
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(setOf(CafeteriaReportKind.SoldOut), vm.state.value.reports[target]?.mine)
        assertEquals(fetches + 1, reportRepository.fetches)
    }

    @Test
    fun fetchStartedWhileAReportIsSendingIsRetriedAfterTheReply() = runTest {
        reportRepository.reports = CafeteriaReports(today, mapOf(target to snapshot()))
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()
        val sendGate = CompletableDeferred<Unit>()
        reportRepository.sendGate = sendGate
        reportRepository.reply = Result.success(snapshot(mine = setOf(CafeteriaReportKind.SoldOut)))
        vm.sendReport(CafeteriaReportKind.SoldOut, target, withdraw = false)
        advanceUntilIdle()

        // This fetch reads the server before the report is saved and answers after the reply.
        val fetchGate = CompletableDeferred<Unit>()
        reportRepository.gate = fetchGate
        vm.refreshReports()
        advanceUntilIdle()
        sendGate.complete(Unit)
        advanceUntilIdle()
        reportRepository.gate = null
        reportRepository.reports = CafeteriaReports(today, mapOf(target to snapshot(mine = setOf(CafeteriaReportKind.SoldOut))))
        fetchGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(setOf(CafeteriaReportKind.SoldOut), vm.state.value.reports[target]?.mine)
    }

    @Test
    fun reportsLoadWhenTheSelectedDayBecomesToday() = runTest {
        now = at(2026, 11, 9, 21, 0)
        val tomorrow = today.plusDays(1)
        reportRepository.reports = CafeteriaReports(tomorrow, mapOf(target to snapshot(soldOutCount = 2)))
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()
        assertEquals(tomorrow, vm.state.value.date)
        assertEquals(0, reportRepository.fetches)

        now = at(2026, 11, 10, 8, 0)
        vm.tick()
        advanceUntilIdle()

        assertEquals(1, reportRepository.fetches)
        assertEquals(snapshot(soldOutCount = 2), vm.state.value.reports[target])
    }

    @Test
    fun menuNotFoundReloadsMenusFromTheNetwork() = runTest {
        reportRepository.reports = CafeteriaReports(today, emptyMap())
        reportRepository.reply = Result.failure(CafeteriaReportException(CafeteriaReportFailure.MenuNotFound))
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()
        val events = mutableListOf<CafeteriaReportEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        repository.policies.clear()

        vm.sendReport(CafeteriaReportKind.Changed, target, withdraw = false)
        advanceUntilIdle()

        assertEquals(FetchPolicy.NetworkOnly, repository.policies.first())
        assertEquals(listOf(CafeteriaReportEvent.MenuChanged), events)
    }

    @Test
    fun failedReportKeepsReportsAndSaysSo() = runTest {
        reportRepository.reports = CafeteriaReports(today, mapOf(target to snapshot(soldOutCount = 2)))
        reportRepository.reply = Result.failure(CafeteriaReportException(CafeteriaReportFailure.RateLimited))
        val vm = viewModel()
        vm.start(null)
        advanceUntilIdle()
        val events = mutableListOf<CafeteriaReportEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }

        vm.sendReport(CafeteriaReportKind.SoldOut, target, withdraw = true)
        advanceUntilIdle()

        assertEquals(snapshot(soldOutCount = 2), vm.state.value.reports[target])
        assertEquals(listOf(CafeteriaReportEvent.RateLimited), events)
    }

    private fun cafeteria(seq: Int, type: String, food: String, imageUrl: String? = null) = CafeteriaPageQuery.Cafeterium(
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
        menus = listOf(CafeteriaPageQuery.Menu(__typename = "Menu", type = type, food = food, price = "0", imageUrl = imageUrl)),
    )

    private class FakeCafeteriaRepository : CafeteriaRepository {
        var result: Result<List<CafeteriaPageQuery.Cafeterium>> = Result.success(emptyList())
        val calls = mutableListOf<Pair<LocalDate, Int>>()
        val policies = mutableListOf<FetchPolicy>()

        override suspend fun fetchCafeterias(
            date: LocalDate,
            campusId: Int,
            fetchPolicy: FetchPolicy,
        ): Result<List<CafeteriaPageQuery.Cafeterium>> {
            calls += date to campusId
            policies += fetchPolicy
            return result
        }
    }

    private class FakeReportRepository : CafeteriaReportRepository {
        var reports: CafeteriaReports? = null
        var reply: Result<CafeteriaMenuReportSnapshot> = Result.failure(CafeteriaReportException(CafeteriaReportFailure.Failed))
        var gate: CompletableDeferred<Unit>? = null
        var sendGate: CompletableDeferred<Unit>? = null
        var fetches = 0
        val sent = mutableListOf<Triple<CafeteriaReportKind, CafeteriaMenuReportTarget, Boolean>>()

        override suspend fun fetchReports(campusId: Int): CafeteriaReports? {
            fetches++
            val snapshot = reports
            gate?.await()
            return snapshot
        }

        override suspend fun send(kind: CafeteriaReportKind, target: CafeteriaMenuReportTarget, withdraw: Boolean): Result<CafeteriaMenuReportSnapshot> {
            sent += Triple(kind, target, withdraw)
            sendGate?.await()
            return reply
        }
    }
}
