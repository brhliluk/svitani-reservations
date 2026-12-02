package cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase

import arrow.core.Either
import cz.svitaninymburk.projects.reservations.admin.AdminParticipantRow
import cz.svitaninymburk.projects.reservations.admin.CancellationRefundRow
import cz.svitaninymburk.projects.reservations.audit.AuditCategory
import cz.svitaninymburk.projects.reservations.error.EventError
import cz.svitaninymburk.projects.reservations.event.AddSeriesLessonRequest
import cz.svitaninymburk.projects.reservations.event.EventInstance
import cz.svitaninymburk.projects.reservations.event.UpdateEventInstanceRequest
import cz.svitaninymburk.projects.reservations.reservation.ReservationTarget
import cz.svitaninymburk.projects.reservations.service.AdminServiceInterface
import cz.svitaninymburk.projects.reservations.service.EventServiceInterface
import cz.svitaninymburk.projects.reservations.service.ReservationServiceInterface
import cz.svitaninymburk.projects.reservations.ui.reservation.ReservationFormData
import cz.svitaninymburk.projects.reservations.ui.reservation.usecase.ReservationSubmitUseCase
import kotlinx.datetime.LocalDateTime
import kotlin.uuid.Uuid

// --- Pure helpery (testovatelné bez RPC) ---

/**
 * Vytvoří update request z lekce s obrácenou hodnotou isDropIn (ostatní pole beze změny).
 *
 * Request má u části polí výchozí hodnoty, takže každé pole lekce se musí předat
 * výslovně — vynechané pole by server uložil jako výchozí (smazané e-maily lektorů,
 * pořadník 10, zmizelá uzávěrka).
 */
fun toggleDropInRequest(lesson: EventInstance): UpdateEventInstanceRequest =
    UpdateEventInstanceRequest(
        title = lesson.title,
        description = lesson.description,
        startDateTime = lesson.startDateTime,
        endDateTime = lesson.endDateTime,
        price = lesson.price,
        capacity = lesson.capacity,
        waitlistCapacity = lesson.waitlistCapacity,
        allowedPaymentTypes = lesson.allowedPaymentTypes,
        customFields = lesson.customFields,
        ownerEmails = lesson.ownerEmails,
        isDropIn = !lesson.isDropIn,
        showAttendeeCount = lesson.showAttendeeCount,
        allowMultipleSeats = lesson.allowMultipleSeats,
        reservationDeadline = lesson.reservationDeadline,
        reservationDeadlineMessage = lesson.reservationDeadlineMessage,
    )

/**
 * Výběr v dialogu zrušení akce nebo lekce: komu se kredit vrací. Výchozí je všem —
 * admin odškrtává výjimky (třeba kdo dostane peníze zpět převodem). Server dostane
 * jen výjimky, takže kdo se přihlásí mezi otevřením dialogu a potvrzením, kredit
 * dostane, jak bylo dřív zvykem.
 */
data class CancellationRefundsDraft(
    val instanceId: Uuid,
    val rows: List<CancellationRefundRow>,
    val noRefundFor: Set<Uuid> = emptySet(),
) {
    fun isRefunded(row: CancellationRefundRow) = row.refundAmount > 0.0 && row.reservationId !in noRefundFor

    fun toggle(reservationId: Uuid) = copy(
        noRefundFor = if (reservationId in noRefundFor) noRefundFor - reservationId else noRefundFor + reservationId
    )

    val totalRefund: Double get() = rows.filter(::isRefunded).sumOf { it.refundAmount }
}

// --- UseCase třídy (tenké, vrací Either) ---

class EventDetailQueries(private val admin: AdminServiceInterface) {
    suspend fun detail(id: Uuid, isSeries: Boolean) = admin.getEventDetail(id, isSeries)
}

/** Kolik záznamů historie se načte najednou. */
const val AUDIT_PAGE_SIZE = 25

