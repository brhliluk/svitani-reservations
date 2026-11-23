package cz.svitaninymburk.projects.reservations.service

import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * Rozliší krátký výpadek FIO od dlouhého. FIO občas pár minut vrací 500, timeouty nebo
 * prázdnou odpověď a párování to samo přečká, takže hlásit každé selhání do Sentry je
 * jen šum. Nebezpečné je, když párování neběží dlouho (3. 10. 2026 týden bez párování) —
 * to se nahlásí jednou, až souvislý výpadek přesáhne [threshold].
 *
 * Volá ho jediná smyčka párování, souběžný přístup neřeší.
 */
class UpstreamOutageMonitor(
    private val threshold: Duration = 1.hours,
    private val clock: Clock = Clock.System,
) {
    sealed interface FailureVerdict {
        /** Výpadek zatím trvá kratší dobu, nebo už je nahlášený. */
        data object Quiet : FailureVerdict

        /** Výpadek právě přesáhl práh — nahlásit, jednou za výpadek. */
        data class Report(val duration: Duration, val failureCount: Int) : FailureVerdict
    }

    private var firstFailureAt: Instant? = null
    private var failureCount = 0
    private var reported = false

    fun recordFailure(): FailureVerdict {
        val now = clock.now()
        val since = firstFailureAt ?: now.also { firstFailureAt = it }
        failureCount++
        val duration = now - since
        if (reported || duration < threshold) return FailureVerdict.Quiet
        reported = true
        return FailureVerdict.Report(duration, failureCount)
    }

    /** Délka výpadku, pokud byl nahlášený (ať jde zaznamenat i jeho konec), jinak null. */
    fun recordSuccess(): Duration? {
        val since = firstFailureAt
        val wasReported = reported
        firstFailureAt = null
        failureCount = 0
        reported = false
        return if (wasReported && since != null) clock.now() - since else null
    }
}
