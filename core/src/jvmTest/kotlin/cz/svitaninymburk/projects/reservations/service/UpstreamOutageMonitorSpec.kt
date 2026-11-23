package cz.svitaninymburk.projects.reservations.service

import cz.svitaninymburk.projects.reservations.service.UpstreamOutageMonitor.FailureVerdict
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class UpstreamOutageMonitorSpec {

    private class FakeClock(var now: Instant = Instant.parse("2026-11-21T21:00:00Z")) : Clock {
        override fun now() = now
        fun advance(by: Duration) { now += by }
    }

    private val clock = FakeClock()
    private val monitor = UpstreamOutageMonitor(clock = clock)

    @Test
    fun shortOutageStaysQuiet() {
        repeat(12) {
            assertEquals(FailureVerdict.Quiet, monitor.recordFailure())
            clock.advance(5.minutes)
        }
        assertNull(monitor.recordSuccess(), "unreported outage has nothing to close")
    }

    @Test
    fun outageReachingThresholdIsReportedOnce() {
        monitor.recordFailure()
        clock.advance(30.minutes)
        assertEquals(FailureVerdict.Quiet, monitor.recordFailure())
        clock.advance(30.minutes)
        assertEquals(FailureVerdict.Report(60.minutes, 3), monitor.recordFailure())
        clock.advance(30.minutes)
        assertEquals(FailureVerdict.Quiet, monitor.recordFailure(), "same outage must not be reported again")
        clock.advance(5.minutes)
        assertEquals(95.minutes, monitor.recordSuccess())
    }

    @Test
    fun successResetsTheOutage() {
        monitor.recordFailure()
        clock.advance(50.minutes)
        monitor.recordSuccess()
        clock.advance(5.minutes)
        monitor.recordFailure()
        clock.advance(50.minutes)
        assertEquals(FailureVerdict.Quiet, monitor.recordFailure(), "outage counts from the last success, not the first failure ever")
    }

    @Test
    fun newOutageAfterRecoveryIsReportedAgain() {
        monitor.recordFailure()
        clock.advance(60.minutes)
        assertEquals(FailureVerdict.Report(60.minutes, 2), monitor.recordFailure())
        monitor.recordSuccess()
        monitor.recordFailure()
        clock.advance(60.minutes)
        assertEquals(FailureVerdict.Report(60.minutes, 2), monitor.recordFailure())
    }
}
