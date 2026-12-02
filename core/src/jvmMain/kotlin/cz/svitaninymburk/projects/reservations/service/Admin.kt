package cz.svitaninymburk.projects.reservations.service

import cz.svitaninymburk.projects.reservations.reservation.ReservationKind
import cz.svitaninymburk.projects.reservations.util.nowInAppTimeZone
import cz.svitaninymburk.projects.reservations.util.APP_TIMEZONE
import arrow.core.Either
import arrow.core.left
import arrow.core.raise.context.ensureNotNull
import arrow.core.raise.Raise
import arrow.core.raise.either
import arrow.core.raise.ensure
import cz.svitaninymburk.projects.reservations.repository.event.EventInstanceRepository
import cz.svitaninymburk.projects.reservations.repository.event.EventSeriesRepository
import cz.svitaninymburk.projects.reservations.repository.event.INACTIVE_RESERVATION_STATUSES
import cz.svitaninymburk.projects.reservations.repository.payment.NewPaymentEvent
import cz.svitaninymburk.projects.reservations.repository.payment.PaymentEventRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.ReservationRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.SeriesLessonOptOutRepository
import cz.svitaninymburk.projects.reservations.repository.user.UserRepository
import cz.svitaninymburk.projects.reservations.error.AdminError
import cz.svitaninymburk.projects.reservations.admin.ReservationsPage
import cz.svitaninymburk.projects.reservations.admin.EventsPage
import cz.svitaninymburk.projects.reservations.admin.SchedulePage
import cz.svitaninymburk.projects.reservations.admin.SeriesExtraLessons
import cz.svitaninymburk.projects.reservations.admin.SeriesInstancesPage
import cz.svitaninymburk.projects.reservations.admin.PaymentEventsPage
import cz.svitaninymburk.projects.reservations.reservation.PaymentEvent
import cz.svitaninymburk.projects.reservations.admin.AdminDashboardData
import cz.svitaninymburk.projects.reservations.admin.AdminEventDetailData
import cz.svitaninymburk.projects.reservations.admin.CancellationRefundRow
import cz.svitaninymburk.projects.reservations.admin.AdminEventListItem
import cz.svitaninymburk.projects.reservations.admin.AdminParticipantRow
import cz.svitaninymburk.projects.reservations.admin.AdminPendingReservation
import cz.svitaninymburk.projects.reservations.admin.AdminReservationListItem
import cz.svitaninymburk.projects.reservations.admin.AdminScheduleItem
import cz.svitaninymburk.projects.reservations.admin.AdminUpcomingEvent
import cz.svitaninymburk.projects.reservations.admin.AdminUserListItem
import cz.svitaninymburk.projects.reservations.event.AddSeriesLessonRequest
import cz.svitaninymburk.projects.reservations.event.CreateEventAndInstancesRequest
import cz.svitaninymburk.projects.reservations.event.CreateEventAndSeriesRequest
import cz.svitaninymburk.projects.reservations.event.CreateEventDefinitionRequest
import cz.svitaninymburk.projects.reservations.event.CreateEventSeriesRequest
import cz.svitaninymburk.projects.reservations.event.CustomFieldDefinition
import cz.svitaninymburk.projects.reservations.event.EventDefinition
import cz.svitaninymburk.projects.reservations.event.EventInstance
import cz.svitaninymburk.projects.reservations.event.EventSeries
import cz.svitaninymburk.projects.reservations.event.LessonConfig
import cz.svitaninymburk.projects.reservations.event.parseOwnerEmails
import cz.svitaninymburk.projects.reservations.repository.event.EventDefinitionRepository
import cz.svitaninymburk.projects.reservations.wallet.Wallet
import cz.svitaninymburk.projects.reservations.wallet.WalletTransaction
import cz.svitaninymburk.projects.reservations.wallet.WalletTransactionReason
import cz.svitaninymburk.projects.reservations.wallet.WalletsPage
import cz.svitaninymburk.projects.reservations.reservation.Reference
import cz.svitaninymburk.projects.reservations.reservation.Reservation
import cz.svitaninymburk.projects.reservations.reservation.StartedCourseCancellation
import cz.svitaninymburk.projects.reservations.reservation.SeriesLessonOptOut
import cz.svitaninymburk.projects.reservations.reservation.isFreePrice
import cz.svitaninymburk.projects.reservations.user.User
import cz.svitaninymburk.projects.reservations.admin.AuditLogPage
import cz.svitaninymburk.projects.reservations.audit.AuditCategory
import cz.svitaninymburk.projects.reservations.audit.AuditEventType
import cz.svitaninymburk.projects.reservations.repository.audit.AuditRepository
import cz.svitaninymburk.projects.reservations.repository.audit.InMemoryAuditRepository
import cz.svitaninymburk.projects.reservations.util.AuditSubject
import cz.svitaninymburk.projects.reservations.util.withAuditSubject
import cz.svitaninymburk.projects.reservations.util.captureEmailError
import cz.svitaninymburk.projects.reservations.util.humanReadable
import cz.svitaninymburk.projects.reservations.util.hourMinute
import io.ktor.util.logging.KtorSimpleLogger
import arrow.fx.coroutines.parZip
import kotlin.reflect.jvm.jvmName
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.uuid.Uuid

