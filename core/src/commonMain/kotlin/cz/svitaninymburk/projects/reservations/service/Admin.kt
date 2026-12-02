package cz.svitaninymburk.projects.reservations.service

import cz.svitaninymburk.projects.reservations.reservation.ReservationKind
import arrow.core.Either
import cz.svitaninymburk.projects.reservations.error.AdminError
import cz.svitaninymburk.projects.reservations.admin.AdminDashboardData
import cz.svitaninymburk.projects.reservations.wallet.Wallet
import cz.svitaninymburk.projects.reservations.wallet.WalletTransaction
import cz.svitaninymburk.projects.reservations.wallet.WalletsPage
import cz.svitaninymburk.projects.reservations.admin.AdminEventDetailData
import cz.svitaninymburk.projects.reservations.admin.CancellationRefundRow
import cz.svitaninymburk.projects.reservations.admin.AdminEventListItem
import cz.svitaninymburk.projects.reservations.admin.AdminReservationListItem
import cz.svitaninymburk.projects.reservations.admin.AdminUserListItem
import cz.svitaninymburk.projects.reservations.admin.PaymentEventsPage
import cz.svitaninymburk.projects.reservations.admin.ReservationsPage
import cz.svitaninymburk.projects.reservations.admin.EventsPage
import cz.svitaninymburk.projects.reservations.admin.SchedulePage
import cz.svitaninymburk.projects.reservations.admin.SeriesExtraLessons
import cz.svitaninymburk.projects.reservations.admin.SeriesInstancesPage
import cz.svitaninymburk.projects.reservations.event.AddSeriesLessonRequest
import cz.svitaninymburk.projects.reservations.event.CreateEventAndInstancesRequest
import cz.svitaninymburk.projects.reservations.event.CreateEventAndSeriesRequest
import cz.svitaninymburk.projects.reservations.event.CreateEventDefinitionRequest
import cz.svitaninymburk.projects.reservations.event.CreateEventSeriesRequest
import cz.svitaninymburk.projects.reservations.event.UpdateEventDefinitionRequest
import cz.svitaninymburk.projects.reservations.event.UpdateEventInstanceRequest
import cz.svitaninymburk.projects.reservations.event.UpdateEventSeriesRequest
import cz.svitaninymburk.projects.reservations.event.EventDefinition
import cz.svitaninymburk.projects.reservations.event.EventInstance
import cz.svitaninymburk.projects.reservations.event.EventSeries
import cz.svitaninymburk.projects.reservations.user.User
import cz.svitaninymburk.projects.reservations.reservation.StartedCourseCancellation
import cz.svitaninymburk.projects.reservations.admin.AuditLogPage
import cz.svitaninymburk.projects.reservations.audit.AuditCategory
import dev.kilua.rpc.annotations.RpcService
import kotlin.uuid.Uuid

@RpcService
interface AdminServiceInterface {
    suspend fun getDashboardSummary(): Either<AdminError.GetSummary, AdminDashboardData>
    suspend fun markReservationAsPaid(reservationId: Uuid): Either<AdminError.MarkReservationPaid, Unit>
    suspend fun getEventDetail(eventId: Uuid, isSeries: Boolean): Either<AdminError.GetEventDetail, AdminEventDetailData>
    /** [kind] = jen rezervace na akce, kurzy, nebo úseky (hlídání); null = všechny. */
    suspend fun getAllReservations(searchQuery: String? = null, page: Int = 0, pageSize: Int = 20, includeCancelled: Boolean = false, kind: ReservationKind? = null): Either<AdminError.GetReservations, ReservationsPage>
    suspend fun getAllEvents(page: Int = 0, pageSize: Int = 20, includePast: Boolean = false): Either<AdminError.GetEvents, EventsPage>
    suspend fun getSchedule(page: Int = 0, pageSize: Int = 20, includePast: Boolean = false): Either<AdminError.GetSchedule, SchedulePage>
    suspend fun createEventDefinition(request: CreateEventDefinitionRequest): Either<AdminError.CreateEvent, Uuid>
    suspend fun createEventSeries(request: CreateEventSeriesRequest): Either<AdminError.CreateSeries, Uuid>
    suspend fun createEventAndInstances(request: CreateEventAndInstancesRequest): Either<AdminError.CreateEvent, Uuid>
    suspend fun createEventAndSeries(request: CreateEventAndSeriesRequest): Either<AdminError.CreateSeries, Uuid>
    suspend fun getAllUsers(): Either<AdminError.GetUsers, List<AdminUserListItem>>
    suspend fun updateUserRole(userId: Uuid, newRole: User.Role): Either<AdminError.UpdateUserRole, Unit>
    suspend fun deleteUser(userId: Uuid): Either<AdminError.DeleteUser, Unit>
    suspend fun getEventDefinitionForEdit(id: Uuid): Either<AdminError.GetEditData, EventDefinition>
    suspend fun getEventInstanceForEdit(id: Uuid): Either<AdminError.GetEditData, EventInstance>
    suspend fun getEventSeriesForEdit(id: Uuid): Either<AdminError.GetEditData, EventSeries>
    suspend fun updateEventDefinition(id: Uuid, request: UpdateEventDefinitionRequest): Either<AdminError.UpdateDefinition, Unit>
    suspend fun updateEventInstance(id: Uuid, request: UpdateEventInstanceRequest): Either<AdminError.UpdateEvent, Unit>
    suspend fun updateEventSeries(id: Uuid, request: UpdateEventSeriesRequest): Either<AdminError.UpdateSeries, Unit>
    suspend fun addSeriesLesson(request: AddSeriesLessonRequest): Either<AdminError.AddLesson, Uuid>
    suspend fun setInstancePublished(id: Uuid, published: Boolean): Either<AdminError.UpdateEvent, Unit>
    suspend fun setSeriesPublished(id: Uuid, published: Boolean): Either<AdminError.UpdateSeries, Unit>
    suspend fun deleteEventDefinition(id: Uuid): Either<AdminError.DeleteDefinition, Unit>
    suspend fun deleteEventInstance(id: Uuid, refund: Boolean = true): Either<AdminError.DeleteEvent, Unit>
    suspend fun deleteEventSeries(id: Uuid, refund: Boolean = true): Either<AdminError.DeleteSeries, Unit>
    /** [noRefundFor] = rezervace, kterým se kredit nevrací, i když [refund] platí (viz [getCancellationRefunds]). */
    suspend fun cancelEventInstance(id: Uuid, refund: Boolean = true, noRefundFor: Set<Uuid> = emptySet()): Either<AdminError.CancelEvent, Unit>
    suspend fun cancelEventSeries(id: Uuid, refund: Boolean = true): Either<AdminError.CancelSeries, Unit>
    suspend fun getSeriesInstances(seriesId: Uuid, page: Int = 0, pageSize: Int = 10): Either<AdminError.GetInstances, SeriesInstancesPage>
    /** Lekce mimo kurz — viz [AddSeriesLessonRequest.isOutsideCourse]. */
    suspend fun getSeriesExtraLessons(seriesId: Uuid): Either<AdminError.GetInstances, SeriesExtraLessons>
    /** Kredit se vrací všem kromě [noRefundFor] (viz [getCancellationRefunds]). */
    suspend fun cancelSeriesLesson(instanceId: Uuid, noRefundFor: Set<Uuid> = emptySet()): Either<AdminError.CancelLesson, Unit>