class EventAuditLogQueries(private val admin: AdminServiceInterface) {
    suspend fun page(id: Uuid, isSeries: Boolean, page: Int, category: AuditCategory?) =
        admin.getEventAuditLog(id, isSeries, page, AUDIT_PAGE_SIZE, category)

    suspend fun resend(auditEventId: Uuid) = admin.resendEmail(auditEventId)
}

class EventLifecycleUseCase(private val admin: AdminServiceInterface) {
    suspend fun delete(id: Uuid, isSeries: Boolean, refund: Boolean) =
        if (isSeries) admin.deleteEventSeries(id, refund) else admin.deleteEventInstance(id, refund)

    suspend fun cancel(id: Uuid, isSeries: Boolean, refund: Boolean, noRefundFor: Set<Uuid> = emptySet()) =
        if (isSeries) admin.cancelEventSeries(id, refund) else admin.cancelEventInstance(id, refund, noRefundFor)

    suspend fun cancellationRefunds(instanceId: Uuid) = admin.getCancellationRefunds(instanceId)
}

class SeriesLessonsUseCase(private val admin: AdminServiceInterface) {
    suspend fun instances(seriesId: Uuid) = admin.getSeriesInstances(seriesId, page = 0, pageSize = 200)

    suspend fun extraLessons(seriesId: Uuid) = admin.getSeriesExtraLessons(seriesId)

    suspend fun add(seriesId: Uuid, lesson: AddLessonSubmission.Ready) =
        admin.addSeriesLesson(
            AddSeriesLessonRequest(
                seriesId = seriesId,
                startDateTime = lesson.startDateTime,
                endDateTime = lesson.endDateTime,
                isDropIn = lesson.isDropIn,
                isOutsideCourse = lesson.kind == LessonKind.OUTSIDE_COURSE,
                price = lesson.price,
            )
        )

    suspend fun cancel(lessonId: Uuid, noRefundFor: Set<Uuid>) = admin.cancelSeriesLesson(lessonId, noRefundFor)

    suspend fun toggleDropIn(lesson: EventInstance) =
        admin.updateEventInstance(lesson.id, toggleDropInRequest(lesson))

    suspend fun revokeOptOut(reservationId: Uuid, instanceId: Uuid) =
        admin.revokeLessonOptOut(reservationId, instanceId)
}

class AdminReservationUseCase(
    private val admin: AdminServiceInterface,
    private val reservation: ReservationServiceInterface,
    private val event: EventServiceInterface,
) {
    private val submitter = ReservationSubmitUseCase(reservation)

    suspend fun target(id: Uuid, isSeries: Boolean): Either<EventError, ReservationTarget> =
        if (isSeries) event.getSeriesDetail(id).map { ReservationTarget.Series(it.series) }
        else event.getInstance(id).map { ReservationTarget.Instance(it) }

    /** Admin zakládá rezervaci za někoho jiného, proto `userId = null`. */
    suspend fun submit(target: ReservationTarget, form: ReservationFormData, acknowledgedDuplicate: Boolean = false) =
        submitter.submit(target, form, userId = null, acknowledgedDuplicate = acknowledgedDuplicate)

    suspend fun confirmPayment(reservationId: Uuid) = admin.markReservationAsPaid(reservationId)

    suspend fun startedCourseCancellation(reservationId: Uuid) = admin.getStartedCourseCancellation(reservationId)

    suspend fun cancel(reservationId: Uuid, refundAmount: Double? = null) =
        reservation.cancelReservation(reservationId, refundAmount = refundAmount)

    /**
     * Zrušení účasti z detailu lekce či akce. Zapsaného na kurz omluví jen z téhle
     * lekce ([instanceId]); rezervaci přímo na lekci nebo akci zruší celou.
     */
    suspend fun cancelParticipation(row: AdminParticipantRow, instanceId: Uuid, ignoreDeadline: Boolean) =
        reservation.cancelReservation(
            reservationId = row.reservationId,
            instanceId = if (row.fromSeries) instanceId else null,
            ignoreDeadline = ignoreDeadline,
        )
}
