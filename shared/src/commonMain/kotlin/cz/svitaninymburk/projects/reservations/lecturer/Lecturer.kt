package cz.svitaninymburk.projects.reservations.lecturer

import cz.svitaninymburk.projects.reservations.event.CustomFieldDefinition
import cz.svitaninymburk.projects.reservations.event.CustomFieldValue
import cz.svitaninymburk.projects.reservations.reservation.PaymentType
import cz.svitaninymburk.projects.reservations.reservation.Reservation
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

/*
 * Co vidí lektor. Vlastní DTO, ne admin data (AdminEventDetailData) — co sem
 * nepřidá někdo vědomě, lektorovi neuteče. Hlavně tu záměrně chybí:
 *  - id rezervace: u rezervace bez účtu je znalost UUID průkazem pro storno,
 *  - částky, vybráno celkem a kódy peněženek.
 */

@Serializable
enum class LecturerEventKind {
    /** Celý kurz — lektor je uvedený na kurzu nebo na jeho definici. */
    COURSE,

    /** Jednotlivá lekce kurzu, u které je lektor uvedený jen na ní samotné. */
    LESSON,

    /** Jednorázová akce. */
    EVENT,
}

/**
 * Řádek v přehledu „Moje lekce“.
 *
 * U kurzu [startDateTime]/[endDateTime] patří nejbližší nadcházející lekci (u proběhlého
 * kurzu té poslední) — podle ní se kurz v seznamu řadí.
 */
@Serializable
data class LecturerEventListItem(
    val id: Uuid,
    val kind: LecturerEventKind,
    val title: String,
    val startDateTime: LocalDateTime,
    val endDateTime: LocalDateTime,
    val capacity: Int,
    val occupiedSpots: Int,
    val waitlistCount: Int,
    val isCancelled: Boolean,
    /** U lekce kurz, do kterého patří. */
    val seriesId: Uuid? = null,
    /** Jen u kurzu: počet nezrušených lekcí. */
    val lessonCount: Int? = null,
    /** Celá akce (u kurzu poslední lekce) už skončila. */
    val isPast: Boolean = false,
)

/** Účastník, jak ho vidí lektor. Bez id rezervace a bez částek — viz komentář nahoře. */
@Serializable
data class LecturerParticipant(
    val contactName: String,
    val contactEmail: String,
    val contactPhone: String?,
    val seatCount: Int,
    val status: Reservation.Status,
    val paymentType: PaymentType,
    val customValues: Map<String, CustomFieldValue>,
    /** Přihláška na celý kurz, která drží místo i na téhle lekci. */
    val fromSeries: Boolean = false,
)

@Serializable
data class LecturerLessonDetail(
    val id: Uuid,
    val title: String,
    val startDateTime: LocalDateTime,
    val endDateTime: LocalDateTime,
    val capacity: Int,
    val occupiedSpots: Int,
    val waitlistCapacity: Int,
    val isCancelled: Boolean,
    val customFields: List<CustomFieldDefinition>,
    /** Přímé rezervace a za nimi zapsaní na kurz, kteří se neomluvili. */
    val participants: List<LecturerParticipant>,
    /** Zapsaní na kurz, kteří se z téhle lekce omluvili. */
    val optedOut: List<LecturerParticipant>,
    val waitlist: List<LecturerParticipant>,
    /** Kurz, do kterého lekce patří, a jestli ho lektor smí otevřít celý. */
    val seriesId: Uuid? = null,
    val seriesTitle: String? = null,
    val canOpenSeries: Boolean = false,
)

@Serializable
data class LecturerCourseLesson(
    val id: Uuid,
    val startDateTime: LocalDateTime,
    val endDateTime: LocalDateTime,
    val isCancelled: Boolean,
    val capacity: Int,
    val occupiedSpots: Int,
    val optedOutCount: Int,
)

@Serializable
data class LecturerCourseDetail(
    val id: Uuid,
    val title: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val capacity: Int,
    val occupiedSpots: Int,
    val waitlistCapacity: Int,
    val isCancelled: Boolean,
    val customFields: List<CustomFieldDefinition>,
    /** Zveřejněné lekce kurzu chronologicky, včetně zrušených. */
    val lessons: List<LecturerCourseLesson>,
    val participants: List<LecturerParticipant>,
    val waitlist: List<LecturerParticipant>,
)

/** Výsledek připojení lektorské adresy k účtu. */
@Serializable
data class LecturerLinkResult(
    val email: String,
    /** Adresa už k účtu připojená byla — obnovení stránky s odkazem, ne chyba. */
    val alreadyLinked: Boolean,
)
