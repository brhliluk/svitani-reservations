package cz.svitaninymburk.projects.reservations.ui.lecturer.usecase

import cz.svitaninymburk.projects.reservations.i18n.AppStrings
import cz.svitaninymburk.projects.reservations.lecturer.LecturerEventKind
import cz.svitaninymburk.projects.reservations.lecturer.LecturerEventListItem
import cz.svitaninymburk.projects.reservations.lecturer.LecturerParticipant
import cz.svitaninymburk.projects.reservations.reservation.PaymentType
import cz.svitaninymburk.projects.reservations.service.LecturerServiceInterface
import cz.svitaninymburk.projects.reservations.ui.util.ReservationStatusBadge
import cz.svitaninymburk.projects.reservations.ui.util.reservationStatusBadge
import cz.svitaninymburk.projects.reservations.util.hourMinute
import cz.svitaninymburk.projects.reservations.util.humanReadable
import kotlinx.datetime.LocalDateTime
import kotlin.uuid.Uuid

// --- Pure helpery (testovatelné bez RPC) ---

fun lecturerLessonPath(id: Uuid): String = "/lektor/lekce/$id"
fun lecturerCoursePath(id: Uuid): String = "/lektor/kurz/$id"

/** Kurz se otevírá jako celek, lekce i jednorázová akce jako detail termínu. */
fun lecturerDetailPath(item: LecturerEventListItem): String = when (item.kind) {
    LecturerEventKind.COURSE -> lecturerCoursePath(item.id)
    LecturerEventKind.LESSON, LecturerEventKind.EVENT -> lecturerLessonPath(item.id)
}

fun lecturerKindLabel(kind: LecturerEventKind, strings: AppStrings): String = when (kind) {
    LecturerEventKind.COURSE -> strings.lecturerKindCourse
    LecturerEventKind.LESSON -> strings.lecturerKindLesson
    LecturerEventKind.EVENT -> strings.lecturerKindEvent
}

/** „1.12.2026 10:00–11:00“; termín přes půlnoc dostane i datum konce. */
fun lecturerTermLabel(start: LocalDateTime, end: LocalDateTime): String =
    if (start.date == end.date) "${start.humanReadable}–${end.time.hourMinute}"
    else "${start.humanReadable} – ${end.humanReadable}"

/**
 * Kdy položka je. Kurz ukazuje nejbližší lekci (u proběhlého poslední) —
 * server ji do [LecturerEventListItem.startDateTime] posílá právě takhle; kurz
 * bez lekcí jen rozsah dat.
 */
fun lecturerWhenLabel(item: LecturerEventListItem, strings: AppStrings): String {
    // Kurz bez zveřejněných lekcí: server posílá jen rozsah kurzu, žádný konkrétní termín.
    if (item.kind == LecturerEventKind.COURSE && item.lessonCount == 0) {
        return "${item.startDateTime.date.humanReadable} – ${item.endDateTime.date.humanReadable}"
    }
    val term = lecturerTermLabel(item.startDateTime, item.endDateTime)
    return when (item.kind) {
        LecturerEventKind.COURSE ->
            "${if (item.isPast) strings.lecturerLastLesson else strings.lecturerNextLesson}: $term"
        LecturerEventKind.LESSON, LecturerEventKind.EVENT -> term
    }
}

/**
 * Stav účastníka stejným badgem jako jinde. Lektor částky nedostává, takže „zdarma“
 * se pozná jen podle způsobu platby (rezervace zdarma ho mají FREE).
 */
fun lecturerParticipantBadge(participant: LecturerParticipant): ReservationStatusBadge =
    reservationStatusBadge(
        status = participant.status,
        paymentType = participant.paymentType,
        totalPrice = if (participant.paymentType == PaymentType.FREE) 0.0 else 1.0,
    )

/** Kolik míst drží seznam účastníků dohromady. */
fun seatTotal(participants: List<LecturerParticipant>): Int = participants.sumOf { it.seatCount }

// --- UseCase třídy (tenké, vrací Either) ---

class LecturerQueries(private val service: LecturerServiceInterface) {
    suspend fun events(includePast: Boolean) = service.getMyEvents(includePast)
    suspend fun lesson(id: Uuid) = service.getLessonDetail(id)
    suspend fun course(id: Uuid) = service.getCourseDetail(id)
}

class LecturerMutations(private val service: LecturerServiceInterface) {
    suspend fun linkEmail(token: String) = service.linkLecturerEmail(token)
}