    /**
     * Náhled pro dialog zrušení akce nebo lekce: kdo o místo přijde a kolik kreditu
     * by dostal. Admin z něj vybírá, komu kredit nevracet.
     */
    suspend fun getCancellationRefunds(instanceId: Uuid): Either<AdminError.CancelLesson, List<CancellationRefundRow>>

    /**
     * Náhled vratky pro storno rezervace na rozběhnutý kurz. `null`, když rezervace
     * není aktivní přihláška na kurz, který už běží — pak se ruší obyčejně, bez dialogu
     * s částkou.
     */
    suspend fun getStartedCourseCancellation(reservationId: Uuid): Either<AdminError.GetStartedCourseCancellation, StartedCourseCancellation?>

    /**
     * Vezme zpět omluvenku z lekce: účastník se vrátí do lekce a kredit, který za
     * omluvenku dostal, se mu z peněženky strhne. Jediná cesta, jak omylem podanou
     * omluvenku opravit — host si ji vzít zpět nemůže.
     */
    suspend fun revokeLessonOptOut(reservationId: Uuid, instanceId: Uuid): Either<AdminError.RevokeOptOut, Unit>
    suspend fun getPaymentEvents(page: Int, pageSize: Int): Either<AdminError.GetPaymentEvents, PaymentEventsPage>
    suspend fun getEventAuditLog(eventId: Uuid, isSeries: Boolean, page: Int = 0, pageSize: Int = 50, category: AuditCategory? = null): Either<AdminError.GetEventAuditLog, AuditLogPage>

    /**
     * Pošle znovu mail, který je v historii vedený pod [auditEventId]. Vrací adresu,
     * na kterou se odeslal.
     *
     * Odesílá se na **dnešní** kontaktní e-mail rezervace, ne na adresu ze starého
     * záznamu — když admin mezitím opravil překlep, má mail dojít na opravenou.
     * Proto se adresa vrací: obvykle je stejná jako v historii, ale nemusí být.
     */
    suspend fun resendEmail(auditEventId: Uuid): Either<AdminError.ResendEmail, String>
    /**
     * Od nejnovější; [hideEmpty] vynechá peněženky s nulovým zůstatkem,
     * [searchQuery] hledá část e-mailu nebo kódu peněženky (null = bez filtru).
     */
    suspend fun getWallets(page: Int, pageSize: Int, hideEmpty: Boolean, searchQuery: String?): Either<AdminError.GetWallets, WalletsPage>
    suspend fun getWalletByCode(code: String): Either<AdminError.GetWallets, Wallet>
    suspend fun getWalletTransactions(walletId: String): Either<AdminError.GetWallets, List<WalletTransaction>>
    suspend fun adjustWalletBalance(walletId: String, amount: Double, note: String, isCredit: Boolean): Either<AdminError.GetWallets, Wallet>
}