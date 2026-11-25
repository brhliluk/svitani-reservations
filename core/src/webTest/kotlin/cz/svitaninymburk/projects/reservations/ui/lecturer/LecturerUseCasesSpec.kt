package cz.svitaninymburk.projects.reservations.ui.lecturer

import cz.svitaninymburk.projects.reservations.i18n.cs.CsStrings
import cz.svitaninymburk.projects.reservations.lecturer.LecturerEventKind
import cz.svitaninymburk.projects.reservations.lecturer.LecturerEventListItem
import cz.svitaninymburk.projects.reservations.lecturer.LecturerParticipant
import cz.svitaninymburk.projects.reservations.reservation.PaymentType
import cz.svitaninymburk.projects.reservations.reservation.Reservation
import cz.svitaninymburk.projects.reservations.ui.lecturer.usecase.lecturerDetailPath
import cz.svitaninymburk.projects.reservations.ui.lecturer.usecase.lecturerParticipantBadge
import cz.svitaninymburk.projects.reservations.ui.lecturer.usecase.lecturerTermLabel
import cz.svitaninymburk.projects.reservations.ui.lecturer.usecase.lecturerWhenLabel
import cz.svitaninymburk.projects.reservations.ui.lecturer.usecase.seatTotal
import cz.svitaninymburk.projects.reservations.ui.util.ReservationStatusBadge
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.uuid.Uuid

private val id = Uuid.parse("00000000-0000-0000-0000-0000000000aa")

private fun item(kind: LecturerEventKind, isPast: Boolean = false, lessonCount: Int? = null) = LecturerEventListItem(
    id = id,
    kind = kind,
    title = "Cvičení",
    startDateTime = LocalDateTime(2026, 12, 1, 9, 0),
    endDateTime = LocalDateTime(2026, 12, 1, 10, 30),
    capacity = 10,
    occupiedSpots = 3,
    waitlistCount = 0,
    isCancelled = false,
    isPast = isPast,
    lessonCount = lessonCount,
)

private fun participant(status: Reservation.Status, paymentType: PaymentType, seats: Int = 1) = LecturerParticipant(
    contactName = "Petr",
    contactEmail = "petr@rodic.cz",
    contactPhone = null,
    seatCount = seats,
    status = status,
    paymentType = paymentType,
    customValues = emptyMap(),
)

class LecturerUseCasesSpec {

    @Test
    fun courseOpensCourseDetailOtherKindsOpenTermDetail() {
        assertEquals("/lektor/kurz/$id", lecturerDetailPath(item(LecturerEventKind.COURSE)))
        assertEquals("/lektor/lekce/$id", lecturerDetailPath(item(LecturerEventKind.LESSON)))
        assertEquals("/lektor/lekce/$id", lecturerDetailPath(item(LecturerEventKind.EVENT)))
    }

    @Test
    fun courseSaysNextOrLastLessonEventShowsTermOnly() {
        assertEquals("Nejbližší lekce: 1.12.2026 9:00–10:30", lecturerWhenLabel(item(LecturerEventKind.COURSE), CsStrings))
        assertEquals("Poslední lekce: 1.12.2026 9:00–10:30", lecturerWhenLabel(item(LecturerEventKind.COURSE, isPast = true), CsStrings))
        assertEquals("1.12.2026 9:00–10:30", lecturerWhenLabel(item(LecturerEventKind.EVENT), CsStrings))
    }

    @Test
    fun courseWithoutLessonsShowsDateRangeOnly() {
        val course = item(LecturerEventKind.COURSE, lessonCount = 0)
            .copy(endDateTime = LocalDateTime(2027, 2, 10, 23, 59))
        assertEquals("1.12.2026 – 10.2.2027", lecturerWhenLabel(course, CsStrings))
    }

    @Test
    fun termOverMidnightShowsBothDates() {
        assertEquals(
            "1.12.2026 22:00 – 2.12.2026 1:00",
            lecturerTermLabel(LocalDateTime(2026, 12, 1, 22, 0), LocalDateTime(2026, 12, 2, 1, 0)),
        )
    }

    /** Lektor částky nemá — „zdarma“ se pozná jen podle způsobu platby. */
    @Test
    fun participantBadgeWithoutAmounts() {
        assertEquals(ReservationStatusBadge.FREE, lecturerParticipantBadge(participant(Reservation.Status.CONFIRMED, PaymentType.FREE)))
        assertEquals(ReservationStatusBadge.PAID, lecturerParticipantBadge(participant(Reservation.Status.CONFIRMED, PaymentType.BANK_TRANSFER)))
        assertEquals(ReservationStatusBadge.WAITING, lecturerParticipantBadge(participant(Reservation.Status.PENDING_PAYMENT, PaymentType.BANK_TRANSFER)))
        assertEquals(ReservationStatusBadge.ON_SITE, lecturerParticipantBadge(participant(Reservation.Status.PENDING_PAYMENT, PaymentType.ON_SITE)))
        assertEquals(ReservationStatusBadge.WAITLISTED, lecturerParticipantBadge(participant(Reservation.Status.WAITLISTED, PaymentType.BANK_TRANSFER)))
    }

    @Test
    fun seatTotalSumsSeats() {
        assertEquals(
            5,
            seatTotal(listOf(participant(Reservation.Status.CONFIRMED, PaymentType.FREE, 2), participant(Reservation.Status.CONFIRMED, PaymentType.FREE, 3))),
        )
    }

    @Test
    fun czechPluralsForSeatsAndLessons() {
        assertEquals(listOf("1 místo", "3 místa", "5 míst"), listOf(1, 3, 5).map { CsStrings.lecturerSeats(it) })
        assertEquals(listOf("1 lekce", "4 lekce", "8 lekcí"), listOf(1, 4, 8).map { CsStrings.lecturerLessonCount(it) })
    }
}
