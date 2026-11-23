package cz.svitaninymburk.projects.reservations.analytics

import cz.svitaninymburk.projects.reservations.reservation.Reservation
import cz.svitaninymburk.projects.reservations.reservation.ReservationTarget

/*
 * Události posílané do GA. Názvy jsou doporučené události GA4, takže jdou rovnou
 * označit jako klíčové (konverze). Do parametrů nesmí nic, co identifikuje člověka
 * nebo rezervaci — žádné jméno, e-mail, id ani variabilní symbol.
 */

/** Dokončená rezervace je `generate_lead`, přihláška náhradníka `join_waitlist`. */
fun reservationEventName(asWaitlist: Boolean): String = if (asWaitlist) "join_waitlist" else "generate_lead"

fun reservationEventParams(target: ReservationTarget, reservation: Reservation, asWaitlist: Boolean): Map<String, Any> =
    buildMap {
        put("reservation_kind", reservationKind(target))
        put("reservation_title", target.title)
        // Náhradník zatím nic neplatí — hodnota by v GA nafukovala tržby.
        if (!asWaitlist) {
            put("currency", "CZK")
            put("value", reservation.totalPrice)
        }
    }

private fun reservationKind(target: ReservationTarget): String = when (target) {
    is ReservationTarget.Instance -> "event"
    is ReservationTarget.Series -> "course"
    is ReservationTarget.Slot -> "babysitting"
}

const val SIGN_UP_EVENT = "sign_up"
