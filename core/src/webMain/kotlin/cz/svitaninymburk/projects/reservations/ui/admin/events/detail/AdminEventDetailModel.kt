package cz.svitaninymburk.projects.reservations.ui.admin.events.detail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.softwork.routingcompose.Router
import cz.svitaninymburk.projects.reservations.RpcSerializersModules
import cz.svitaninymburk.projects.reservations.admin.AdminEventDetailData
import cz.svitaninymburk.projects.reservations.admin.AdminParticipantRow
import cz.svitaninymburk.projects.reservations.admin.SeriesExtraLessons
import cz.svitaninymburk.projects.reservations.admin.AuditLogPage
import cz.svitaninymburk.projects.reservations.audit.AuditCategory
import cz.svitaninymburk.projects.reservations.audit.AuditEvent
import cz.svitaninymburk.projects.reservations.error.ReservationError
import cz.svitaninymburk.projects.reservations.error.localizedMessage
import cz.svitaninymburk.projects.reservations.event.EventInstance
import cz.svitaninymburk.projects.reservations.reservation.ReservationTarget
import cz.svitaninymburk.projects.reservations.service.AdminServiceInterface
import cz.svitaninymburk.projects.reservations.service.EventServiceInterface
import cz.svitaninymburk.projects.reservations.service.ReservationServiceInterface
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase.AddLessonSubmission
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase.AdminReservationUseCase
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase.LessonKind
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase.CancellationRefundsDraft
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase.EventAuditLogQueries
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase.EventDetailQueries
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase.EventLifecycleUseCase
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.usecase.SeriesLessonsUseCase
import cz.svitaninymburk.projects.reservations.ui.admin.reservations.AdminActionType
import cz.svitaninymburk.projects.reservations.ui.admin.reservations.PendingAction
import cz.svitaninymburk.projects.reservations.ui.admin.reservations.StartedCourseCancelDraft
import cz.svitaninymburk.projects.reservations.ui.admin.reservations.refundAmountOrNull
import cz.svitaninymburk.projects.reservations.ui.reservation.DuplicateReservationPrompt
import cz.svitaninymburk.projects.reservations.ui.reservation.ReservationFormData
import cz.svitaninymburk.projects.reservations.ui.util.ScreenModel
import cz.svitaninymburk.projects.reservations.ui.util.ToastType
import cz.svitaninymburk.projects.reservations.ui.util.formatAmount
import dev.kilua.core.IComponent
import dev.kilua.rpc.getService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.uuid.Uuid

sealed interface AdminEventDetailUiState {
    data object Loading : AdminEventDetailUiState
    data class Success(val data: AdminEventDetailData) : AdminEventDetailUiState
    data class Error(val message: String) : AdminEventDetailUiState
}

