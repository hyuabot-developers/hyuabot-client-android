package app.kobuggi.hyuabot.test

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi

/**
 * Counts how many times each composable function body runs, using the trace markers the Compose
 * compiler emits around every restartable function. Only functions in [packagePrefix] are counted.
 *
 * Usage: [install] before setContent, [reset] once the first frame is drawn, change state, wait for
 * idle, then read [counts].
 */
@OptIn(InternalComposeTracingApi::class)
class RecompositionCounter(private val packagePrefix: String = "app.kobuggi.hyuabot") {
    private val hits = LinkedHashMap<String, Int>()
    private val dirty = LinkedHashMap<String, MutableList<String>>()

    /** Functions whose per-parameter change bits are recorded (debugging why a call was not skipped). */
    val watch = mutableSetOf<String>()

    /** Per call, the 3-bit change state of each of the first ten parameters: S = same, D = different, ? = uncertain, s = static. */
    fun dirtyOf(name: String): List<String> = synchronized(hits) { dirty[name].orEmpty().toList() }

    private fun dirtyBits(bits: Int): String = (0 until 10).joinToString("") { index ->
        when ((bits shr (1 + index * 3)) and 0b11) {
            0b01 -> "S"
            0b10 -> "D"
            0b11 -> "s"
            else -> "?"
        }
    }

    fun install() {
        Composer.setTracer(
            object : CompositionTracer {
                override fun isTraceInProgress(): Boolean = true

                override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                    if (!info.startsWith(packagePrefix)) return
                    // info looks like "app.kobuggi.hyuabot.ui.shuttle.ShuttleScreen (ShuttleScreen.kt:93)"
                    val fn = info.substringBefore(" (").substringAfterLast('.')
                    val name = if (fn == "<anonymous>") "<lambda " + info.substringAfter(" (").substringBefore(")") + ">" else fn
                    synchronized(hits) {
                        hits[name] = (hits[name] ?: 0) + 1
                        if (name in watch) dirty.getOrPut(name) { mutableListOf() } += dirtyBits(dirty1)
                    }
                }

                override fun traceEventEnd() = Unit
            },
        )
    }

    fun uninstall() {
        Composer.setTracer(
            object : CompositionTracer {
                override fun isTraceInProgress(): Boolean = false

                override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) = Unit

                override fun traceEventEnd() = Unit
            },
        )
    }

    fun reset() = synchronized(hits) {
        hits.clear()
        dirty.clear()
    }

    fun counts(): Map<String, Int> = synchronized(hits) { LinkedHashMap(hits) }

    fun total(): Int = synchronized(hits) { hits.values.sum() }

    fun of(name: String): Int = synchronized(hits) { hits[name] ?: 0 }

    /** One line per function, highest first, for the measurement log. */
    fun report(label: String): String = buildString {
        val snapshot = counts().entries.sortedByDescending { it.value }
        append("[recomposition] ").append(label).append(" total=").append(snapshot.sumOf { it.value }).append('\n')
        snapshot.forEach { (name, count) -> append("  ").append(name).append(" = ").append(count).append('\n') }
    }
}
