package cz.svitaninymburk.projects.reservations.service

import arrow.core.Either
import cz.svitaninymburk.projects.reservations.error.LecturerError
import cz.svitaninymburk.projects.reservations.lecturer.LecturerCourseDetail
import cz.svitaninymburk.projects.reservations.lecturer.LecturerEventListItem
import cz.svitaninymburk.projects.reservations.lecturer.LecturerLessonDetail
import cz.svitaninymburk.projects.reservations.lecturer.LecturerLinkResult
import dev.kilua.rpc.annotations.RpcService
import kotlin.uuid.Uuid

/**
 * Lektorský přehled „Moje lekce“ — jen čtení.
 *
 * Lektor nemá roli: je to účet, který si ověřil adresu uvedenou v `ownerEmails`
 * nějaké lekce, kurzu nebo definice. Přístup se vyhodnocuje při každém volání
 * podle dnešních `ownerEmails`, takže když admin adresu z akce odebere, lektor
 * ji okamžitě přestane vidět. Identita se bere z JWT.
 */
@RpcService
interface LecturerServiceInterface {
    /** Má přihlášený účet aspoň jednu ověřenou lektorskou adresu? Podle toho se ukazuje menu. */
    suspend fun isLecturer(): Either<LecturerError.GetEvents, Boolean>

    /** Kurzy, lekce a akce lektora od nejbližší; proběhlé jen s [includePast]. */
    suspend fun getMyEvents(includePast: Boolean): Either<LecturerError.GetEvents, List<LecturerEventListItem>>

    suspend fun getLessonDetail(id: Uuid): Either<LecturerError.GetDetail, LecturerLessonDetail>

    suspend fun getCourseDetail(id: Uuid): Either<LecturerError.GetDetail, LecturerCourseDetail>

    /**
     * Připojí k přihlášenému účtu adresu, na kterou přišla pozvánka s [token].
     * Adresa může být jiná než e-mail účtu — průkazem je doručený odkaz.
     */
    suspend fun linkLecturerEmail(token: String): Either<LecturerError.LinkEmail, LecturerLinkResult>
}
