package app.kobuggi.hyuabot.ui.bus

import app.kobuggi.hyuabot.test.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BusApproachSheetViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private var now = 0L
    private var calls = 0
    private val fetches = mutableListOf<Pair<Int, Int>>()

    /** 다음 응답. null이면 실패. [pending]이 있으면 그것이 끝날 때까지 기다린다. */
    private var next: BusApproachSheetModel? = model("A")
    private var pending: CompletableDeferred<Unit>? = null

    private fun model(name: String) = BusApproachSheetModel(name, emptyList())

    private fun viewModel() = BusApproachSheetViewModel(
        fetch = { routeId, stopId ->
            calls++
            fetches += routeId to stopId
            pending?.await()
            next
        },
        clock = { now },
    )

    @Test
    fun silentFailureKeepsReadyWhileFreshThenFailsWhenStale() = runTest {
        val vm = viewModel()
        vm.load(1, 2)
        advanceUntilIdle()
        assertEquals(BusSheetState.Ready(model("A")), vm.state.value)

        next = null
        now = 60_000L
        vm.load(1, 2, silent = true)
        advanceUntilIdle()
        assertEquals(BusSheetState.Ready(model("A")), vm.state.value)

        now = BusApproachSheetViewModel.STALE_MILLIS
        vm.load(1, 2, silent = true)
        advanceUntilIdle()
        assertEquals(BusSheetState.Failed, vm.state.value)
    }

    @Test
    fun silentSuccessAfterFailureBecomesReady() = runTest {
        next = null
        val vm = viewModel()
        vm.load(1, 2)
        advanceUntilIdle()
        assertEquals(BusSheetState.Failed, vm.state.value)

        next = model("B")
        vm.load(1, 2, silent = true)
        advanceUntilIdle()
        assertEquals(BusSheetState.Ready(model("B")), vm.state.value)
    }

    @Test
    fun nonSilentLoadAndTargetChangeResetToLoading() = runTest {
        val vm = viewModel()
        vm.load(1, 2)
        advanceUntilIdle()

        pending = CompletableDeferred()
        vm.load(1, 2)
        assertEquals(BusSheetState.Loading, vm.state.value)
        pending!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(BusSheetState.Ready(model("A")), vm.state.value)

        pending = CompletableDeferred()
        vm.load(3, 2, silent = true)
        assertEquals(BusSheetState.Loading, vm.state.value)
        pending!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(BusSheetState.Ready(model("A")), vm.state.value)
    }

    @Test
    fun refreshIfStaleFetchesOnlyAfterThirtySeconds() = runTest {
        val vm = viewModel()
        vm.load(1, 2)
        advanceUntilIdle()
        assertEquals(1, calls)

        now = BusApproachSheetViewModel.REFRESH_MILLIS - 1
        vm.refreshIfStale(1, 2)
        advanceUntilIdle()
        assertEquals(1, calls)

        now = BusApproachSheetViewModel.REFRESH_MILLIS
        next = model("B")
        vm.refreshIfStale(1, 2)
        advanceUntilIdle()
        assertEquals(2, calls)
        assertEquals(BusSheetState.Ready(model("B")), vm.state.value)
        assertEquals(listOf(1 to 2, 1 to 2), fetches)
    }

    @Test
    fun refreshIfStaleSkipsWhileTheFirstLoadIsRunning() = runTest {
        pending = CompletableDeferred()
        val vm = viewModel()
        vm.load(1, 2)
        vm.refreshIfStale(1, 2)
        pending!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, calls)
        assertEquals(BusSheetState.Ready(model("A")), vm.state.value)
    }
}
