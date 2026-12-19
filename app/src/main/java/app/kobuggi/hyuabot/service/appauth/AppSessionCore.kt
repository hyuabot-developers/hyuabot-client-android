package app.kobuggi.hyuabot.service.appauth

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

/** A stored app session token and the scheduling state around it. All times are epoch milliseconds. */
data class AppSessionState(
    val token: String? = null,
    val expiresAt: Long = 0,
    /** When to start renewing: a random point a few hours before expiry, so devices do not renew together. */
    val renewAt: Long = 0,
    /** Earliest time the next attempt may run after a failure. */
    val nextAttemptAt: Long = 0,
    val consecutiveFailures: Int = 0,
)

interface AppSessionPersistence {
    fun load(): AppSessionState

    fun save(state: AppSessionState)
}

class IssuedSession(
    val token: String,
    val expiresAt: Long,
)

/**
 * Keeps an app session token for the backend. The rules:
 * - Requests never wait for it: [currentToken] only returns an already cached, unexpired token.
 * - [refreshIfNeeded] runs in the background, one at a time, and only when renewal is due.
 * - Any failure (attestation, network, 4xx/5xx) backs off exponentially, persisted across launches,
 *   so a device that cannot attest does not spend the shared Play Integrity quota.
 */
class AppSessionCore(
    private val persistence: AppSessionPersistence,
    private val now: () -> Long,
    private val random: Random = Random.Default,
    /** Gets a limited-use App Check token and exchanges it for a session; throws on any failure. */
    private val obtainSession: suspend () -> IssuedSession,
) {
    private val mutex = Mutex()

    @Volatile
    private var state: AppSessionState = persistence.load()

    fun currentToken(): String? = state.token?.takeIf { state.expiresAt - EXPIRY_MARGIN_MS > now() }

    suspend fun refreshIfNeeded() {
        if (!isDue(state)) return
        mutex.withLock {
            if (!isDue(state)) return
            state =
                try {
                    val session = obtainSession()
                    AppSessionState(
                        token = session.token,
                        expiresAt = session.expiresAt,
                        renewAt = session.expiresAt - randomRenewLead(session.expiresAt),
                        // A device clock far off the server's could make renewal due at once; never attest more
                        // than once an hour.
                        nextAttemptAt = now() + MIN_RENEW_INTERVAL_MS,
                    )
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    val failures = state.consecutiveFailures + 1
                    state.copy(consecutiveFailures = failures, nextAttemptAt = now() + backoffMs(failures))
                }
            persistence.save(state)
        }
    }

    private fun isDue(current: AppSessionState): Boolean {
        val time = now()
        return time >= current.nextAttemptAt && (current.token == null || time >= current.renewAt)
    }

    private fun randomRenewLead(expiresAt: Long): Long {
        val lifetime = (expiresAt - now()).coerceAtLeast(0)
        // Renew between 25% and 50% of the lifetime before expiry (6-12 hours for a 24-hour token).
        return random.nextLong(lifetime / 4, lifetime / 2 + 1)
    }

    companion object {
        const val EXPIRY_MARGIN_MS = 60_000L
        const val MIN_RENEW_INTERVAL_MS = 60 * 60_000L
        private const val INITIAL_BACKOFF_MS = 5 * 60_000L
        private const val MAX_BACKOFF_MS = 6 * 60 * 60_000L

        fun backoffMs(failures: Int): Long {
            val doublings = (failures - 1).coerceIn(0, 20)
            return (INITIAL_BACKOFF_MS shl doublings).coerceAtMost(MAX_BACKOFF_MS)
        }
    }
}
