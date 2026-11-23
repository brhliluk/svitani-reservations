package cz.svitaninymburk.projects.reservations.plugins

import cz.svitaninymburk.projects.reservations.error.PaymentPairingError
import cz.svitaninymburk.projects.reservations.repository.reservation.ReservationRepository
import cz.svitaninymburk.projects.reservations.service.PaymentPairingService
import cz.svitaninymburk.projects.reservations.service.PaymentTrigger
import cz.svitaninymburk.projects.reservations.service.UpstreamOutageMonitor
import cz.svitaninymburk.projects.reservations.util.scrubSecrets
import io.ktor.server.application.Application
import io.ktor.util.logging.KtorSimpleLogger
import io.sentry.Sentry
import io.sentry.SentryLevel
import io.ktor.util.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.ktor.ext.inject
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource


fun Application.startPaymentCheck() {
    val reservationRepository: ReservationRepository by inject()
    val paymentPairingService: PaymentPairingService by inject()
    val paymentTrigger: PaymentTrigger by inject()

    val logger = KtorSimpleLogger("PaymentCheck")

    launch(Dispatchers.IO) {
        delay(5.seconds)

        val minInterval = 40.seconds
        var lastCheckTime = TimeSource.Monotonic.markNow()
        val outageMonitor = UpstreamOutageMonitor()

        while (isActive) {
            if (lastCheckTime.elapsedNow() > minInterval) {
                // Cokoli, co tu vylétne, by ukončilo celou smyčku a platby by se až do restartu
                // nepárovaly (stalo se 3. 10. 2026 — týden bez párování, nikdo nevěděl).
                try {
                    paymentPairingService.checkAndPairPayments()
                        .onLeft { error -> reportFioFailure(error, outageMonitor, logger) }
                        .onRight {
                            outageMonitor.recordSuccess()?.let { logger.info("FIO zase odpovídá, výpadek trval $it") }
                        }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger.error("Payment check crashed", e)
                    Sentry.captureException(e)
                }
                lastCheckTime = TimeSource.Monotonic.markNow()
            }

            val hasPending = reservationRepository.hasPendingReservations()

            val sleepDuration =
                if (hasPending) 5.minutes
                else 1.hours

            logger.debug("💤 Jdu spát na $sleepDuration (nebo dokud nezazvoní trigger)")

            withTimeoutOrNull(sleepDuration) {
                paymentTrigger.waitForSignal()
            }
        }
    }
}

/**
 * Selhání FIO (timeout, 500, nečitelná odpověď) jde jen do logu jako varování — krátké
 * výpadky přečká párování samo. Do Sentry se nahlásí jednou, až výpadek trvá přes hodinu,
 * vždy do stejného issue (fingerprint), ať se neštěpí podle textu chyby.
 */
private fun reportFioFailure(error: PaymentPairingError, outageMonitor: UpstreamOutageMonitor, logger: Logger) {
    val (detail, exception) = when (error) {
        is PaymentPairingError.Upstream -> scrubSecrets(error.message) to error.exception
        is PaymentPairingError.Failed -> scrubSecrets(error.message) to null
    }
    logger.warn("Payment check failed: $detail")

    val verdict = outageMonitor.recordFailure()
    if (verdict !is UpstreamOutageMonitor.FailureVerdict.Report) return

    logger.warn("FIO nedostupné ${verdict.duration} (${verdict.failureCount} pokusů), hlásím do Sentry")
    Sentry.withScope { scope ->
        scope.fingerprint = listOf("fio-outage")
        scope.level = SentryLevel.ERROR
        scope.setExtra("outage_duration", verdict.duration.toString())
        scope.setExtra("failure_count", verdict.failureCount.toString())
        scope.setExtra("last_error", detail)
        exception?.let { scope.setExtra("last_exception", scrubSecrets(it.toString())) }
        Sentry.captureMessage("FIO nedostupné přes hodinu, platby se nepárují", SentryLevel.ERROR)
    }
}
