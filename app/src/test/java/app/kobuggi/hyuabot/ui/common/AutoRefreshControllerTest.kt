package app.kobuggi.hyuabot.ui.common

import app.kobuggi.hyuabot.ui.common.compose.AutoRefreshController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AutoRefreshControllerTest {
    private fun TestScope.controller(interval: Long = 10_000L, minGap: Long = 2_000L) =
        AutoRefreshController(interval, minGap) { testScheduler.currentTime }

    @Test
    fun fetchesImmediatelyThenEveryIntervalAfterCompletion() = runTest {
        val controller = controller()
        val calls = mutableListOf<Pair<Long, Boolean>>()
        val job = launch {
            controller.run { manual ->
                calls += testScheduler.currentTime to manual
                delay(500)
            }
        }
        runCurrent()
        assertEquals(listOf(0L to false), calls)
        assertTrue(controller.isFetching)

        advanceTimeBy(500)
        runCurrent()
        assertFalse(controller.isFetching)
        assertEquals(500L, controller.cycleStartMillis)
        assertEquals(10_500L, controller.nextAtMillis)

        // 카운트다운은 받기가 끝난 뒤부터 잰다: 다음 받기는 500 + 10,000.
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(listOf(0L to false, 10_500L to false), calls)
        job.cancel()
    }

    @Test
    fun manualRequestFetchesNowAndResetsCountdown() = runTest {
        val controller = controller()
        val calls = mutableListOf<Pair<Long, Boolean>>()
        val job = launch { controller.run { manual -> calls += testScheduler.currentTime to manual } }
        runCurrent()

        advanceTimeBy(6_000)
        assertTrue(controller.requestRefresh())
        runCurrent()
        assertEquals(listOf(0L to false, 6_000L to true), calls)
        assertEquals(16_000L, controller.nextAtMillis)

        // 원래 주기(10,000)에는 받지 않고, 리셋한 주기(16,000)에 받는다.
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(2, calls.size)
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(16_000L to false, calls.last())
        job.cancel()
    }

    @Test
    fun manualRequestIsIgnoredWhileFetching() = runTest {
        val controller = controller()
        val gate = CompletableDeferred<Unit>()
        var count = 0
        val job = launch {
            controller.run {
                count++
                if (count == 1) gate.await()
            }
        }
        runCurrent()
        assertTrue(controller.isFetching)
        assertFalse(controller.requestRefresh())
        assertFalse(controller.requestRefresh(ignoreGap = true))

        gate.complete(Unit)
        runCurrent()
        assertEquals(1, count)
        assertFalse(controller.isFetching)
        job.cancel()
    }

    @Test
    fun manualRequestWithinMinimumGapIsIgnoredUnlessForced() = runTest {
        val controller = controller()
        var count = 0
        val job = launch { controller.run { count++ } }
        runCurrent()

        advanceTimeBy(1_000)
        assertFalse(controller.requestRefresh())
        assertTrue(controller.requestRefresh(ignoreGap = true))
        runCurrent()
        assertEquals(2, count)

        advanceTimeBy(2_000)
        assertTrue(controller.requestRefresh())
        runCurrent()
        assertEquals(3, count)
        job.cancel()
    }

    @Test
    fun failedFetchKeepsTheCycleAndCancellationClearsState() = runTest {
        val controller = controller()
        var count = 0
        val job = launch {
            controller.run {
                count++
                if (count == 1) throw IllegalStateException("network")
            }
        }
        runCurrent()
        assertFalse(controller.isFetching)
        assertEquals(10_000L, controller.nextAtMillis)

        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(2, count)

        job.cancel()
        runCurrent()
        assertFalse(controller.isFetching)
        assertEquals(0L, controller.nextAtMillis)
        assertFalse(controller.requestRefresh())
    }

    @Test
    fun requestBeforeRunIsIgnored() = runTest {
        val controller = controller()
        assertFalse(controller.requestRefresh())
    }
}