class AdminEventDetailModel(
    scope: CoroutineScope,
    private val queries: EventDetailQueries,
    private val lifecycle: EventLifecycleUseCase,
    private val lessons: SeriesLessonsUseCase,
    private val reservations: AdminReservationUseCase,
    private val auditLog: EventAuditLogQueries,
    private val router: Router,
    private val eventId: String,
    private val isSeries: Boolean,
) : ScreenModel(scope) {

    var uiState: AdminEventDetailUiState by mutableStateOf(AdminEventDetailUiState.Loading); private set
    var lessonsState: List<EventInstance>? by mutableStateOf(null); private set
    /** Lekce mimo kurz (samostatné akce ze šablony kurzu). Chyba načtení = nic nezobrazit. */
    var extraLessonsState: SeriesExtraLessons? by mutableStateOf(null); private set

    // cancel / delete
    var showDeleteConfirm by mutableStateOf(false); private set
    var isDeleteLoading by mutableStateOf(false); private set
    var showCancelConfirm by mutableStateOf(false); private set
    var isCancelLoading by mutableStateOf(false); private set
    var refundMoney by mutableStateOf(true)

    /**
     * Komu se při zrušení akce nebo lekce vrací kredit. null = náhled se ještě
     * načítá (dialog do té doby nejde potvrdit). U kurzu jako celku se nepoužívá,
     * tam zůstává jeden přepínač [refundMoney].
     */
    var cancelRefunds: CancellationRefundsDraft? by mutableStateOf(null); private set
    private var cancelRefundsTarget: Uuid? = null

    // participant actions
    var pendingAction: PendingAction? by mutableStateOf(null); private set
    var startedCourseCancel: StartedCourseCancelDraft? by mutableStateOf(null); private set
    var isModalLoading by mutableStateOf(false); private set

    // lessons
    var cancelLessonPending: EventInstance? by mutableStateOf(null)
    var isCancelLessonLoading by mutableStateOf(false); private set
    var togglingDropInId: Uuid? by mutableStateOf(null); private set
    var showAddLesson by mutableStateOf(false)
    var isAddingLesson by mutableStateOf(false); private set

    /**
     * Zrušení účasti z detailu lekce či akce. [refundAfterDeadline] je ve výchozím
     * stavu zapnuté — provoz to používá, když chyba není na straně zákazníka.
     */
    data class CancelParticipationDraft(val row: AdminParticipantRow, val refundAfterDeadline: Boolean = true)
    var cancelParticipationDraft: CancelParticipationDraft? by mutableStateOf(null); private set

    // omluvenky z lekce
    var revokeOptOutPending: AdminParticipantRow? by mutableStateOf(null)
    var revokingOptOutId: Uuid? by mutableStateOf(null); private set

    // manual reservation
    var reservationTarget: ReservationTarget? by mutableStateOf(null)
    var isWaitlistSignup by mutableStateOf(false); private set
    var isSubmittingReservation by mutableStateOf(false); private set
    var isLoadingReservationTarget by mutableStateOf(false); private set

    /** Varování „na tuhle akci už rezervaci máte“ — dotaz, ne chyba. */
    val duplicatePrompt = DuplicateReservationPrompt()

    // Historie — schválně mimo uiState: refresh() po každé akci s účastníkem
    // přenačítá detail a nemá přitom shodit stránkování ani filtr historie.
    var auditPageData: AuditLogPage? by mutableStateOf(null); private set
    var auditError: String? by mutableStateOf(null); private set
    var auditPage by mutableIntStateOf(0); private set
    var auditCategory: AuditCategory? by mutableStateOf(null); private set
    var isAuditLoading by mutableStateOf(false); private set
    /** Načítá se až po rozbalení, ať se nezdržuje první vykreslení detailu. */
    var isAuditExpanded by mutableStateOf(false); private set

    // Přeposlání mailu z historie — potvrzuje se, protože odešle skutečný e-mail.
    var resendPending: AuditEvent? by mutableStateOf(null)
    var resendingAuditId: Uuid? by mutableStateOf(null); private set

    private val uuid: Uuid get() = Uuid.parse(eventId)

    fun load() {
        val parsed = runCatching { Uuid.parse(eventId) }.getOrNull()
            ?: run { uiState = AdminEventDetailUiState.Error(currentStrings.invalidEventId); return }
        scope.launch {
            queries.detail(parsed, isSeries)
                .onRight { uiState = AdminEventDetailUiState.Success(it) }
                .onLeft { uiState = AdminEventDetailUiState.Error(it.localizedMessage(currentStrings)) }
        }
        if (isSeries) scope.launch {
            lessons.instances(parsed).onRight { lessonsState = it.items }.onLeft { lessonsState = emptyList() }
        }
        if (isSeries) scope.launch {
            lessons.extraLessons(parsed).onRight { extraLessonsState = it }
        }
    }

    private fun loadLessons(id: Uuid) {
        run(
            errorMessage = { it.localizedMessage(currentStrings) },
            block = { lessons.instances(id) },
            onSuccess = { lessonsState = it.items },
        )
    }

    /**
     * Po akci s účastníkem se přenačte i historie — jinak by v ní admin neviděl
     * to, co právě udělal. Stránka ani filtr se přitom neresetují.
     */
    fun refresh() {
        load()
        if (isAuditExpanded) loadAudit()
    }

    fun toggleAuditExpanded() {
        isAuditExpanded = !isAuditExpanded
        if (isAuditExpanded && auditPageData == null) loadAudit()
    }

    fun goToAuditPage(page: Int) {
        auditPage = page
        loadAudit()
    }

    fun setAuditCategory(category: AuditCategory?) {
        auditCategory = category
        auditPage = 0
        loadAudit()
    }

    private fun loadAudit() {
        val parsed = runCatching { Uuid.parse(eventId) }.getOrNull() ?: return
        isAuditLoading = true
        auditError = null
        scope.launch {
            auditLog.page(parsed, isSeries, auditPage, auditCategory)
                .onRight { auditPageData = it }
                .onLeft { auditError = it.localizedMessage(currentStrings) }
            isAuditLoading = false
        }
    }

    /**
     * Po odeslání se historie přenačte: přibude v ní řádek nového pokusu a admin
     * podle něj pozná, jestli e-mail tentokrát prošel.
     */
    fun resendEmail(entry: AuditEvent) {
        resendingAuditId = entry.id
        run(
            errorMessage = { it.localizedMessage(currentStrings) },
            block = { auditLog.resend(entry.id) },
            onSuccess = { recipient -> showToast(currentStrings.auditResendSuccess(recipient)) },
        ).invokeOnCompletion { resendingAuditId = null; resendPending = null; loadAudit() }
    }

    fun requestDelete() { refundMoney = true; showDeleteConfirm = true }
    fun requestCancel() {
        refundMoney = true
        showCancelConfirm = true
        if (!isSeries) loadCancelRefunds(uuid)
    }

    fun requestCancelLesson(lesson: EventInstance) {
        cancelLessonPending = lesson
        loadCancelRefunds(lesson.id)
    }

    fun dismissCancelLesson() { cancelLessonPending = null }

    fun toggleCancelRefund(reservationId: Uuid) { cancelRefunds = cancelRefunds?.toggle(reservationId) }

    private fun loadCancelRefunds(instanceId: Uuid) {
        cancelRefunds = null
        cancelRefundsTarget = instanceId
        run(
            errorMessage = { it.localizedMessage(currentStrings) },
            block = { lifecycle.cancellationRefunds(instanceId) },
            // Pozdní odpověď pro dialog, který už admin zavřel a otevřel jiný, zahodit.
            onSuccess = { rows -> if (cancelRefundsTarget == instanceId) cancelRefunds = CancellationRefundsDraft(instanceId, rows) },
        )
    }

    /** Výjimky z vracení, jen pokud patří k akci či lekci, kterou admin právě ruší. */
    private fun noRefundFor(instanceId: Uuid): Set<Uuid> =
        cancelRefunds?.takeIf { it.instanceId == instanceId }?.noRefundFor.orEmpty()
    fun dismissDelete() { showDeleteConfirm = false }
    fun dismissCancel() { showCancelConfirm = false }

    fun deleteEvent() = run(
        loading = { isDeleteLoading = it },
        errorMessage = { it.localizedMessage(currentStrings) },
        block = { lifecycle.delete(uuid, isSeries, refundMoney) },
        onSuccess = {
            showToast(if (isSeries) currentStrings.toastSeriesDeleted else currentStrings.toastEventDeleted)
            scope.launch { delay(500); router.navigate("/admin/events") }
        },
    )

    fun cancelEvent() = run(
        loading = { isCancelLoading = it },
        errorMessage = { it.localizedMessage(currentStrings) },
        block = { lifecycle.cancel(uuid, isSeries, refundMoney || !isSeries, noRefundFor(uuid)) },
        onSuccess = {
            showCancelConfirm = false
            showToast(currentStrings.cancelEventSuccess)
            scope.launch { delay(500); router.navigate("/admin/events") }
        },
    )

    fun submitAddLesson(submission: AddLessonSubmission) {
        when (submission) {
            is AddLessonSubmission.Ready -> addLesson(submission)
            AddLessonSubmission.InvalidDateTime -> showToast(currentStrings.addLessonInvalidDateTime, ToastType.Error)
            AddLessonSubmission.KindMissing -> showToast(currentStrings.addLessonKindMissing, ToastType.Error)
            AddLessonSubmission.PriceMissing -> showToast(currentStrings.addLessonExtraPriceMissing, ToastType.Error)
        }
    }

    private fun addLesson(lesson: AddLessonSubmission.Ready) = run(
        loading = { isAddingLesson = it },
        errorMessage = { it.localizedMessage(currentStrings) },
        block = { lessons.add(uuid, lesson) },
        onSuccess = {
            showAddLesson = false
            showToast(
                if (lesson.kind == LessonKind.OUTSIDE_COURSE) currentStrings.toastExtraLessonAdded
                else currentStrings.toastLessonAdded
            )
            refresh()
        },
    )

    fun cancelLesson(lesson: EventInstance) = run(
        loading = { isCancelLessonLoading = it },
        errorMessage = { it.localizedMessage(currentStrings) },
        block = { lessons.cancel(lesson.id, noRefundFor(lesson.id)) },
        onSuccess = { cancelLessonPending = null; showToast(currentStrings.toastLessonCancelled); refresh() },
    )

    fun toggleDropIn(lesson: EventInstance) {
        togglingDropInId = lesson.id
        run(
            errorMessage = { it.localizedMessage(currentStrings) },
            block = { lessons.toggleDropIn(lesson) },
            onSuccess = { },
        ).invokeOnCompletion { togglingDropInId = null; if (isSeries) loadLessons(uuid) }
    }

    fun loadReservationTarget(asWaitlist: Boolean) = run(
        loading = { isLoadingReservationTarget = it },
        errorMessage = { it.localizedMessage(currentStrings) },
        block = { reservations.target(uuid, isSeries) },
        onSuccess = { reservationTarget = it; isWaitlistSignup = asWaitlist },
    )

    fun submitReservation(
        target: ReservationTarget,
        form: ReservationFormData,
        acknowledgedDuplicate: Boolean = false,
    ) = run(
        loading = { isSubmittingReservation = it },
        errorMessage = { it.localizedMessage(currentStrings) },
        block = { reservations.submit(target, form, acknowledgedDuplicate) },
        onSuccess = { showToast(currentStrings.reservationCreated); reservationTarget = null; isWaitlistSignup = false; refresh() },
        // Duplicita není chyba, ale dotaz — admin zakládá rezervaci za někoho jiného
        // a druhá přihláška téhož e-mailu bývá záměr.
        onError = { error ->
            (error as? ReservationError.AlreadyReserved)
                ?.also { duplicatePrompt.show(it.scope, target, form) } != null
        },
    )

    /** Admin varování o duplicitě odklikl — pošleme tentýž formulář znovu, už s příznakem. */
    fun confirmDuplicate() {
        val pending = duplicatePrompt.take() ?: return
        submitReservation(pending.target, pending.form, acknowledgedDuplicate = true)
    }

    fun dismissDuplicate() = duplicatePrompt.dismiss()

    fun dismissReservation() { reservationTarget = null; isWaitlistSignup = false }


    fun confirmPayment(row: AdminParticipantRow) {
        pendingAction = PendingAction(AdminActionType.CONFIRM_PAYMENT, row.reservationId, row.contactName)
    }

    /** U rozběhnutého kurzu se místo prostého potvrzení ptá na vratku. */
    fun cancelReservation(row: AdminParticipantRow) {
        run(
            errorMessage = { it.localizedMessage(currentStrings) },
            block = { reservations.startedCourseCancellation(row.reservationId) },
            onSuccess = { preview ->
                if (preview != null) startedCourseCancel = StartedCourseCancelDraft(row.reservationId, row.contactName, preview)
                else pendingAction = PendingAction(AdminActionType.CANCEL_RESERVATION, row.reservationId, row.contactName)
            },
        )
    }

    fun dismissPendingAction() { pendingAction = null }

    fun requestCancelParticipation(row: AdminParticipantRow) { cancelParticipationDraft = CancelParticipationDraft(row) }

    fun setRefundAfterDeadline(value: Boolean) {
        cancelParticipationDraft = cancelParticipationDraft?.copy(refundAfterDeadline = value)
    }

    fun dismissCancelParticipation() { cancelParticipationDraft = null }

    fun confirmCancelParticipation() {
        val draft = cancelParticipationDraft ?: return
        val name = draft.row.contactName
        run(
            loading = { isModalLoading = it },
            errorMessage = { it.localizedMessage(currentStrings) },
            block = { reservations.cancelParticipation(draft.row, uuid, ignoreDeadline = draft.refundAfterDeadline) },
            onSuccess = { result ->
                val credited = result.walletCreditAmount?.takeIf { it > 0.0 }
                showToast(
                    if (credited != null) currentStrings.toastParticipationCancelledWithRefund(name, formatAmount(credited, currentStrings))
                    else currentStrings.toastParticipationCancelled(name)
                )
                refresh()
            },
        ).invokeOnCompletion { cancelParticipationDraft = null }
    }

    fun updateStartedCourseRefund(value: Number?) {
        startedCourseCancel = startedCourseCancel?.copy(refundInput = value)
    }

    fun dismissStartedCourseCancel() { startedCourseCancel = null }

    fun confirmStartedCourseCancel() {
        val draft = startedCourseCancel ?: return
        val amount = refundAmountOrNull(draft.refundInput) ?: return
        run(
            loading = { isModalLoading = it },
            errorMessage = { it.localizedMessage(currentStrings) },
            block = { reservations.cancel(draft.reservationId, refundAmount = amount) },
            onSuccess = { showToast(currentStrings.toastReservationCancelled(draft.participantName)); refresh() },
        ).invokeOnCompletion { startedCourseCancel = null }
    }

    /**
     * Vrátí omluveného do lekce. Kredit za omluvenku mu server strhne, proto se to
     * potvrzuje modalem a ne jedním klikem.
     */
    fun revokeOptOut(row: AdminParticipantRow) {
        revokingOptOutId = row.reservationId
        run(
            errorMessage = { it.localizedMessage(currentStrings) },
            block = { lessons.revokeOptOut(row.reservationId, uuid) },
            onSuccess = { showToast(currentStrings.toastOptOutRevoked(row.contactName)); refresh() },
        ).invokeOnCompletion { revokingOptOutId = null; revokeOptOutPending = null }
    }

    fun confirmPendingAction(action: PendingAction) {
        when (action.type) {
            AdminActionType.CONFIRM_PAYMENT -> run(
                loading = { isModalLoading = it },
                errorMessage = { it.localizedMessage(currentStrings) },
                block = { reservations.confirmPayment(action.reservationId) },
                onSuccess = { showToast(currentStrings.toastPaymentConfirmed(action.participantName)); refresh() },
            ).invokeOnCompletion { pendingAction = null }
            AdminActionType.CANCEL_RESERVATION -> run(
                loading = { isModalLoading = it },
                errorMessage = { it.localizedMessage(currentStrings) },
                block = { reservations.cancel(action.reservationId) },
                onSuccess = { showToast(currentStrings.toastReservationCancelled(action.participantName)); refresh() },
            ).invokeOnCompletion { pendingAction = null }
        }
    }
}

fun IComponent.buildAdminEventDetailModel(
    scope: CoroutineScope,
    router: Router,
    eventId: String,
    isSeries: Boolean,
): AdminEventDetailModel {
    val admin = getService<AdminServiceInterface>(serializersModules = RpcSerializersModules)
    val reservation = getService<ReservationServiceInterface>(serializersModules = RpcSerializersModules)
    val event = getService<EventServiceInterface>(serializersModules = RpcSerializersModules)
    return AdminEventDetailModel(
        scope = scope,
        queries = EventDetailQueries(admin),
        lifecycle = EventLifecycleUseCase(admin),
        lessons = SeriesLessonsUseCase(admin),
        reservations = AdminReservationUseCase(admin, reservation, event),
        auditLog = EventAuditLogQueries(admin),
        router = router,
        eventId = eventId,
        isSeries = isSeries,
    )
}
