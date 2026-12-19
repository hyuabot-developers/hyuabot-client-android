package app.kobuggi.hyuabot.service.appauth

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import kotlin.random.Random

class AppSessionCoreTest {
    private val hour = 60 * 60_000L

    private class MemoryPersistence(var state: AppSessionState = AppSessionState()) : AppSessionPersistence {
        override fun load() = state

        override fun save(state: AppSessionState) {
            this.state = state
        }
    }

    private var now = 1_000_000_000L
    private var calls = 0
    private var failNext = false
    private val persistence = MemoryPersistence()

    private fun core(state: AppSessionState? = null): AppSessionCore {
        state?.let { persistence.state = it }
        return AppSessionCore(persistence, now = { now }, random = Random(42)) {
            calls++
            if (failNext) throw IOException("offline")
            IssuedSession("token-$calls", now + 24 * hour)
        }
    }

    @Test
    fun noTokenUntilTheFirstRefresh() =
        runTest {
            val core = core()
            assertNull(core.currentToken())

            core.refreshIfNeeded()

            assertEquals("token-1", core.currentToken())
            assertEquals("token-1", persistence.state.token)
        }

    @Test
    fun doesNotRenewBeforeTheRandomRenewPoint() =
        runTest {
            val core = core()
            core.refreshIfNeeded()
            val renewAt = persistence.state.renewAt
            // Renewal lands 6-12 hours before a 24-hour expiry.
            assertTrue(renewAt in now + 12 * hour..now + 18 * hour)

            now = renewAt - 1
            core.refreshIfNeeded()
            assertEquals(1, calls)

            now = renewAt
            core.refreshIfNeeded()
            assertEquals(2, calls)
            assertEquals("token-2", core.currentToken())
        }

    @Test
    fun failuresBackOffAndKeepTheOldToken() =
        runTest {
            val core = core()
            core.refreshIfNeeded()
            now = persistence.state.renewAt
            failNext = true

            core.refreshIfNeeded()
            assertEquals("token-1", core.currentToken())
            assertEquals(1, persistence.state.consecutiveFailures)

            // Retrying inside the backoff window does nothing.
            now += 4 * 60_000L
            core.refreshIfNeeded()
            assertEquals(2, calls)

            now += 60_000L
            failNext = false
            core.refreshIfNeeded()
            assertEquals("token-3", core.currentToken())
            assertEquals(0, persistence.state.consecutiveFailures)
        }

    @Test
    fun backoffIsPersistedAcrossLaunches() =
        runTest {
            failNext = true
            core().refreshIfNeeded()
            assertEquals(1, calls)

            // A new launch reads the stored backoff and does not retry immediately.
            core().refreshIfNeeded()
            assertEquals(1, calls)
        }

    @Test
    fun aSkewedClockDoesNotAttestOnEveryForeground() =
        runTest {
            val core =
                AppSessionCore(persistence, now = { now }, random = Random(42)) {
                    calls++
                    // The server's expiry is already in the past by this device's clock.
                    IssuedSession("token-$calls", now - hour)
                }
            core.refreshIfNeeded()
            now += 30 * 60_000L
            core.refreshIfNeeded()
            assertEquals(1, calls)

            now += 30 * 60_000L
            core.refreshIfNeeded()
            assertEquals(2, calls)
        }

    @Test
    fun expiredTokensAreNotSent() =
        runTest {
            val core = core(AppSessionState(token = "old", expiresAt = now + 30_000L, renewAt = now - 1, nextAttemptAt = now + hour))
            assertNull(core.currentToken())
        }

    @Test
    fun backoffDoublesUpToSixHours() {
        assertEquals(5 * 60_000L, AppSessionCore.backoffMs(1))
        assertEquals(10 * 60_000L, AppSessionCore.backoffMs(2))
        assertEquals(40 * 60_000L, AppSessionCore.backoffMs(4))
        assertEquals(6 * hour, AppSessionCore.backoffMs(10))
        assertEquals(6 * hour, AppSessionCore.backoffMs(100))
    }
}