class AdminDashboardService(
    private val eventDefinitionRepository: EventDefinitionRepository,
    private val eventSeriesRepository: EventSeriesRepository,
    private val eventInstanceRepository: EventInstanceRepository,
    private val reservationRepository: ReservationRepository,
    private val userRepository: UserRepository,
    private val emailService: EmailService,
    private val paymentEventRepository: PaymentEventRepository,
    private val walletService: WalletService,
    private val refundService: RefundService,
    private val seriesLessonOptOutRepository: SeriesLessonOptOutRepository,
    private val seriesScheduleRefresher: SeriesScheduleRefresher,
    private val waitlistPromoter: WaitlistPromoter,
    private val audit: AuditService = AuditService(InMemoryAuditRepository()),
    private val auditRepository: AuditRepository = InMemoryAuditRepository(),
    /**
     * Přeposílání mailů z historie. Volitelné jen kvůli testům, které si admina
     * skládají ručně a QR generátor ani base URL nemají — v běhu ho vždy dodá DI.
     */
    private val emailResender: EmailResendService? = null,
    /** Viz stejný parametr u [ReservationService]. */
    private val emailDispatcher: EmailDispatcher = InlineEmailDispatcher,
    private val lessonOptOutRefunds: LessonOptOutRefunds = LessonOptOutRefunds(
        seriesLessonOptOutRepository, eventSeriesRepository, walletService, refundService,
    ),
    private val targetResolver: ReservationTargetResolver = ReservationTargetResolver(eventInstanceRepository, eventSeriesRepository),
    /** Maily lektorům o přiřazení a změnách termínů; bez něj (testy) se neposílají. */
    private val lecturerNotifier: LecturerNotifier? = null,
): AdminServiceInterface {

    private val logger = KtorSimpleLogger(this::class.jvmName)
    private val lessonParticipants = LessonParticipants(reservationRepository, seriesLessonOptOutRepository)

    /**
     * Storno mail účastníkovi, mimo požadavek.
     *
     * Rušení akce nebo kurzu obchází účastníky v cyklu, takže se tu sčítá jedno
     * SMTP kolo na každého — u dvaceti přihlášených to je z požadavku minuta
     * čekání a reálné riziko timeoutu. Na výsledku odeslání nic nezávisí, jen se
     * loguje, takže se odpověď nemá proč zdržovat.
     */
    private suspend fun dispatchCancellationNotice(
        res: Reservation,
        eventTitle: String,
        subject: AuditSubject? = null,
    ) {
        val send: suspend () -> Unit = {
            emailService.sendCancellationNotice(res.contactEmail, eventTitle, res.id, res.locale)
                .onLeft { captureEmailError(logger, "Failed to send cancellation email for ${res.id}: $it") }
        }
        // Subjekt si dispatcher vyzvedne z kontextu ve chvíli předání, ne až při odesílání.
        if (subject == null) emailDispatcher.dispatch(send)
        else withAuditSubject(subject) { emailDispatcher.dispatch(send) }
    }

    /** Ke které akci rezervace patří; u lekce kurzu dohledá i kurz. */
    private suspend fun auditSubjectOf(reservation: Reservation): AuditSubject = when (val ref = reservation.reference) {
        is Reference.Instance -> AuditSubject(
            seriesId = eventInstanceRepository.get(ref.id)?.seriesId,
            instanceId = ref.id,
            reservationId = reservation.id,
            label = reservation.contactName,
        )
        is Reference.Series -> AuditSubject(
            seriesId = ref.id,
            reservationId = reservation.id,
            label = reservation.contactName,
        )
        // Služba úseků patří volitelnému modulu, historie zná jen rezervaci.
        is Reference.Slot -> AuditSubject(
            reservationId = reservation.id,
            label = reservation.contactName,
        )
    }

    /**
     * Vratka do peněženky při rušení z adminu. Storno už proběhlo a nesmí se kvůli
     * vratce vrátit, takže chyba se jen zaloguje.
     */
    private suspend fun refundSafely(res: Reservation, subject: AuditSubject, refund: suspend (Wallet) -> Unit) {
        try {
            withAuditSubject(subject) { refund(walletService.walletForRefund(res)) }
        } catch (e: Exception) {
            logger.error("Failed to refund reservation ${res.id}", e)
        }
    }

    /**
     * Stornuje každou dosud nezrušenou rezervaci na [reference], pošle oznámení a při
     * [refund] vrátí, co z ní ještě nebylo vráceno. S [historyDetail] se do historie
     * zapíše i storno každé rezervace a oznámení se přiřadí k akci; mazání ho
     * nepředává — tam stačí záznam o smazání akce.
     */
    private suspend fun cancelAllReservations(
        reference: Reference,
        noticeTitle: String,
        refund: Boolean,
        seriesId: Uuid?,
        instanceId: Uuid?,
        historyDetail: String?,
        noRefundFor: Set<Uuid> = emptySet(),
    ) {
        reservationRepository.findByReference(reference)
            .filter { it.status != Reservation.Status.CANCELLED }
            .forEach { res ->
                reservationRepository.updateStatus(res.id, Reservation.Status.CANCELLED)
                val resSubject = AuditSubject(seriesId, instanceId, res.id, res.contactName)
                val refundThis = refund && res.id !in noRefundFor
                if (historyDetail != null) {
                    audit.record(
                        type = AuditEventType.RESERVATION_CANCELLED,
                        subjectLabel = res.contactName,
                        seriesId = seriesId,
                        instanceId = instanceId,
                        reservationId = res.id,
                        amount = res.paidAmount,
                        detail = if (refund && !refundThis && res.paidAmount > 0.0) "$historyDetail, kredit nevracen (rozhodl admin)"
                        else historyDetail,
                    )
                }
                dispatchCancellationNotice(res, noticeTitle, resSubject.takeIf { historyDetail != null })
                if (refundThis && res.paidAmount > 0.0) {
                    refundSafely(res, resSubject) { wallet -> refundService.refundWholeReservation(wallet, res) }
                }
            }
    }

    /**
     * Pro volitelné moduly, které mažou vlastní cíl rezervací (např. službu hlídání):
     * stornuje rezervace na [references] stejně jako smazání akce — oznámení zákazníkům
     * a při [refund] vratka do peněženky. Záznam o smazání si modul zapíše sám.
     */
    suspend fun cancelReservationsOfDeletedTarget(references: Collection<Reference>, noticeTitle: String, refund: Boolean) {
        references.distinct().forEach { reference ->
            cancelAllReservations(reference, noticeTitle, refund, seriesId = null, instanceId = null, historyDetail = null)
        }
    }

    override suspend fun getDashboardSummary(): Either<AdminError.GetSummary, AdminDashboardData> = either {
        val now = nowInAppTimeZone()
        val todayStart = now.date.atTime(0, 0)
        val todayEnd = now.date.atTime(23, 59, 59)
        val endOfWeek = now.date.plus(DatePeriod(days = 7)).atTime(23, 59, 59)

        val allReservations = reservationRepository.findAll()
        val pendingReservations = allReservations.filter { it.status == Reservation.Status.PENDING_PAYMENT }

        val pendingPaymentsTotal = pendingReservations.sumOf { it.totalPrice }
        val pendingPaymentsCount = pendingReservations.size

        val todaysInstances = eventInstanceRepository.findByDateRange(todayStart, todayEnd)
            .filter { !it.isCancelled }

        // Stejné číslo jako na prezenčce každé dnešní lekce.
        val todayParticipantsCount = todaysInstances.sumOf { lessonParticipants.seatCount(it) }

        val instancesThisWeek = eventInstanceRepository.findByDateRange(now, endOfWeek).filter { !it.isCancelled }
        val freeSpotsThisWeek = instancesThisWeek.sumOf { maxOf(0, it.capacity - it.occupiedSpots) }

        val upcomingEventsData = eventInstanceRepository.findByDateRange(now, now.date.plus(DatePeriod(days = 30)).atTime(23,59))
            .filter { !it.isCancelled && it.startDateTime > now }
            .sortedBy { it.startDateTime }
            .take(5)
            .map { instance ->
                AdminUpcomingEvent(
                    id = instance.id,
                    title = instance.title,
                    startDateTime = instance.startDateTime,
                    occupiedSpots = instance.occupiedSpots,
                    capacity = instance.capacity
                )
            }

        val pendingReservationsData = pendingReservations
            .sortedByDescending { it.createdAt }
            .take(5)
            .map { res ->
                val eventName = when (val ref = res.reference) {
                    is Reference.Instance -> eventInstanceRepository.get(ref.id)?.title ?: "Neznámá událost"
                    is Reference.Series -> eventSeriesRepository.get(ref.id)?.title ?: "Neznámý kurz"
                    is Reference.Slot -> targetResolver.resolve(ref)?.title ?: "Neznámá služba"
                }

                AdminPendingReservation(
                    id = res.id,
                    contactName = res.contactName,
                    eventName = eventName,
                    totalPrice = res.totalPrice,
                    variableSymbol = res.variableSymbol,
                )
            }

        AdminDashboardData(
            todayParticipantsCount = todayParticipantsCount,
            pendingPaymentsTotal = pendingPaymentsTotal,
            pendingPaymentsCount = pendingPaymentsCount,
            freeSpotsThisWeek = freeSpotsThisWeek,
            upcomingEvents = upcomingEventsData,
            pendingReservations = pendingReservationsData,
        )
    }

    override suspend fun markReservationAsPaid(reservationId: Uuid): Either<AdminError.MarkReservationPaid, Unit> = either {
        val reservation = ensureNotNull(reservationRepository.findById(reservationId)) { AdminError.ReservationNotFound(reservationId) }

        ensure(reservation.status == Reservation.Status.PENDING_PAYMENT) { AdminError.WrongReservationState(reservation.status) }

        val paidReservation = reservation.copy(status = Reservation.Status.CONFIRMED, paidAmount = reservation.totalPrice)
        reservationRepository.save(paidReservation)

        runCatching {
            paymentEventRepository.insert(
                NewPaymentEvent(
                    reservationId = reservationId,
                    amount = reservation.totalPrice,
                    type = reservation.paymentType,
                    source = PaymentEvent.Source.MANUAL_ADMIN,
                )
            )
        }.onFailure { e ->
            println("WARNING: Failed to record payment event for reservation $reservationId: ${e.message}")
        }

        val subject = auditSubjectOf(reservation)
        audit.record(
            type = AuditEventType.PAYMENT_PAIRED_MANUAL,
            subjectLabel = reservation.contactName,
            seriesId = subject.seriesId,
            instanceId = subject.instanceId,
            reservationId = reservationId,
            amount = reservation.totalPrice,
            detail = "Ručně označeno jako zaplacené",
        )

        withAuditSubject(subject) {
            // Platba nesmí padnout na vratce — zaplaceno už je uložené.
            runCatching { lessonOptOutRefunds.settleAfterPayment(paidReservation) }
                .onFailure { logger.error("Failed to settle lesson opt-out refunds for reservation $reservationId", it) }

            emailDispatcher.dispatch {
                emailService.sendPaymentReceivedConfirmation(reservation)
                    .onLeft { captureEmailError(logger, "Failed to send payment-received email for reservation ${reservation.id}: $it") }
            }
        }
    }

    override suspend fun getEventDetail(eventId: Uuid, isSeries: Boolean): Either<AdminError.GetEventDetail, AdminEventDetailData> = either {
        val title: String
        val subtitle: String
        val capacity: Int
        val occupiedSpots: Int
        val waitlistCapacity: Int
        val customFields: List<CustomFieldDefinition>
        var isCancelled = false
        var isRunningCourse = false
        var lessonSeriesId: Uuid? = null
        var lessonInstance: EventInstance? = null

        if (isSeries) {
            val series = ensureNotNull(eventSeriesRepository.get(eventId)) { AdminError.EventSeriesNotFound(eventId) }
            title = series.title
            subtitle = "Kurz (${series.lessonCount} lekcí) • Od ${series.startDate}"
            capacity = series.capacity
            occupiedSpots = series.occupiedSpots
            waitlistCapacity = series.waitlistCapacity
            customFields = series.customFields
            isCancelled = series.isCancelled
            isRunningCourse = eventInstanceRepository.findBySeries(eventId).courseHasStarted(nowInAppTimeZone())
        } else {
            val instance = ensureNotNull(eventInstanceRepository.get(eventId)) { AdminError.EventInstanceNotFound(eventId) }
            lessonInstance = instance
            title = instance.title
            subtitle = if (instance.seriesId != null) "Lekce kurzu • ${instance.startDateTime.humanReadable}"
            else "Jednorázová událost • ${instance.startDateTime.humanReadable}"
            capacity = instance.capacity
            occupiedSpots = instance.occupiedSpots
            waitlistCapacity = instance.waitlistCapacity
            customFields = instance.customFields
            isCancelled = instance.isCancelled
            lessonSeriesId = instance.seriesId
        }

        val reference = if (isSeries) Reference.Series(eventId) else Reference.Instance(eventId)

        val eventReservations = reservationRepository.findByReference(reference)

        val activeReservations = eventReservations.filter { it.status != Reservation.Status.CANCELLED }
        val totalCollected = activeReservations
            .filter { it.status == Reservation.Status.CONFIRMED }
            .sumOf { it.totalPrice }

        suspend fun toRow(res: cz.svitaninymburk.projects.reservations.reservation.Reservation) = AdminParticipantRow(
            reservationId = res.id,
            contactName = res.contactName,
            contactEmail = res.contactEmail,
            contactPhone = res.contactPhone,
            seatCount = res.seatCount,
            totalPrice = res.totalPrice,
            status = res.status,
            paymentType = res.paymentType,
            createdAt = res.createdAt,
            customValues = res.customValues,
            walletCode = walletService.findLinkedToReservation(res)?.code,
        )

        val directParticipants = eventReservations
            .filter { it.holdsSeat }
            .sortedBy { it.createdAt }
            .map { toRow(it) }

        // U lekce kurzu drží místo i zapsaní na kurz (viz LessonParticipants) — bez
        // nich by seznam neseděl na obsazenost v hlavičce. Omluvení místo nedrží,
        // takže mezi účastníky nepatří; vedle nich ale musí být vidět, jinak nejde
        // omylem podanou omluvenku vzít zpět.
        val enrollees = lessonInstance?.let { lessonParticipants.courseEnrollees(it) }
        val seriesParticipants = enrollees?.attending.orEmpty()
            .sortedBy { it.createdAt }
            .map { toRow(it).copy(fromSeries = true) }
        val optedOut = enrollees?.optedOut.orEmpty()
            .sortedBy { it.createdAt }
            .map { toRow(it).copy(fromSeries = true) }

        // Přihlášky na kurz jdou za přímé rezervace, ne mezi ně — v tabulce i na
        // vytištěné prezenčce tak drží pohromadě a je vidět, odkud se berou.
        val participants = directParticipants + seriesParticipants

        val waitlist = activeReservations
            .filter { it.status == Reservation.Status.WAITLISTED }
            .sortedBy { it.createdAt }
            .map { toRow(it) }

        AdminEventDetailData(
            eventId = eventId,
            title = title,
            subtitle = subtitle,
            capacity = capacity,
            occupiedSpots = occupiedSpots,
            totalCollected = totalCollected,
            customFields = customFields,
            participants = participants,
            waitlist = waitlist,
            waitlistCapacity = waitlistCapacity,
            isCancelled = isCancelled,
            seriesId = lessonSeriesId,
            optedOut = optedOut,
            isRunningCourse = isRunningCourse,
        )
    }

    override suspend fun getAllReservations(searchQuery: String?, page: Int, pageSize: Int, includeCancelled: Boolean, kind: ReservationKind?): Either<AdminError.GetReservations, ReservationsPage> = either {
        ensure(page >= 0) { AdminError.FailedToGetReservations("Neplatná stránka.") }
        ensure(pageSize in 1..200) { AdminError.FailedToGetReservations("Neplatná velikost stránky.") }
        try {
            val (reservations, totalCount) = parZip(
                { reservationRepository.findAllPaged(searchQuery, page, pageSize, includeCancelled, kind) },
                { reservationRepository.countAll(searchQuery, includeCancelled, kind) },
            ) { r, c -> r to c }

            val instanceIds = reservations.mapNotNull { (it.reference as? Reference.Instance)?.id }
            val seriesIds = reservations.mapNotNull { (it.reference as? Reference.Series)?.id }
            val (instancesById, seriesById) = parZip(
                { eventInstanceRepository.getAll(instanceIds).associateBy { it.id } },
                { eventSeriesRepository.getAll(seriesIds).associateBy { it.id } },
            ) { i, s -> i to s }
            val slotsByReference = targetResolver.resolveAll(reservations.map { it.reference }.filterIsInstance<Reference.Slot>())

            val items = reservations.map { res ->
                var eventTitle = "Neznámá událost"
                var eventDate = ""
                var customFields: List<CustomFieldDefinition> = emptyList()

                when (val ref = res.reference) {
                    is Reference.Instance -> instancesById[ref.id]?.let { instance ->
                        eventTitle = instance.title
                        eventDate = instance.startDateTime.humanReadable
                        customFields = instance.customFields
                    }
                    is Reference.Series -> seriesById[ref.id]?.let { series ->
                        eventTitle = series.title
                        eventDate = "Kurz (od ${series.startDate})"
                        customFields = series.customFields
                    }
                    is Reference.Slot -> slotsByReference[ref]?.let { slot ->
                        eventTitle = slot.title
                        eventDate = "${slot.startDateTime.humanReadable}–${slot.endDateTime.time.hourMinute}"
                        customFields = slot.customFields
                    }
                }

                AdminReservationListItem(
                    id = res.id,
                    contactName = res.contactName,
                    contactEmail = res.contactEmail,
                    contactPhone = res.contactPhone,
                    eventTitle = eventTitle,
                    eventDate = eventDate,
                    seatCount = res.seatCount,
                    totalPrice = res.totalPrice,
                    variableSymbol = res.variableSymbol,
                    status = res.status,
                    paymentType = res.paymentType,
                    walletDeductedAmount = res.walletDeductedAmount,
                    createdAt = res.createdAt,
                    customFields = customFields,
                    customValues = res.customValues,
                )
            }

            ReservationsPage(items = items, page = page, pageSize = pageSize, totalCount = totalCount)
        } catch (e: Exception) {
            e.printStackTrace()
            raise(AdminError.FailedToGetReservations("Nepodařilo se načíst seznam rezervací: ${e.message}"))
        }
    }

    override suspend fun getAllEvents(page: Int, pageSize: Int, includePast: Boolean): Either<AdminError.GetEvents, EventsPage> = either {
        ensure(page >= 0) { AdminError.FailedToGetEvents("Neplatná stránka.") }
        ensure(pageSize in 1..200) { AdminError.FailedToGetEvents("Neplatná velikost stránky.") }
        try {
            val now = nowInAppTimeZone()
            val today = now.date

            fun isInstancePast(i: EventInstance) = i.endDateTime < now
            fun isSeriesPast(s: EventSeries) = s.endDate < today

            // Načteme všechny děti, abychom zjistili, které definice mají jen proběhlé termíny.
            val (allInstances, allSeries) = parZip(
                { eventInstanceRepository.getAll(null) },
                { eventSeriesRepository.getAll(null) },
            ) { i, s -> i to s }

            val excludeDefinitionIds: Set<Uuid> = if (includePast) {
                emptySet()
            } else {
                val pastDefIds = (allInstances.filter { isInstancePast(it) }.map { it.definitionId } +
                    allSeries.filter { isSeriesPast(it) }.map { it.definitionId }).toSet()
                val upcomingDefIds = (allInstances.filter { !isInstancePast(it) }.map { it.definitionId } +
                    allSeries.filter { !isSeriesPast(it) }.map { it.definitionId }).toSet()
                // Definice, které mají děti, ale žádnou nadcházející. Definice bez dětí zůstávají.
                pastDefIds - upcomingDefIds
            }

            val (totalDefinitionCount, definitions) = parZip(
                { eventDefinitionRepository.countAll(excludeDefinitionIds) },
                { eventDefinitionRepository.findAllPaged(page, pageSize, excludeDefinitionIds) },
            ) { count, defs -> count to defs }
            val definitionIds = definitions.map { it.id }.toSet()

            val seriesDtos = allSeries
                .filter { it.definitionId in definitionIds && (includePast || !isSeriesPast(it)) }
                .map { s ->
                    AdminEventListItem(
                        id = s.id,
                        definitionId = s.definitionId,
                        title = s.title,
                        isSeries = true,
                        dateInfo = "Od ${s.startDate.humanReadable} (${s.lessonCount} lekcí)",
                        capacity = s.capacity,
                        occupiedSpots = s.occupiedSpots,
                        priceString = adminPriceLabel(s.price),
                        isPublished = s.isPublished,
                        isCancelled = s.isCancelled,
                        isPast = isSeriesPast(s),
                    )
                }

            val instanceDtos = allInstances
                .filter { it.seriesId == null && it.definitionId in definitionIds && (includePast || !isInstancePast(it)) }
                .map { i ->
                    AdminEventListItem(
                        id = i.id,
                        definitionId = i.definitionId,
                        title = i.title,
                        isSeries = false,
                        dateInfo = i.startDateTime.humanReadable,
                        capacity = i.capacity,
                        occupiedSpots = i.occupiedSpots,
                        priceString = adminPriceLabel(i.price),
                        isPublished = i.isPublished,
                        isCancelled = i.isCancelled,
                        isPast = isInstancePast(i),
                    )
                }

            val definitionDtos = definitions.map { d ->
                AdminEventListItem(
                    id = d.id,
                    definitionId = null,
                    title = d.title,
                    isSeries = false,
                    dateInfo = "Šablona",
                    capacity = d.defaultCapacity,
                    occupiedSpots = 0,
                    priceString = adminPriceLabel(d.defaultPrice),
                    isDefinitionOnly = true,
                )
            }

            EventsPage(
                items = seriesDtos + instanceDtos + definitionDtos,
                page = page,
                pageSize = pageSize,
                totalDefinitionCount = totalDefinitionCount,
            )
        } catch (e: Exception) {
            e.printStackTrace()
            raise(AdminError.FailedToGetEvents("Nepodařilo se načíst katalog událostí: ${e.message}"))
        }
    }

    override suspend fun getSchedule(page: Int, pageSize: Int, includePast: Boolean): Either<AdminError.GetSchedule, SchedulePage> = either {
        ensure(page >= 0) { AdminError.FailedToGetSchedule("Neplatná stránka.") }
        ensure(pageSize in 1..200) { AdminError.FailedToGetSchedule("Neplatná velikost stránky.") }
        try {
            val now = nowInAppTimeZone()
            // Bez minulosti se okno posouvá podle konce termínu, aby právě probíhající
            // akce ze seznamu nadcházejících nezmizela.
            val from = if (includePast) null else now

            val (totalCount, pastCount, rows) = parZip(
                { eventInstanceRepository.countScheduled(from = from) },
                { eventInstanceRepository.countScheduled(until = now) },
                { eventInstanceRepository.findScheduledPaged(from, page, pageSize) },
            ) { total, past, items -> Triple(total, past, items) }

            SchedulePage(
                items = rows.map { instance ->
                    AdminScheduleItem(
                        id = instance.id,
                        title = instance.title,
                        startDateTime = instance.startDateTime,
                        endDateTime = instance.endDateTime,
                        seriesId = instance.seriesId,
                        capacity = instance.capacity,
                        occupiedSpots = instance.occupiedSpots,
                        isPast = instance.endDateTime < now,
                    )
                },
                page = page,
                pageSize = pageSize,
                totalCount = totalCount,
                pastCount = pastCount,
            )
        } catch (e: Exception) {
            e.printStackTrace()
            raise(AdminError.FailedToGetSchedule("Nepodařilo se načíst rozvrh: ${e.message}"))
        }
    }

    override suspend fun createEventDefinition(request: CreateEventDefinitionRequest): Either<AdminError.CreateEvent, Uuid> = either {
        try {
            val newDefinition = EventDefinition(
                id = Uuid.random(),
                title = request.title,
                description = request.description,
                defaultPrice = request.defaultPrice,
                defaultCapacity = request.defaultCapacity,
                defaultWaitlistCapacity = request.defaultWaitlistCapacity,
                defaultDuration = request.defaultDuration,
                allowedPaymentTypes = request.allowedPaymentTypes,
                customFields = request.customFields,
                ownerEmails = parseOwnerEmails(request.ownerEmails),
                showAttendeeCount = request.showAttendeeCount,
                allowMultipleSeats = request.allowMultipleSeats,
            )

            eventDefinitionRepository.create(newDefinition)
            recordDefinitionCreated(newDefinition)

            newDefinition.id
        } catch (e: Exception) {
            e.printStackTrace()
            raise(AdminError.FailedToCreateEvent("Nepodařilo se vytvořit definici: ${e.message}"))
        }
    }

    override suspend fun createEventSeries(request: CreateEventSeriesRequest): Either<AdminError.CreateSeries, Uuid> = either {
        try {
            val newSeries = EventSeries(
                id = Uuid.random(),
                definitionId = request.definitionId,
                title = request.title,
                description = request.description,
                price = request.price,
                capacity = request.capacity,
                waitlistCapacity = request.waitlistCapacity,
                startDate = request.startDate,
                endDate = request.endDate,
                lessonCount = request.lessonCount,
                allowedPaymentTypes = request.allowedPaymentTypes,
                customFields = request.customFields,
                lessonDayOfWeek = request.lessonDayOfWeek,
                lessonStartTime = request.lessonStartTime,
                lessonEndTime = request.lessonEndTime,
                ownerEmails = parseOwnerEmails(request.ownerEmails),
                showAttendeeCount = request.showAttendeeCount,
                allowMultipleSeats = request.allowMultipleSeats,
                lessonPrice = request.lessonPrice,
                lessonRefundAmount = request.lessonRefundAmount,
                reservationDeadline = request.reservationDeadline,
                reservationDeadlineMessage = request.reservationDeadlineMessage,
                isPublished = request.isPublished,
            )

            createSeriesWithLessons(newSeries, request.customLessons)

            newSeries.id
        } catch (e: Exception) {
            e.printStackTrace()
            raise(AdminError.FailedToCreateSeries("Nepodařilo se vytvořit kurz: ${e.message}"))
        }
    }

    /**
     * Uloží nový kurz a založí mu lekce. Jediné místo pro obě cesty zakládání kurzu
     * (createEventSeries nad existující šablonou, createEventAndSeries i se šablonou) —
     * dřív měla každá svou kopii a ta druhá bez customLessons nezaložila ani jednu
     * lekci, protože jí chyběl den a čas lekcí.
     */
    private suspend fun createSeriesWithLessons(series: EventSeries, customLessons: List<LessonConfig>?) {
        eventSeriesRepository.create(series)
        val lessons = lessonsForNewSeries(series, customLessons)
        lessons.forEach { eventInstanceRepository.create(it) }
        seriesScheduleRefresher.refresh(series.id)
        // Koncept nikomu nic nepošle — přiřazení vzniká až zveřejněním.
        lecturerNotifier?.let { it.notifyNewAssignments(emptySet(), it.assignmentsOfSeries(series.id)) }

        audit.record(
            type = AuditEventType.SERIES_CREATED,
            subjectLabel = series.title,
            seriesId = series.id,
            detail = "Lekcí: ${lessons.size}",
        )
    }

    /**
     * Lekce nového kurzu: buď přesně podle rozpisu z formuláře ([customLessons]),
     * nebo týdně od prvního výskytu dne lekce po [EventSeries.startDate]. Bez rozpisu
     * i bez dne a času kurz vznikne prázdný a lekce se přidávají ručně.
     */
    private fun lessonsForNewSeries(series: EventSeries, customLessons: List<LessonConfig>?): List<EventInstance> {
        // Bez ceny za lekci se lekce zakládají za cenu celého kurzu (chování před jejím zavedením).
        val perLessonPrice = series.lessonPrice ?: series.price

        fun lesson(start: LocalDateTime, end: LocalDateTime, isDropIn: Boolean) = EventInstance(
            id = Uuid.random(),
            definitionId = series.definitionId,
            seriesId = series.id,
            title = series.title,
            description = series.description,
            startDateTime = start,
            endDateTime = end,
            price = perLessonPrice,
            capacity = series.capacity,
            waitlistCapacity = series.waitlistCapacity,
            allowedPaymentTypes = series.allowedPaymentTypes,
            customFields = series.customFields,
            isDropIn = isDropIn,
            ownerEmails = series.ownerEmails,
            showAttendeeCount = series.showAttendeeCount,
            allowMultipleSeats = series.allowMultipleSeats,
            reservationDeadline = series.reservationDeadline,
            reservationDeadlineMessage = series.reservationDeadlineMessage,
            isPublished = series.isPublished,
        )

        if (customLessons != null) {
            return customLessons.map { lesson(it.startDateTime, it.endDateTime, it.isDropIn) }
        }

        val dayOfWeek = series.lessonDayOfWeek ?: return emptyList()
        val startTime = series.lessonStartTime ?: return emptyList()
        val endTime = series.lessonEndTime ?: return emptyList()
        var date = series.startDate
        while (date.dayOfWeek != dayOfWeek) {
            date = date.plus(1, DateTimeUnit.DAY)
        }
        return List(series.lessonCount) { week ->
            val lessonDate = date.plus(week, DateTimeUnit.WEEK)
            lesson(LocalDateTime(lessonDate, startTime), LocalDateTime(lessonDate, endTime), isDropIn = false)
        }
    }

    private suspend fun recordDefinitionCreated(definition: EventDefinition) {
        audit.record(type = AuditEventType.DEFINITION_CREATED, subjectLabel = definition.title)
    }

    override suspend fun createEventAndInstances(request: CreateEventAndInstancesRequest): Either<AdminError.CreateEvent, Uuid> = either {
        try {
            val newDefinition = EventDefinition(
                id = Uuid.random(),
                title = request.title,
                description = request.description,
                defaultPrice = request.defaultPrice,
                defaultCapacity = request.defaultCapacity,
                defaultWaitlistCapacity = request.defaultWaitlistCapacity,
                defaultDuration = request.defaultDuration,
                allowedPaymentTypes = request.allowedPaymentTypes,
                customFields = request.customFields,
                ownerEmails = parseOwnerEmails(request.ownerEmails),
                showAttendeeCount = request.showAttendeeCount,
                allowMultipleSeats = request.allowMultipleSeats,
            )
            eventDefinitionRepository.create(newDefinition)
            recordDefinitionCreated(newDefinition)

            val tz = APP_TIMEZONE
            request.dateTimes.forEach { startDateTime ->
                val instance = EventInstance(
                    id = Uuid.random(),
                    definitionId = newDefinition.id,
                    title = newDefinition.title,
                    description = newDefinition.description,
                    startDateTime = startDateTime,
                    endDateTime = (startDateTime.toInstant(tz) + newDefinition.defaultDuration).toLocalDateTime(tz),
                    price = newDefinition.defaultPrice,
                    capacity = newDefinition.defaultCapacity,
                    waitlistCapacity = request.defaultWaitlistCapacity,
                    allowedPaymentTypes = newDefinition.allowedPaymentTypes,
                    customFields = newDefinition.customFields,
                    ownerEmails = newDefinition.ownerEmails,
                    showAttendeeCount = newDefinition.showAttendeeCount,
                    allowMultipleSeats = newDefinition.allowMultipleSeats,
                    reservationDeadline = request.reservationDeadline,
                    reservationDeadlineMessage = request.reservationDeadlineMessage,
                    isPublished = request.isPublished,
                )
                eventInstanceRepository.create(instance)
                audit.record(
                    type = AuditEventType.EVENT_CREATED,
                    subjectLabel = instance.title,
                    instanceId = instance.id,
                    detail = "Termín ${instance.startDateTime}",
                )
            }
            lecturerNotifier?.let { it.notifyNewAssignments(emptySet(), it.assignmentsOfDefinition(newDefinition.id)) }
            newDefinition.id
        } catch (e: Exception) {
            e.printStackTrace()
            raise(AdminError.FailedToCreateEvent("Nepodařilo se vytvořit událost: ${e.message}"))
        }
    }

    override suspend fun createEventAndSeries(request: CreateEventAndSeriesRequest): Either<AdminError.CreateSeries, Uuid> = either {
        try {
            val newDefinition = EventDefinition(
                id = Uuid.random(),
                title = request.title,
                description = request.description,
                defaultPrice = request.defaultPrice,
                defaultCapacity = request.defaultCapacity,
                defaultWaitlistCapacity = request.defaultWaitlistCapacity,
                defaultDuration = request.defaultDuration,
                allowedPaymentTypes = request.allowedPaymentTypes,
                customFields = request.customFields,
                ownerEmails = parseOwnerEmails(request.ownerEmails),
                showAttendeeCount = request.showAttendeeCount,
                allowMultipleSeats = request.allowMultipleSeats,
            )
            eventDefinitionRepository.create(newDefinition)
            recordDefinitionCreated(newDefinition)

            val newSeries = EventSeries(
                id = Uuid.random(),
                definitionId = newDefinition.id,
                title = newDefinition.title,
                description = newDefinition.description,
                price = newDefinition.defaultPrice,
                capacity = newDefinition.defaultCapacity,
                waitlistCapacity = request.defaultWaitlistCapacity,
                startDate = request.startDate,
                endDate = request.endDate,
                lessonCount = request.lessonCount,
                allowedPaymentTypes = newDefinition.allowedPaymentTypes,
                customFields = newDefinition.customFields,
                lessonDayOfWeek = request.lessonDayOfWeek,
                lessonStartTime = request.lessonStartTime,
                lessonEndTime = request.lessonEndTime,
                ownerEmails = newDefinition.ownerEmails,
                showAttendeeCount = newDefinition.showAttendeeCount,
                allowMultipleSeats = newDefinition.allowMultipleSeats,
                lessonPrice = request.lessonPrice,
                lessonRefundAmount = request.lessonRefundAmount,
                reservationDeadline = request.reservationDeadline,
                reservationDeadlineMessage = request.reservationDeadlineMessage,
                isPublished = request.isPublished,
            )
            createSeriesWithLessons(newSeries, request.customLessons)

            newDefinition.id
        } catch (e: Exception) {
            e.printStackTrace()
            raise(AdminError.FailedToCreateSeries("Nepodařilo se vytvořit kurz: ${e.message}"))
        }
    }

    override suspend fun getAllUsers(): Either<AdminError.GetUsers, List<AdminUserListItem>> = either {
        try {
            val users = userRepository.findAll()
            val allReservations = reservationRepository.findAll()

            val reservationCountByUser = allReservations
                .filter { it.registeredUserId != null }
                .groupBy { it.registeredUserId!! }
                .mapValues { (_, reservations) -> reservations.size }

            users.map { user ->
                AdminUserListItem(
                    id = user.id,
                    name = user.name,
                    surname = user.surname,
                    email = user.email,
                    role = user.role,
                    authType = when (user) {
                        is User.Google -> AdminUserListItem.AuthType.GOOGLE
                        is User.Email -> AdminUserListItem.AuthType.EMAIL
                    },
                    reservationCount = reservationCountByUser[user.id] ?: 0
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            raise(AdminError.FailedToGetUsers("Nepodařilo se načíst seznam uživatelů: ${e.message}"))
        }
    }

    override suspend fun updateUserRole(userId: Uuid, newRole: User.Role): Either<AdminError.UpdateUserRole, Unit> = either {
        val user = ensureNotNull(userRepository.findById(userId)) { AdminError.UserNotFound(userId) }
        val updatedUser = when (user) {
            is User.Email -> user.copy(role = newRole)
            is User.Google -> user.copy(role = newRole)
        }
        userRepository.update(userId, updatedUser)
    }

    override suspend fun deleteUser(userId: Uuid): Either<AdminError.DeleteUser, Unit> = either {
        val success = userRepository.delete(userId)
        if (!success) raise(AdminError.UserNotFound(userId))
    }

    override suspend fun getEventDefinitionForEdit(id: Uuid): Either<AdminError.GetEditData, EventDefinition> = either {
        ensureNotNull(eventDefinitionRepository.get(id)) { AdminError.DefinitionNotFound(id) }
    }

    override suspend fun getEventInstanceForEdit(id: Uuid): Either<AdminError.GetEditData, EventInstance> = either {
        ensureNotNull(eventInstanceRepository.get(id)) { AdminError.InstanceNotFoundForEdit(id) }
    }

    override suspend fun getEventSeriesForEdit(id: Uuid): Either<AdminError.GetEditData, EventSeries> = either {
        ensureNotNull(eventSeriesRepository.get(id)) { AdminError.SeriesNotFoundForEdit(id) }
    }

    override suspend fun updateEventInstance(id: Uuid, request: cz.svitaninymburk.projects.reservations.event.UpdateEventInstanceRequest): Either<AdminError.UpdateEvent, Unit> = either {
        val existing = ensureNotNull(eventInstanceRepository.get(id)) { AdminError.InstanceNotFoundForEdit(id) }
        val previousStartDateTime = existing.startDateTime
        val lecturersBefore = lecturerNotifier?.assignmentsOfInstance(id)
        eventInstanceRepository.update(
            existing.copy(
                title = request.title,
                description = request.description,
                startDateTime = request.startDateTime,
                endDateTime = request.endDateTime,
                price = request.price,
                capacity = request.capacity,
                waitlistCapacity = request.waitlistCapacity,
                allowedPaymentTypes = request.allowedPaymentTypes,
                customFields = request.customFields,
                ownerEmails = parseOwnerEmails(request.ownerEmails),
                isDropIn = request.isDropIn,
                showAttendeeCount = request.showAttendeeCount,
                allowMultipleSeats = request.allowMultipleSeats,
                reservationDeadline = request.reservationDeadline,
                reservationDeadlineMessage = request.reservationDeadlineMessage,
            )
        )

        // Zvednutá kapacita uvolní místa, na která se mají posunout náhradníci — jinak
        // by v pořadníku zůstali svítit i u lekce, kde je volno.
        if (request.capacity > existing.capacity) {
            waitlistPromoter.promoteAfterCapacityIncrease(Reference.Instance(id))
        }

        // Send reschedule notification if datetime changed and instance belongs to a series
        if (previousStartDateTime != request.startDateTime && existing.seriesId != null) {
            val seriesId = existing.seriesId!!
            val series = eventSeriesRepository.get(seriesId)

            audit.record(
                type = AuditEventType.LESSON_RESCHEDULED,
                subjectLabel = series?.title ?: existing.title,
                seriesId = seriesId,
                instanceId = id,
                detail = "Přesunuto z ${existing.startDateTime} na ${request.startDateTime}",
            )

            reservationRepository.findByReference(Reference.Series(seriesId))
                .filter { it.status != Reservation.Status.CANCELLED }
                .forEach { res ->
                    withAuditSubject(
                        AuditSubject(seriesId = seriesId, instanceId = id, reservationId = res.id, label = res.contactName)
                    ) {
                        emailDispatcher.dispatch {
                            emailService.sendLessonRescheduledNotification(
                                reservation = res,
                                seriesTitle = series?.title ?: existing.title,
                                oldDateTime = existing.startDateTime,
                                newDateTime = request.startDateTime,
                            ).onLeft { captureEmailError(logger, "Failed to send reschedule email for ${res.id}: $it") }
                        }
                    }
                }
        }

        existing.seriesId?.let { seriesScheduleRefresher.refresh(it) }

        lecturerNotifier?.let {
            it.notifyNewAssignments(lecturersBefore, it.assignmentsOfInstance(id))
            it.notifyRescheduled(existing, id)
        }

        audit.record(
            type = if (existing.seriesId != null) AuditEventType.LESSON_UPDATED else AuditEventType.EVENT_UPDATED,
            subjectLabel = request.title,
            seriesId = existing.seriesId,
            instanceId = id,
        )
    }

    override suspend fun setInstancePublished(id: Uuid, published: Boolean): Either<AdminError.UpdateEvent, Unit> = either {
        val existing = ensureNotNull(eventInstanceRepository.get(id)) { AdminError.InstanceNotFoundForEdit(id) }
        val lecturersBefore = lecturerNotifier?.assignmentsOfInstance(id)
        eventInstanceRepository.update(existing.copy(isPublished = published))
        lecturerNotifier?.let { it.notifyNewAssignments(lecturersBefore, it.assignmentsOfInstance(id)) }

        val type = when {
            existing.seriesId != null && published -> AuditEventType.LESSON_PUBLISHED
            existing.seriesId != null -> AuditEventType.LESSON_UNPUBLISHED
            published -> AuditEventType.EVENT_PUBLISHED
            else -> AuditEventType.EVENT_UNPUBLISHED
        }
        audit.record(type = type, subjectLabel = existing.title, seriesId = existing.seriesId, instanceId = id)
    }

    override suspend fun setSeriesPublished(id: Uuid, published: Boolean): Either<AdminError.UpdateSeries, Unit> = either {
        val existing = ensureNotNull(eventSeriesRepository.get(id)) { AdminError.SeriesNotFoundForEdit(id) }
        val lecturersBefore = lecturerNotifier?.assignmentsOfSeries(id)
        eventSeriesRepository.update(existing.copy(isPublished = published))

        // Lekce si stav zveřejnění kopírují při založení kurzu. Bez propsání měl kurz
        // uložený jako koncept po zveřejnění lekce „Lze individuálně“ dál skryté
        // (nešly rezervovat) a skrytý kurz je naopak nechal veřejné. Stejně jako
        // u ostatních polí (propagateSeriesEditToLessons) se mění jen lekce, které
        // měly původní stav kurzu.
        if (existing.isPublished != published) {
            eventInstanceRepository.findBySeries(id).forEach { lesson ->
                if (lesson.isPublished == existing.isPublished) {
                    eventInstanceRepository.update(lesson.copy(isPublished = published))
                }
            }
        }

        lecturerNotifier?.let { it.notifyNewAssignments(lecturersBefore, it.assignmentsOfSeries(id)) }

        audit.record(
            type = if (published) AuditEventType.SERIES_PUBLISHED else AuditEventType.SERIES_UNPUBLISHED,
            subjectLabel = existing.title,
            seriesId = id,
        )
    }

    override suspend fun updateEventSeries(id: Uuid, request: cz.svitaninymburk.projects.reservations.event.UpdateEventSeriesRequest): Either<AdminError.UpdateSeries, Unit> = either {
        val existing = ensureNotNull(eventSeriesRepository.get(id)) { AdminError.SeriesNotFoundForEdit(id) }
        val lecturersBefore = lecturerNotifier?.assignmentsOfSeries(id)
        val updated = existing.copy(
            title = request.title,
            description = request.description,
            price = request.price,
            capacity = request.capacity,
            waitlistCapacity = request.waitlistCapacity,
            allowedPaymentTypes = request.allowedPaymentTypes,
            customFields = request.customFields,
            ownerEmails = parseOwnerEmails(request.ownerEmails),
            showAttendeeCount = request.showAttendeeCount,
            allowMultipleSeats = request.allowMultipleSeats,
            lessonPrice = request.lessonPrice,
            lessonRefundAmount = request.lessonRefundAmount,
            reservationDeadline = request.reservationDeadline,
            reservationDeadlineMessage = request.reservationDeadlineMessage,
        )
        eventSeriesRepository.update(updated)
        propagateSeriesEditToLessons(existing, updated)

        // Kurz má vlastní pořadník (viz waitlist_capacity na event_series), takže zvednutá
        // kapacita posune náhradníky stejně jako u jednorázové lekce.
        if (request.capacity > existing.capacity) {
            waitlistPromoter.promoteAfterCapacityIncrease(Reference.Series(id))
        }

        // Změna ceny za lekci je vědomý zásah do celého kurzu: přepíše i lekce s ručně
        // upravenou cenou. Vyprázdnění pole vrátí lekce na cenu kurzu — přesně to slibuje
        // nápověda u pole. Už vytvořené rezervace se nemění, ty si cenu drží u sebe.
        if (request.lessonPrice != existing.lessonPrice) {
            val newLessonPrice = request.lessonPrice ?: request.price
            eventInstanceRepository.findBySeries(id).forEach { lesson ->
                if (lesson.price != newLessonPrice) {
                    eventInstanceRepository.update(lesson.copy(price = newLessonPrice))
                }
            }
        } else if (request.lessonPrice == null && request.price != existing.price) {
            // Bez ceny za lekci se lekce prodávají za cenu kurzu — tak to říká nápověda
            // u pole. Změna ceny kurzu se proto propíše do lekcí, které ji pořád měly;
            // lekce s ručně upravenou cenou (updateEventInstance) si ji nechá, stejně
            // jako ostatní pole v propagateSeriesEditToLessons.
            eventInstanceRepository.findBySeries(id).forEach { lesson ->
                if (lesson.price == existing.price) {
                    eventInstanceRepository.update(lesson.copy(price = request.price))
                }
            }
        }

        lecturerNotifier?.let { it.notifyNewAssignments(lecturersBefore, it.assignmentsOfSeries(id)) }

        audit.record(type = AuditEventType.SERIES_UPDATED, subjectLabel = updated.title, seriesId = id)
    }

    /**
     * Lekce si pole kurzu kopírují při založení (createEventSeries, addSeriesLesson),
     * takže pozdější úprava kurzu v nich bez tohohle nikdy neobjeví — typicky popis
     * doplněný až po vygenerování lekcí.
     *
     * Propisuje se jen pole, které se v kurzu opravdu změnilo, a jen do lekcí, které
     * v něm měly pořád původní hodnotu kurzu. Lekce upravená samostatně
     * (updateEventInstance) si svou hodnotu nechá — admin ji tam dal schválně.
     * Cena má vlastní pravidlo v updateEventSeries.
     */
    private suspend fun propagateSeriesEditToLessons(before: EventSeries, after: EventSeries) {
        fun <T> inherit(old: T, new: T, current: T): T = if (old != new && current == old) new else current

        eventInstanceRepository.findBySeries(after.id).forEach { lesson ->
            val propagated = lesson.copy(
                title = inherit(before.title, after.title, lesson.title),
                description = inherit(before.description, after.description, lesson.description),
                capacity = inherit(before.capacity, after.capacity, lesson.capacity),
                waitlistCapacity = inherit(before.waitlistCapacity, after.waitlistCapacity, lesson.waitlistCapacity),
                allowedPaymentTypes = inherit(before.allowedPaymentTypes, after.allowedPaymentTypes, lesson.allowedPaymentTypes),
                customFields = inherit(before.customFields, after.customFields, lesson.customFields),
                ownerEmails = inherit(before.ownerEmails, after.ownerEmails, lesson.ownerEmails),
                showAttendeeCount = inherit(before.showAttendeeCount, after.showAttendeeCount, lesson.showAttendeeCount),
                allowMultipleSeats = inherit(before.allowMultipleSeats, after.allowMultipleSeats, lesson.allowMultipleSeats),
                reservationDeadline = inherit(before.reservationDeadline, after.reservationDeadline, lesson.reservationDeadline),
                reservationDeadlineMessage = inherit(
                    before.reservationDeadlineMessage, after.reservationDeadlineMessage, lesson.reservationDeadlineMessage,
                ),
            )
            if (propagated == lesson) return@forEach
            eventInstanceRepository.update(propagated)
            // Stejně jako u úpravy jednotlivé lekce: víc míst posune náhradníky
            // z pořadníku lekce. Proběhlé a zrušené lekce promoter sám přeskočí.
            if (propagated.capacity > lesson.capacity) {
                waitlistPromoter.promoteAfterCapacityIncrease(Reference.Instance(lesson.id))
            }
        }
    }

    override suspend fun addSeriesLesson(
        request: cz.svitaninymburk.projects.reservations.event.AddSeriesLessonRequest,
    ): Either<AdminError.AddLesson, Uuid> = either {
        val series = ensureNotNull(eventSeriesRepository.get(request.seriesId)) {
            AdminError.SeriesNotFoundForAddLesson(request.seriesId)
        }
        if (request.isOutsideCourse) return@either addExtraLesson(series, request)
        try {
            val instance = EventInstance(
                id = Uuid.random(),
                definitionId = series.definitionId,
                seriesId = series.id,
                title = series.title,
                description = series.description,
                startDateTime = request.startDateTime,
                endDateTime = request.endDateTime,
                price = series.lessonPrice ?: series.price,
                capacity = series.capacity,
                waitlistCapacity = series.waitlistCapacity,
                allowedPaymentTypes = series.allowedPaymentTypes,
                customFields = series.customFields,
                isDropIn = request.isDropIn,
                ownerEmails = series.ownerEmails,
                showAttendeeCount = series.showAttendeeCount,
                allowMultipleSeats = series.allowMultipleSeats,
                reservationDeadline = series.reservationDeadline,
                reservationDeadlineMessage = series.reservationDeadlineMessage,
                isPublished = series.isPublished,
            )
            eventInstanceRepository.create(instance)
            seriesScheduleRefresher.refresh(series.id)
            audit.record(
                type = AuditEventType.LESSON_CREATED,
                subjectLabel = series.title,
                seriesId = series.id,
                instanceId = instance.id,
                detail = "Lekce ${instance.startDateTime}",
            )
            instance.id
        } catch (e: Exception) {
            e.printStackTrace()
            raise(AdminError.FailedToAddLesson("Nepodařilo se přidat lekci: ${e.message}"))
        }
    }

    /**
     * Lekce mimo kurz: samostatná akce ze šablony kurzu, bez `seriesId`. Přihlášení
     * na kurz ji tak nemají v ceně, nedostanou o ní mail a při jejím zrušení ani kredit
     * — týká se jen těch, kdo si ji rezervují zvlášť. Do počtu lekcí kurzu se nepočítá.
     * Ke kurzu ji váže jen šablona ([getSeriesExtraLessons]); každý kurz má vlastní.
     */
    private suspend fun Raise<AdminError.AddLesson>.addExtraLesson(
        series: EventSeries,
        request: cz.svitaninymburk.projects.reservations.event.AddSeriesLessonRequest,
    ): Uuid {
        // Cena celého kurzu jako záložní cena by u kurzu bez ceny za lekci udělala
        // z hodiny navíc lekci za tisíce — radši ji musí admin zadat.
        val price = request.price ?: series.lessonPrice
            ?: raise(AdminError.FailedToAddLesson("Zadejte cenu lekce mimo kurz."))
        ensure(price >= 0.0) { AdminError.FailedToAddLesson("Cena lekce nemůže být záporná.") }
        return try { createExtraLesson(series, request, price) } catch (e: Exception) {
            e.printStackTrace()
            raise(AdminError.FailedToAddLesson("Nepodařilo se přidat lekci: ${e.message}"))
        }
    }

    private suspend fun createExtraLesson(
        series: EventSeries,
        request: cz.svitaninymburk.projects.reservations.event.AddSeriesLessonRequest,
        price: Double,
    ): Uuid {
        val instance = EventInstance(
            id = Uuid.random(),
            definitionId = series.definitionId,
            seriesId = null,
            title = series.title,
            description = series.description,
            startDateTime = request.startDateTime,
            endDateTime = request.endDateTime,
            price = price,
            capacity = series.capacity,
            waitlistCapacity = series.waitlistCapacity,
            allowedPaymentTypes = series.allowedPaymentTypes,
            customFields = series.customFields,
            ownerEmails = series.ownerEmails,
            showAttendeeCount = series.showAttendeeCount,
            allowMultipleSeats = series.allowMultipleSeats,
            reservationDeadline = series.reservationDeadline,
            reservationDeadlineMessage = series.reservationDeadlineMessage,
            isPublished = series.isPublished,
        )
        eventInstanceRepository.create(instance)
        audit.record(
            type = AuditEventType.EVENT_CREATED,
            subjectLabel = instance.title,
            seriesId = series.id,
            instanceId = instance.id,
            detail = "Lekce mimo kurz ${instance.startDateTime}",
        )
        lecturerNotifier?.let { it.notifyNewAssignments(emptySet(), it.assignmentsOfInstance(instance.id)) }
        return instance.id
    }

    override suspend fun getSeriesExtraLessons(seriesId: Uuid): Either<AdminError.GetInstances, SeriesExtraLessons> = either {
        val series = eventSeriesRepository.get(seriesId) ?: raise(AdminError.GetInstances.Failed)
        try {
            val lessons = eventInstanceRepository.getAllByDefinitionIds(listOf(series.definitionId))
                .filter { it.seriesId == null }
                .sortedBy { it.startDateTime }
            SeriesExtraLessons(lessons = lessons, lessonPrice = series.lessonPrice)
        } catch (e: Exception) {
            logger.error("Failed to load extra lessons of series=$seriesId", e)
            raise(AdminError.GetInstances.Failed)
        }
    }

    override suspend fun updateEventDefinition(id: Uuid, request: cz.svitaninymburk.projects.reservations.event.UpdateEventDefinitionRequest): Either<AdminError.UpdateDefinition, Unit> = either {
        val existing = ensureNotNull(eventDefinitionRepository.get(id)) { AdminError.DefinitionNotFound(id) }
        val lecturersBefore = lecturerNotifier?.assignmentsOfDefinition(id)
        val updated = existing.copy(
            title = request.title,
            description = request.description,
            defaultPrice = request.defaultPrice,
            defaultCapacity = request.defaultCapacity,
            defaultDuration = request.defaultDuration,
            allowedPaymentTypes = request.allowedPaymentTypes,
            customFields = request.customFields,
            ownerEmails = parseOwnerEmails(request.ownerEmails),
            showAttendeeCount = request.showAttendeeCount,
            allowMultipleSeats = request.allowMultipleSeats,
        )
        eventDefinitionRepository.update(updated)

        audit.record(
            type = AuditEventType.DEFINITION_UPDATED,
            subjectLabel = updated.title,
            detail = if (request.propagateToChildren) "Propsáno do akcí a kurzů ze šablony" else null,
        )

        if (request.propagateToChildren) {
            val (childInstances, childSeries) = parZip(
                { eventInstanceRepository.getAllByDefinitionIds(listOf(id)) },
                { eventSeriesRepository.getAllByDefinitionIds(listOf(id)) },
            ) { i, s -> i to s }

            // Lekce kurzu si drží cenu za lekci — ta je vlastnost kurzu, ne šablony,
            // takže ji propagace ceny ze šablony nesmí přepsat.
            val lessonPriceBySeries = childSeries.mapNotNull { s -> s.lessonPrice?.let { s.id to it } }.toMap()

            childInstances.forEach { instance ->
                eventInstanceRepository.update(
                    instance.copy(
                        title = request.title,
                        description = request.description,
                        price = instance.seriesId?.let { lessonPriceBySeries[it] } ?: request.defaultPrice,
                        capacity = request.defaultCapacity,
                        allowedPaymentTypes = request.allowedPaymentTypes,
                        customFields = request.customFields,
                        ownerEmails = parseOwnerEmails(request.ownerEmails),
                        showAttendeeCount = request.showAttendeeCount,
                        allowMultipleSeats = request.allowMultipleSeats,
                    )
                )
            }

            childSeries.forEach { series ->
                eventSeriesRepository.update(
                    series.copy(
                        title = request.title,
                        description = request.description,
                        price = request.defaultPrice,
                        capacity = request.defaultCapacity,
                        allowedPaymentTypes = request.allowedPaymentTypes,
                        customFields = request.customFields,
                        ownerEmails = parseOwnerEmails(request.ownerEmails),
                        showAttendeeCount = request.showAttendeeCount,
                        allowMultipleSeats = request.allowMultipleSeats,
                    )
                )
            }
        }

        lecturerNotifier?.let { it.notifyNewAssignments(lecturersBefore, it.assignmentsOfDefinition(id)) }
    }

    override suspend fun deleteEventInstance(id: Uuid, refund: Boolean): Either<AdminError.DeleteEvent, Unit> = either {
        val instance = ensureNotNull(eventInstanceRepository.get(id)) { AdminError.InstanceNotFoundForEdit(id) }

        // Ještě před smazáním — pak už nebude z čeho vzít název.
        audit.record(
            type = if (instance.seriesId != null) AuditEventType.LESSON_DELETED else AuditEventType.EVENT_DELETED,
            subjectLabel = instance.title,
            seriesId = instance.seriesId,
            instanceId = id,
            detail = "Smazáno: ${instance.title} (${instance.startDateTime})",
        )

        cancelAllReservations(
            Reference.Instance(id), instance.title, refund,
            seriesId = instance.seriesId, instanceId = id, historyDetail = null,
        )

        // Smazaná budoucí lekce je pro zapsané na kurz totéž co zrušená. U proběhlé
        // lekce se nic neposílá ani nevrací — konala se.
        val seriesId = instance.seriesId
        if (seriesId != null && !instance.isCancelled && instance.startDateTime > nowInAppTimeZone()) {
            val series = eventSeriesRepository.get(seriesId)
            notifyAndCreditEnrollees(instance, seriesId, series, series?.title ?: instance.title, refund)
        }

        eventInstanceRepository.delete(id)
        instance.seriesId?.let { seriesScheduleRefresher.refresh(it) }
    }

    override suspend fun deleteEventSeries(id: Uuid, refund: Boolean): Either<AdminError.DeleteSeries, Unit> = either {
        val series = ensureNotNull(eventSeriesRepository.get(id)) { AdminError.SeriesNotFoundForEdit(id) }

        // Ještě před smazáním — pak už nebude z čeho vzít název.
        audit.record(
            type = AuditEventType.SERIES_DELETED,
            subjectLabel = series.title,
            seriesId = id,
            detail = "Smazáno: ${series.title}",
        )

        cancelAllReservations(
            Reference.Series(id), series.title, refund,
            seriesId = id, instanceId = null, historyDetail = null,
        )

        // Delete the series' lesson instances so they aren't left orphaned in the DB.
        // Cancel/refund any per-lesson (drop-in) reservations that reference an instance directly.
        eventInstanceRepository.findBySeries(id).forEach { instance ->
            cancelAllReservations(
                Reference.Instance(instance.id), instance.title, refund,
                seriesId = id, instanceId = instance.id, historyDetail = null,
            )
            eventInstanceRepository.delete(instance.id)
        }

        eventSeriesRepository.delete(id)
    }

    override suspend fun deleteEventDefinition(id: Uuid): Either<AdminError.DeleteDefinition, Unit> = either {
        val definition = ensureNotNull(eventDefinitionRepository.get(id)) { AdminError.DefinitionNotFound(id) }

        // Ještě před smazáním — pak už nebude z čeho vzít název.
        audit.record(
            type = AuditEventType.DEFINITION_DELETED,
            subjectLabel = definition.title,
            detail = "Smazáno: ${definition.title}",
        )

        val (childInstances, childSeries) = parZip(
            { eventInstanceRepository.getAllByDefinitionIds(listOf(id)) },
            { eventSeriesRepository.getAllByDefinitionIds(listOf(id)) },
        ) { i, s -> i to s }

        // Se šablonou mizí i její akce a kurzy; každá má vlastní historii,
        // takže záznam o smazání dostane každá zvlášť.
        childInstances.forEach { instance ->
            audit.record(
                type = if (instance.seriesId != null) AuditEventType.LESSON_DELETED else AuditEventType.EVENT_DELETED,
                subjectLabel = instance.title,
                seriesId = instance.seriesId,
                instanceId = instance.id,
                detail = "Smazáno se šablonou ${definition.title}",
            )
            cancelAllReservations(
                Reference.Instance(instance.id), instance.title, refund = true,
                seriesId = instance.seriesId, instanceId = instance.id, historyDetail = null,
            )
            eventInstanceRepository.delete(instance.id)
        }
        childSeries.forEach { series ->
            audit.record(
                type = AuditEventType.SERIES_DELETED,
                subjectLabel = series.title,
                seriesId = series.id,
                detail = "Smazáno se šablonou ${definition.title}",
            )
            cancelAllReservations(
                Reference.Series(series.id), series.title, refund = true,
                seriesId = series.id, instanceId = null, historyDetail = null,
            )
            eventSeriesRepository.delete(series.id)
        }

        eventDefinitionRepository.delete(id)
    }

    override suspend fun cancelEventInstance(id: Uuid, refund: Boolean, noRefundFor: Set<Uuid>): Either<AdminError.CancelEvent, Unit> = either {
        val instance = ensureNotNull(eventInstanceRepository.get(id)) {
            AdminError.InstanceNotFoundForCancel(id)
        }

        val now = nowInAppTimeZone()
        ensure(instance.startDateTime >= now) {
            AdminError.EventAlreadyPassed(id)
        }

        eventInstanceRepository.setCancelled(id)
        lecturerNotifier?.notifyLessonCancelled(instance)

        audit.record(
            type = if (instance.seriesId != null) AuditEventType.LESSON_CANCELLED else AuditEventType.EVENT_CANCELLED,
            subjectLabel = instance.title,
            seriesId = instance.seriesId,
            instanceId = id,
            detail = (if (refund) "Akce zrušena, kredit vracen" else "Akce zrušena bez vracení kreditu") +
                if (refund) noRefundNote(noRefundFor) else "",
        )

        // Lekce kurzu zrušená z jejího detailu — zapsaní na kurz na ni mají nárok
        // stejně jako samostatné rezervace.
        instance.seriesId?.let { seriesId ->
            seriesScheduleRefresher.refresh(seriesId)
            val series = eventSeriesRepository.get(seriesId)
            notifyAndCreditEnrollees(instance, seriesId, series, series?.title ?: instance.title, refund, noRefundFor)
        }

        cancelAllReservations(
            Reference.Instance(id), instance.title, refund,
            seriesId = instance.seriesId, instanceId = id, historyDetail = "Zrušeno se zrušením akce",
            noRefundFor = noRefundFor,
        )
    }

    override suspend fun cancelEventSeries(id: Uuid, refund: Boolean): Either<AdminError.CancelSeries, Unit> = either {
        val series = ensureNotNull(eventSeriesRepository.get(id)) {
            AdminError.SeriesNotFoundForCancel(id)
        }

        val now = nowInAppTimeZone()
        val lessons = eventInstanceRepository.findBySeries(id)
        // Proběhlé lekce se neruší, ani ta dnešní, která už začala — konaly se
        // a patří k nim docházka i historie.
        val remaining = lessons.lessonsNotYetStarted(now)
        ensure(remaining.isNotEmpty()) {
            AdminError.EventAlreadyPassed(id)
        }
        val started = lessons.courseHasStarted(now)

        eventSeriesRepository.setCancelled(id)
        lecturerNotifier?.notifyCourseCancelled(series, remaining)

        audit.record(
            type = AuditEventType.EVENT_CANCELLED,
            subjectLabel = series.title,
            seriesId = id,
            detail = when {
                started && refund -> "Zrušen zbytek rozběhnutého kurzu (${remaining.size} lekcí), kredit za lekce vracen"
                started -> "Zrušen zbytek rozběhnutého kurzu (${remaining.size} lekcí) bez vracení kreditu"
                refund -> "Kurz zrušen, kredit vracen"
                else -> "Kurz zrušen bez vracení kreditu"
            },
        )

        remaining.forEach { instance ->
            eventInstanceRepository.setCancelled(instance.id)
            if (started) {
                audit.record(
                    type = AuditEventType.LESSON_CANCELLED,
                    subjectLabel = series.title,
                    seriesId = id,
                    instanceId = instance.id,
                    detail = "Lekce ${instance.startDateTime} zrušena se zrušením kurzu",
                )
            }
            cancelDropInReservations(instance, series.title, refund, detail = "Zrušeno se zrušením kurzu")
        }

        if (started) {
            cancelRemainingLessonsForEnrollees(series, remaining, refund)
            seriesScheduleRefresher.refresh(id)
        } else {
            cancelEnrollments(series, refund)
        }
    }

    /**
     * Kurz, který ještě nezačal: zápisy se stornují a vrací se celá dosud
     * nevrácená částka — nikdo z kurzu nic neměl.
     */
    private suspend fun cancelEnrollments(series: EventSeries, refund: Boolean) =
        cancelAllReservations(
            Reference.Series(series.id), series.title, refund,
            seriesId = series.id, instanceId = null, historyDetail = "Zrušeno se zrušením kurzu",
        )

    /**
     * Rozběhnutý kurz: celé rezervace se nestornují (na část lekcí se už chodilo),
     * zruší se jen zbývající lekce — jako by admin rušil jednu po druhé
     * ([cancelSeriesLesson]). Každý zapsaný dostane jeden mail a jeden kredit za
     * všechny zbývající lekce dohromady místo jednoho za každou.
     */
    private suspend fun cancelRemainingLessonsForEnrollees(series: EventSeries, remaining: List<EventInstance>, refund: Boolean) {
        reservationRepository.findByReference(Reference.Series(series.id))
            .filter { it.status != Reservation.Status.CANCELLED }
            .forEach { res ->
                val resSubject = AuditSubject(series.id, null, res.id, res.contactName)

                // Náhradník místo v kurzu nemá a kurz už pokračovat nebude — z pořadníku ven.
                if (res.status == Reservation.Status.WAITLISTED) {
                    reservationRepository.updateStatus(res.id, Reservation.Status.CANCELLED)
                    audit.record(
                        type = AuditEventType.RESERVATION_CANCELLED,
                        subjectLabel = res.contactName,
                        seriesId = series.id,
                        reservationId = res.id,
                        detail = "Pořadník zrušen se zrušením kurzu",
                    )
                    dispatchCancellationNotice(res, series.title, resSubject)
                    return@forEach
                }

                // Nezaplacený zápis by po zrušení kurzu dál čekal na platbu celé ceny
                // za kurz, který už nepokračuje, a kredit za zrušené lekce by nedostal
                // ani po zaplacení (dorovnání po platbě řeší jen omluvenky). Stornuje
                // se proto celý. Jen PENDING_PAYMENT bez jediné koruny — zápis na kurz
                // zdarma je CONFIRMED a částečně zaplacený dostane kredit níž.
                if (res.status == Reservation.Status.PENDING_PAYMENT && res.paidAmount <= 0.0) {
                    reservationRepository.updateStatus(res.id, Reservation.Status.CANCELLED)
                    audit.record(
                        type = AuditEventType.RESERVATION_CANCELLED,
                        subjectLabel = res.contactName,
                        seriesId = series.id,
                        reservationId = res.id,
                        detail = "Nezaplacený zápis zrušen se zrušením kurzu",
                    )
                    dispatchCancellationNotice(res, series.title, resSubject)
                    return@forEach
                }

                // Z lekcí, ze kterých se už omluvil, kredit dostal (nebo nedostal) při omluvence.
                val optedOut = seriesLessonOptOutRepository.findByReservation(res.id).map { it.instanceId }.toSet()
                val affected = remaining.filter { it.id !in optedOut }
                if (affected.isEmpty()) return@forEach

                withAuditSubject(resSubject) {
                    emailDispatcher.dispatch {
                        emailService.sendRemainingLessonsCancelledNotification(
                            toEmail = res.contactEmail,
                            reservationId = res.id,
                            contactName = res.contactName,
                            seriesTitle = series.title,
                            lessonDateTimes = affected.map { it.startDateTime },
                            locale = res.locale,
                        ).onLeft { captureEmailError(logger, "Failed to send remaining-lessons-cancelled email for ${res.id}: $it") }
                    }
                }

                // Stejný kredit za lekci jako cancelSeriesLesson, jen za všechny zbývající najednou.
                val credit = if (refund) refundService.cappedLessonCredit(res, series, lessons = affected.size) else 0.0
                if (credit > 0.0) {
                    refundSafely(res, resSubject) { wallet ->
                        refundService.refundFixedAmount(
                            wallet, res, credit,
                            WalletTransactionReason.LESSON_OPT_OUT_REFUND,
                            detail = "Za ${affected.size} zrušených lekcí kurzu",
                        )
                    }
                }
            }
    }

    /**
     * Kdo si koupil jen jednu lekci (drop-in), přišel o celou svou rezervaci, ne
     * o lekci z kurzu — proto storno rezervace a vrácení zaplacené částky, ne
     * sazba za lekci. Uzávěrka 18:00 se neuplatní, chyba není na jeho straně.
     */
    private suspend fun cancelDropInReservations(
        instance: EventInstance,
        noticeTitle: String,
        refund: Boolean,
        detail: String,
        noRefundFor: Set<Uuid> = emptySet(),
    ) =
        cancelAllReservations(
            Reference.Instance(instance.id), noticeTitle, refund,
            seriesId = instance.seriesId, instanceId = instance.id, historyDetail = detail,
            noRefundFor = noRefundFor,
        )

    override suspend fun getSeriesInstances(seriesId: Uuid, page: Int, pageSize: Int): Either<AdminError.GetInstances, SeriesInstancesPage> = either {
        ensure(page >= 0) { AdminError.GetInstances.Failed }
        ensure(pageSize in 1..200) { AdminError.GetInstances.Failed }
        try {
            val items = eventInstanceRepository.findBySeriesPaged(seriesId, page, pageSize)
            val totalCount = eventInstanceRepository.countBySeries(seriesId)
            SeriesInstancesPage(items = items, page = page, pageSize = pageSize, totalCount = totalCount)
        } catch (e: Exception) {
            e.printStackTrace()
            raise(AdminError.GetInstances.Failed)
        }
    }

    /**
     * Zapsaní na kurz o lekci přicházejí stejně, ať ji admin zruší z karty lekcí
     * ([cancelSeriesLesson]), z detailu lekce ([cancelEventInstance]) nebo ji smaže
     * ([deleteEventInstance]): dostanou e-mail a při [refund] kredit za lekci jako
     * za omluvenku. Dřív to dělala jen karta lekcí — z detailu lekce se rušily jen
     * samostatné rezervace a zapsaní se o ničem nedozvěděli.
     */
    private suspend fun notifyAndCreditEnrollees(
        instance: EventInstance,
        seriesId: Uuid,
        series: EventSeries?,
        seriesTitle: String,
        refund: Boolean,
        noRefundFor: Set<Uuid> = emptySet(),
    ) {
        val instanceId = instance.id
        reservationRepository.findByReference(Reference.Series(seriesId))
            .filter { it.status != Reservation.Status.CANCELLED }
            .forEach { res ->
                withAuditSubject(
                    AuditSubject(seriesId = seriesId, instanceId = instanceId, reservationId = res.id, label = res.contactName)
                ) {
                    emailDispatcher.dispatch {
                        emailService.sendLessonCancelledNotification(
                            toEmail = res.contactEmail,
                            reservationId = res.id,
                            contactName = res.contactName,
                            seriesTitle = seriesTitle,
                            lessonDateTime = instance.startDateTime,
                            locale = res.locale,
                        ).onLeft { captureEmailError(logger, "Failed to send lesson-cancelled email for ${res.id}: $it") }
                    }
                }

                if (!refund || res.id in noRefundFor) return@forEach
                val alreadyOptedOut = seriesLessonOptOutRepository
                    .findByReservationAndInstance(res.id, instanceId) != null
                // Stejný kredit jako za omluvenku.
                val refundAmount = if (alreadyOptedOut) 0.0 else refundService.cappedLessonCredit(res, series)
                if (refundAmount > 0.0) {
                    refundSafely(res, AuditSubject(seriesId, instanceId, res.id, res.contactName)) { wallet ->
                        refundService.refundFixedAmount(
                            wallet, res, refundAmount,
                            WalletTransactionReason.LESSON_OPT_OUT_REFUND,
                        )
                    }
                }
            }
    }

    override suspend fun cancelSeriesLesson(instanceId: Uuid, noRefundFor: Set<Uuid>): Either<AdminError.CancelLesson, Unit> = either {
        val instance = ensureNotNull(eventInstanceRepository.get(instanceId)) { AdminError.CancelLesson.InstanceNotFound }
        val seriesId = instance.seriesId ?: raise(AdminError.CancelLesson.InstanceNotFound)
        // Zrušení lekce vyplácí kredit, takže druhé zavolání ho vyplatí znovu.
        // Tlačítko v UI po zrušení mizí, ale dvojklik nad neaktuálním seznamem
        // i přímé volání API sem dojdou.
        if (instance.isCancelled) return@either
        // Proběhlá lekce se konala — kredit by dostali i ti, kdo na ní byli.
        // Stejná laťka jako u cancelEventInstance.
        ensure(instance.startDateTime >= nowInAppTimeZone()) { AdminError.CancelLesson.AlreadyStarted }

        try {
            // Mark instance as cancelled
            eventInstanceRepository.update(instance.copy(isCancelled = true))
            seriesScheduleRefresher.refresh(seriesId)
            lecturerNotifier?.notifyLessonCancelled(instance)

            // Notify all active series enrollees + refund the lesson amount
            val series = eventSeriesRepository.get(seriesId)
            val seriesTitle = series?.title ?: instance.title

            audit.record(
                type = AuditEventType.LESSON_CANCELLED,
                subjectLabel = seriesTitle,
                seriesId = seriesId,
                instanceId = instanceId,
                detail = "Lekce ${instance.startDateTime} zrušena" + noRefundNote(noRefundFor),
            )

            notifyAndCreditEnrollees(instance, seriesId, series, seriesTitle, refund = true, noRefundFor = noRefundFor)

            // Stejný postup jako cancelEventInstance — viz cancelDropInReservations.
            cancelDropInReservations(
                instance, instance.title, refund = true, detail = "Zrušeno se zrušením lekce", noRefundFor = noRefundFor,
            )
        } catch (e: Exception) {
            e.printStackTrace()
            raise(AdminError.CancelLesson.Failed)
        }
    }

    override suspend fun getCancellationRefunds(
        instanceId: Uuid,
    ): Either<AdminError.CancelLesson, List<CancellationRefundRow>> = either {
        val instance = ensureNotNull(eventInstanceRepository.get(instanceId)) { AdminError.CancelLesson.InstanceNotFound }
        try {
            // Stejný výběr a tytéž výpočty jako notifyAndCreditEnrollees a cancelAllReservations,
            // jinak by dialog sliboval jinou částku, než pak odejde.
            val enrollees = instance.seriesId?.let { seriesId ->
                val series = eventSeriesRepository.get(seriesId)
                val optedOut = seriesLessonOptOutRepository.findByInstance(instanceId).map { it.reservationId }.toSet()
                reservationRepository.findByReference(Reference.Series(seriesId))
                    .filter { it.status != Reservation.Status.CANCELLED && it.id !in optedOut }
                    .map { it.toRefundRow(fromSeries = true, amount = refundService.cappedLessonCredit(it, series)) }
            }.orEmpty()
            val direct = reservationRepository.findByReference(Reference.Instance(instanceId))
                .filter { it.status != Reservation.Status.CANCELLED }
                .map { res ->
                    val amount = if (res.paidAmount > 0.0) refundService.refundableForWholeReservation(res) else 0.0
                    res.toRefundRow(fromSeries = false, amount = amount)
                }
            enrollees + direct
        } catch (e: Exception) {
            logger.error("Failed to compute cancellation refunds for instance=$instanceId", e)
            raise(AdminError.CancelLesson.Failed)
        }
    }

    private fun Reservation.toRefundRow(fromSeries: Boolean, amount: Double) = CancellationRefundRow(
        reservationId = id,
        contactName = contactName,
        seatCount = seatCount,
        fromSeries = fromSeries,
        refundAmount = amount,
    )

    /** Do historie akce: komu admin kredit vědomě nevrátil. */
    private suspend fun noRefundNote(noRefundFor: Set<Uuid>): String {
        if (noRefundFor.isEmpty()) return ""
        val names = noRefundFor.mapNotNull { reservationRepository.findById(it)?.contactName }
        return if (names.isEmpty()) "" else ", bez vrácení kreditu: ${names.joinToString()}"
    }

    override suspend fun getStartedCourseCancellation(
        reservationId: Uuid,
    ): Either<AdminError.GetStartedCourseCancellation, StartedCourseCancellation?> = either {
        val reservation = ensureNotNull(reservationRepository.findById(reservationId)) {
            AdminError.ReservationNotFound(reservationId)
        }
        val ref = reservation.reference
        if (ref !is Reference.Series) return@either null
        if (reservation.status == Reservation.Status.CANCELLED || reservation.status == Reservation.Status.WAITLISTED) return@either null

        val now = nowInAppTimeZone()
        val lessons = eventInstanceRepository.findBySeries(ref.id)
        if (!lessons.courseHasStarted(now)) return@either null

        val optedOut = seriesLessonOptOutRepository.findByReservation(reservation.id).map { it.instanceId }.toSet()
        refundService.startedCourseCancellation(reservation, eventSeriesRepository.get(ref.id), lessons, optedOut, now)
    }

    override suspend fun revokeLessonOptOut(
        reservationId: Uuid,
        instanceId: Uuid,
    ): Either<AdminError.RevokeOptOut, Unit> = either {
        val optOut = ensureNotNull(seriesLessonOptOutRepository.findByReservationAndInstance(reservationId, instanceId)) {
            AdminError.RevokeOptOut.OptOutNotFound
        }
        val reservation = ensureNotNull(reservationRepository.findById(reservationId)) {
            AdminError.RevokeOptOut.ReservationNotFound
        }
        val instance = ensureNotNull(eventInstanceRepository.get(instanceId)) {
            AdminError.RevokeOptOut.InstanceNotFound
        }

        // Omluvenka místo uvolnila a mohl ho zabrat čekatel nebo nová rezervace.
        // Obsazenost lekce se čte přes repository, která do ní dopočítá i přihlášky
        // na kurz (mínus omluvenky), takže tenhle člověk v ní ještě není.
        ensure(instance.occupiedSpots + reservation.seatCount <= instance.capacity) {
            AdminError.RevokeOptOut.LessonFull
        }

        try {
            // Kredit zpátky — přesně tolik, kolik za tuhle omluvenku odešlo. Ze
            // součtu za rezervaci to poznat nejde: je v něm i kredit za ostatní
            // omluvenky a za lekce zrušené adminem, takže vzetí zpět neproplacené
            // omluvenky by strhlo kredit za jinou.
            val toDebit = optOut.refundedAmount ?: legacyRevokeDebit(optOut, reservation, instance)
            // Stejný důvod jako u připsání: součet transakcí toho druhu je zároveň
            // strop pro další omluvenky, takže odečet musí jít proti němu.
            val debited = if (toDebit > 0.0) {
                walletService.findForReservation(reservation)?.let { wallet ->
                    val before = wallet.balance
                    walletService.debit(
                        wallet.id, toDebit, WalletTransactionReason.LESSON_OPT_OUT_REFUND, reservationId
                    )
                    minOf(toDebit, before)
                } ?: 0.0
            } else 0.0

            seriesLessonOptOutRepository.delete(reservationId, instanceId)

            audit.record(
                type = AuditEventType.RESERVATION_LESSON_OPT_OUT_REVOKED,
                subjectLabel = reservation.contactName,
                seriesId = instance.seriesId,
                instanceId = instanceId,
                reservationId = reservationId,
                amount = debited,
                detail = if (debited > 0.0) "omluvenka vzata zpět, kredit stržen"
                else "omluvenka vzata zpět, kredit se nevracel",
            )
        } catch (e: Exception) {
            logger.error("Failed to revoke lesson opt-out reservation=$reservationId instance=$instanceId", e)
            raise(AdminError.RevokeOptOut.Failed)
        }
    }

    /**
     * Omluvenka, u které se vyplacenou částku nepodařilo dohledat (viz
     * backfillOptOutRefundedAmounts) — dřívější odhad podle sazby kurzu
     * a součtu za rezervaci.
     */
    private suspend fun legacyRevokeDebit(optOut: SeriesLessonOptOut, reservation: Reservation, instance: EventInstance): Double {
        if (optOut.isLateCancellation) return 0.0
        val series = instance.seriesId?.let { eventSeriesRepository.get(it) }
        val perLesson = lessonCreditFor(reservation, series)
        val refunded = walletService.refundedForLessonOptOuts(reservation.id)
        return minOf(perLesson, refunded).coerceAtLeast(0.0)
    }

    override suspend fun getPaymentEvents(page: Int, pageSize: Int): Either<AdminError.GetPaymentEvents, PaymentEventsPage> = either {
        ensure(page >= 0) { AdminError.FailedToGetPaymentEvents("Neplatná stránka.") }
        ensure(pageSize in 1..200) { AdminError.FailedToGetPaymentEvents("Neplatná velikost stránky.") }
        val items = paymentEventRepository.findAll(page, pageSize)
        val total = paymentEventRepository.countAll()
        PaymentEventsPage(items = items, page = page, pageSize = pageSize, totalCount = total)
    }

    override suspend fun getEventAuditLog(
        eventId: Uuid,
        isSeries: Boolean,
        page: Int,
        pageSize: Int,
        category: AuditCategory?,
    ): Either<AdminError.GetEventAuditLog, AuditLogPage> = either {
        ensure(page >= 0) { AdminError.FailedToGetEventAuditLog("Neplatná stránka.") }
        ensure(pageSize in 1..200) { AdminError.FailedToGetEventAuditLog("Neplatná velikost stránky.") }

        // U lekce, která patří do kurzu, se přiberou i záznamy vedené na kurzu —
        // účastníci jsou zapsaní na kurz, ne na jednotlivou lekci.
        val parentSeriesId = if (isSeries) null else eventInstanceRepository.get(eventId)?.seriesId

        val (items, total) = parZip(
            { auditRepository.findForEvent(eventId, isSeries, category, page, pageSize, parentSeriesId) },
            { auditRepository.countForEvent(eventId, isSeries, category, parentSeriesId) },
        ) { i, c -> i to c }

        val phonesByReservation = reservationRepository
            .findByIds(items.mapNotNull { it.reservationId }.toSet())
            .mapNotNull { res -> res.contactPhone?.takeIf { it.isNotBlank() }?.let { res.id to it } }
            .toMap()
        val withPhones = items.map { event ->
            event.reservationId?.let(phonesByReservation::get)?.let { event.copy(contactPhone = it) } ?: event
        }

        AuditLogPage(items = withPhones, page = page, pageSize = pageSize, totalCount = total)
    }

    override suspend fun resendEmail(auditEventId: Uuid): Either<AdminError.ResendEmail, String> = either {
        val resender = ensureNotNull(emailResender) { AdminError.ResendEmail.NotResendable }
        resender.resend(auditEventId).bind()
    }

    override suspend fun getWallets(page: Int, pageSize: Int, hideEmpty: Boolean, searchQuery: String?): Either<AdminError.GetWallets, WalletsPage> =
        Either.catch { walletService.getAll(page, pageSize, hideEmpty, searchQuery) }
            .mapLeft { AdminError.WalletOperationFailed }

    /** Pro proklik z historie: /admin/wallets/{code} musí umět načíst jednu peněženku. */
    override suspend fun getWalletByCode(code: String): Either<AdminError.GetWallets, Wallet> = either {
        ensureNotNull(walletService.findByCode(code)) { AdminError.WalletOperationFailed }
    }

    override suspend fun getWalletTransactions(walletId: String): Either<AdminError.GetWallets, List<WalletTransaction>> =
        Either.catch { walletService.getTransactions(Uuid.parse(walletId)) }
            .mapLeft { AdminError.WalletOperationFailed }

    override suspend fun adjustWalletBalance(walletId: String, amount: Double, note: String, isCredit: Boolean): Either<AdminError.GetWallets, Wallet> =
        Either.catch {
            val id = Uuid.parse(walletId)
            if (isCredit) walletService.adminCredit(id, amount, note)
            else walletService.adminDebit(id, amount, note)
        }.mapLeft { AdminError.WalletOperationFailed }
}

/**
 * Popisek ceny pro admin seznamy. Skládá se na serveru, kde není i18n po ruce
 * (proto je měna napevno česky, jako doteď) — nula je „Zdarma", ne „0.0 Kč".
 */
internal fun adminPriceLabel(price: Double): String =
    if (isFreePrice(price)) "Zdarma" else "$price Kč"
