package cz.svitaninymburk.projects.reservations.slot

import arrow.core.Either
import cz.svitaninymburk.projects.reservations.audit.AuditEventType
import cz.svitaninymburk.projects.reservations.error.EmailError
import cz.svitaninymburk.projects.reservations.error.ReservationError
import cz.svitaninymburk.projects.reservations.repository.audit.InMemoryAuditRepository
import cz.svitaninymburk.projects.reservations.repository.confirmation.InMemoryProviderConfirmationTokenRepository
import cz.svitaninymburk.projects.reservations.repository.event.InMemoryEventDefinitionRepository
import cz.svitaninymburk.projects.reservations.repository.event.InMemoryEventInstanceRepository
import cz.svitaninymburk.projects.reservations.repository.event.InMemoryEventSeriesRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.InMemoryReservationRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.InMemorySeriesLessonOptOutRepository
import cz.svitaninymburk.projects.reservations.repository.wallet.InMemoryWalletRepository
import cz.svitaninymburk.projects.reservations.reservation.PaymentState
import cz.svitaninymburk.projects.reservations.reservation.PaymentType
import cz.svitaninymburk.projects.reservations.reservation.ProviderConfirmation
import cz.svitaninymburk.projects.reservations.reservation.ProviderConfirmationView
import cz.svitaninymburk.projects.reservations.reservation.Reservation
import cz.svitaninymburk.projects.reservations.reservation.ReservationTarget
import cz.svitaninymburk.projects.reservations.service.AuditService
import cz.svitaninymburk.projects.reservations.service.ConsoleEmailService
import cz.svitaninymburk.projects.reservations.service.EmailService
import cz.svitaninymburk.projects.reservations.service.PaymentTrigger
import cz.svitaninymburk.projects.reservations.service.ProviderConfirmationEmailService
import cz.svitaninymburk.projects.reservations.service.ProviderConfirmationService
import cz.svitaninymburk.projects.reservations.service.QrCodeGeneratorService
import cz.svitaninymburk.projects.reservations.service.ReservationService
import cz.svitaninymburk.projects.reservations.service.ReservationTargetResolver
import cz.svitaninymburk.projects.reservations.service.WalletService
import cz.svitaninymburk.projects.reservations.settings.AppSettings
import cz.svitaninymburk.projects.reservations.settings.AppSettingsProvider
import cz.svitaninymburk.projects.reservations.slot.repository.InMemoryAvailabilityExceptionRepository
import cz.svitaninymburk.projects.reservations.slot.repository.InMemoryAvailabilityRuleRepository
import cz.svitaninymburk.projects.reservations.slot.repository.InMemorySlotServiceRepository
import cz.svitaninymburk.projects.reservations.slot.repository.InMemorySlotStore
import cz.svitaninymburk.projects.reservations.util.APP_TIMEZONE
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlin.uuid.Uuid

/**
 * Potvrzení hlídání chůvou: rodič s hlídáním počítá, až ho chůva potvrdí odkazem z mailu
 * (nebo za ni admin). Celý tok přes skutečnou rezervaci úseku, jen maily se zachytávají.
 *
 * „Teď“ je pondělí 19. 10. 2026 8:00, služba má okno v úterý 8–12.
 */
class SlotProviderConfirmationSpec {

    private val monday8 = LocalDateTime(2026, 10, 19, 8, 0)
    private val clock = object : Clock {
        override fun now(): Instant = monday8.toInstant(APP_TIMEZONE)
    }

    private val store = InMemorySlotStore()
    private val serviceRepo = InMemorySlotServiceRepository(store)
    private val ruleRepo = InMemoryAvailabilityRuleRepository(store)
    private val exceptionRepo = InMemoryAvailabilityExceptionRepository(store)
    private val reservationRepo = InMemoryReservationRepository()
    private val tokenRepo = InMemoryProviderConfirmationTokenRepository()
    private val auditRepo = InMemoryAuditRepository()
    private val availability = SlotAvailability(serviceRepo, ruleRepo, exceptionRepo, reservationRepo)
    private val mails = CapturingMails()

    private val withBabysitters = service(
        owners = listOf("jana.chuva@test.cz", "petra.chuva@test.cz"),
        notify = listOf("centrum@test.cz"),
    )
    private val withoutBabysitter = service(owners = emptyList(), notify = listOf("centrum@test.cz"))

    private fun service(owners: List<String>, notify: List<String>) = SlotService(
        id = Uuid.random(),
        title = "Hlídání",
        description = "",
        step = 30.minutes,
        minDuration = 1.hours,
        maxDuration = 4.hours,
        pricePerHour = 100.0,
        capacity = 4,
        maxSeatsPerBooking = 3,
        allowedPaymentTypes = listOf(PaymentType.BANK_TRANSFER, PaymentType.ON_SITE),
        ownerEmails = owners,
        notifyEmails = notify,
        bookingHorizon = 14.days,
        isPublished = true,
    )

    init {
        runBlocking {
            listOf(withBabysitters, withoutBabysitter).forEach { service ->
                serviceRepo.create(service)
                ruleRepo.replaceForService(
                    service.id,
                    listOf(AvailabilityRule(Uuid.random(), service.id, DayOfWeek.TUESDAY, LocalTime(8, 0), LocalTime(12, 0), LocalDate(2026, 1, 1))),
                )
            }
        }
    }

    private val resolver = ReservationTargetResolver(InMemoryEventInstanceRepository(), InMemoryEventSeriesRepository(), availability)

    private val confirmations = ProviderConfirmationService(
        reservationRepository = reservationRepo,
        tokenRepository = tokenRepo,
        targetResolver = resolver,
        emailService = mails,
        confirmationEmails = mails,
        qrCodeService = StubQrCode,
        appBaseUrl = "https://test.example.com",
        slotBookingProvider = availability,
        audit = AuditService(auditRepo),
        clock = clock,
    )

    private val reservationService = ReservationService(
        eventInstanceRepository = InMemoryEventInstanceRepository(),
        eventSeriesRepository = InMemoryEventSeriesRepository(),
        eventDefinitionRepository = InMemoryEventDefinitionRepository(),
        reservationRepository = reservationRepo,
        emailService = mails,
        lectorEmailService = mails.lector,
        qrCodeService = StubQrCode,
        paymentTrigger = PaymentTrigger(),
        appBaseUrl = "https://test.example.com",
        seriesLessonOptOutRepository = InMemorySeriesLessonOptOutRepository(),
        walletService = WalletService(InMemoryWalletRepository()),
        walletEmailService = ConsoleEmailService(),
        appSettingsProvider = AppSettingsProvider.forTest(
            AppSettings(bankAccountNumber = "", fioToken = "", senderEmail = "", gmailAppPassword = "", senderDisplayName = "")
        ),
        targetResolver = resolver,
        providerConfirmations = confirmations,
    )

    private val booking = SlotBookingService(serviceRepo, availability, reservationService, clock)

    private fun admin(callerEmail: String? = "admin@test.cz") = SlotAdminService(
        services = serviceRepo,
        rules = ruleRepo,
        exceptions = exceptionRepo,
        availability = availability,
        reservations = reservationRepo,
        audit = AuditService(auditRepo),
        auditLog = auditRepo,
        canceller = { _, _, _ -> },
        confirmer = ReservationConfirmer(confirmations::confirmAsAdmin),
        clock = clock,
        callerEmail = { callerEmail },
    )

    private fun reserve(service: SlotService = withBabysitters, paymentType: PaymentType = PaymentType.BANK_TRANSFER): Reservation =
        runBlocking {
            booking.reserveSlot(
                CreateSlotReservationRequest(
                    serviceId = service.id,
                    start = LocalDateTime(2026, 10, 20, 9, 0),
                    end = LocalDateTime(2026, 10, 20, 11, 0),
                    seatCount = 2,
                    contactName = "Rodič Novák",
                    contactEmail = "rodic@test.cz",
                    contactPhone = "+420777123456",
                    paymentType = paymentType,
                    customValues = emptyMap(),
                ),
                userId = null,
            )
        }.getOrNull() ?: error("Rezervace se nepovedla")

    private fun tokenFor(reservation: Reservation, email: String): String =
        tokenRepo.forReservation(reservation.id).single { it.email == email }.token

    private fun stored(reservation: Reservation): Reservation = runBlocking { reservationRepo.findById(reservation.id)!! }

    private fun respond(token: String, accept: Boolean): ProviderConfirmationView =
        runBlocking { confirmations.respond(token, accept) }.getOrNull() ?: error("Odkaz neplatí")

    // --- Vznik rezervace ---

    @Test
    fun `reservation with babysitters waits for confirmation and parent gets no payment details`() {
        val reservation = reserve()

        assertEquals(ProviderConfirmation.State.PENDING, stored(reservation).providerConfirmation?.state)
        assertEquals(listOf("rodic@test.cz"), mails.awaiting)
        assertTrue(mails.confirmations.isEmpty(), "Obvyklé potvrzení s QR odejde až po potvrzení chůvou")
        assertTrue(mails.lector.reservations.isEmpty(), "Chůvě jde žádost o potvrzení místo lektorského oznámení")
    }

    @Test
    fun `every babysitter gets her own link`() {
        val reservation = reserve()

        assertEquals(setOf("jana.chuva@test.cz", "petra.chuva@test.cz"), mails.requests.map { it.first }.toSet())
        val links = mails.requests.map { it.second }
        assertEquals(2, links.toSet().size)
        assertTrue(links.all { it.startsWith("https://test.example.com/confirm/") })
        assertEquals(2, tokenRepo.forReservation(reservation.id).size)
    }

    @Test
    fun `service without babysitter books right away as before`() {
        val reservation = reserve(withoutBabysitter)

        assertNull(stored(reservation).providerConfirmation)
        assertEquals(listOf("rodic@test.cz"), mails.confirmations)
        assertTrue(mails.awaiting.isEmpty())
        assertTrue(mails.requests.isEmpty())
    }

    // --- Stránka chůvy ---

    @Test
    fun `opening the link only shows the booking and confirms nothing`() {
        val reservation = reserve()

        val view = runBlocking { confirmations.view(tokenFor(reservation, "jana.chuva@test.cz")) }.getOrNull()

        assertNotNull(view)
        assertEquals(ProviderConfirmation.State.PENDING, view.confirmation.state)
        assertEquals("jana.chuva@test.cz", view.recipientEmail)
        assertEquals(PaymentState.AWAITING_TRANSFER, view.paymentState)
        assertEquals(400.0, view.unpaidAmount)
        assertEquals(ProviderConfirmation.State.PENDING, stored(reservation).providerConfirmation?.state)
        assertTrue(mails.confirmations.isEmpty())
    }

    @Test
    fun `unknown link is rejected`() {
        val result = runBlocking { confirmations.view("neexistuje") }
        assertEquals(Either.Left(ReservationError.ConfirmationLinkInvalid), result)
    }

    // --- Potvrzení a odmítnutí ---

    @Test
    fun `confirming sends the parent the usual confirmation and tells the centre`() {
        val reservation = reserve()

        val view = respond(tokenFor(reservation, "jana.chuva@test.cz"), accept = true)

        assertEquals(ProviderConfirmation.State.CONFIRMED, view.confirmation.state)
        val confirmation = stored(reservation).providerConfirmation
        assertEquals(ProviderConfirmation.State.CONFIRMED, confirmation?.state)
        assertEquals("jana.chuva@test.cz", confirmation?.resolvedBy)
        assertEquals(false, confirmation?.resolvedByAdmin)
        assertEquals(listOf("rodic@test.cz"), mails.confirmations)
        assertEquals(listOf("centrum@test.cz" to ProviderConfirmation.State.CONFIRMED), mails.results)
        val history = runBlocking { auditRepo.findForReservations(withBabysitters.id, listOf(reservation.id), null, 0, 100) }
        assertTrue(history.any { it.type == AuditEventType.RESERVATION_PROVIDER_CONFIRMED && it.actorLabel == "jana.chuva@test.cz" })
    }

    @Test
    fun `declining tells only the centre and keeps the place`() {
        val reservation = reserve()

        val view = respond(tokenFor(reservation, "jana.chuva@test.cz"), accept = false)

        assertEquals(ProviderConfirmation.State.DECLINED, view.confirmation.state)
        assertTrue(mails.confirmations.isEmpty(), "Rodič po „Nemůžu“ nic nedostane, řeší to centrum")
        assertEquals(listOf("centrum@test.cz" to ProviderConfirmation.State.DECLINED), mails.results)
        assertEquals(Reservation.Status.PENDING_PAYMENT, stored(reservation).status)
    }

    @Test
    fun `another babysitter can still confirm after a decline`() {
        val reservation = reserve()
        respond(tokenFor(reservation, "jana.chuva@test.cz"), accept = false)

        val view = respond(tokenFor(reservation, "petra.chuva@test.cz"), accept = true)

        assertEquals(ProviderConfirmation.State.CONFIRMED, view.confirmation.state)
        assertEquals("petra.chuva@test.cz", stored(reservation).providerConfirmation?.resolvedBy)
        assertEquals(listOf("rodic@test.cz"), mails.confirmations)
    }

    @Test
    fun `answer after confirmation changes nothing`() {
        val reservation = reserve()
        respond(tokenFor(reservation, "jana.chuva@test.cz"), accept = true)

        val declined = respond(tokenFor(reservation, "petra.chuva@test.cz"), accept = false)
        val again = respond(tokenFor(reservation, "petra.chuva@test.cz"), accept = true)

        assertEquals("jana.chuva@test.cz", declined.confirmation.resolvedBy)
        assertEquals(ProviderConfirmation.State.CONFIRMED, again.confirmation.state)
        assertEquals("jana.chuva@test.cz", stored(reservation).providerConfirmation?.resolvedBy)
        assertEquals(1, mails.confirmations.size)
        assertEquals(1, mails.results.size)
    }

    @Test
    fun `cancelled booking cannot be confirmed`() {
        val reservation = reserve()
        runBlocking { reservationRepo.updateStatus(reservation.id, Reservation.Status.CANCELLED) }

        val view = respond(tokenFor(reservation, "jana.chuva@test.cz"), accept = true)

        assertTrue(view.isCancelled)
        assertEquals(ProviderConfirmation.State.PENDING, stored(reservation).providerConfirmation?.state)
        assertTrue(mails.confirmations.isEmpty())
    }

    @Test
    fun `on-site payment tells the babysitter what to collect`() {
        val reservation = reserve(paymentType = PaymentType.ON_SITE)

        val view = runBlocking { confirmations.view(tokenFor(reservation, "jana.chuva@test.cz")) }.getOrNull()

        assertEquals(PaymentState.ON_SITE, view?.paymentState)
        assertEquals(400.0, view?.unpaidAmount)
    }

    // --- Admin ---

    @Test
    fun `admin confirms for the babysitter even after a decline`() {
        val reservation = reserve()
        respond(tokenFor(reservation, "jana.chuva@test.cz"), accept = false)

        val result = runBlocking { admin().confirmReservation(reservation.id) }

        assertEquals(Either.Right(Unit), result)
        val confirmation = stored(reservation).providerConfirmation
        assertEquals(ProviderConfirmation.State.CONFIRMED, confirmation?.state)
        assertEquals("admin@test.cz", confirmation?.resolvedBy)
        assertEquals(true, confirmation?.resolvedByAdmin)
        assertEquals(listOf("rodic@test.cz"), mails.confirmations)
    }

    @Test
    fun `admin cannot confirm what does not wait`() {
        val confirmed = reserve()
        respond(tokenFor(confirmed, "jana.chuva@test.cz"), accept = true)
        val immediate = reserve(withoutBabysitter)

        assertEquals(Either.Left(SlotAdminError.ReservationNotAwaitingConfirmation), runBlocking { admin().confirmReservation(confirmed.id) })
        assertEquals(Either.Left(SlotAdminError.ReservationNotAwaitingConfirmation), runBlocking { admin().confirmReservation(immediate.id) })
        assertEquals(Either.Left(SlotAdminError.ReservationNotFound), runBlocking { admin().confirmReservation(Uuid.random()) })
    }

    @Test
    fun `day overview shows the confirmation state`() {
        val reservation = reserve()
        respond(tokenFor(reservation, "jana.chuva@test.cz"), accept = false)

        val row = runBlocking { admin().getDayOverview(withBabysitters.id, LocalDate(2026, 10, 20)) }
            .getOrNull()!!.reservations.single()

        assertEquals(ProviderConfirmation.State.DECLINED, row.providerConfirmation?.state)
    }

    @Test
    fun `new service notifies its creator unless told otherwise`() {
        val draft = withBabysitters.copy(notifyEmails = emptyList())

        val defaultId = runBlocking { admin("zakladatelka@test.cz").createService(draft) }.getOrNull()!!
        val explicitId = runBlocking { admin("zakladatelka@test.cz").createService(draft.copy(notifyEmails = listOf("jina@test.cz"))) }.getOrNull()!!

        assertEquals(listOf("zakladatelka@test.cz"), runBlocking { serviceRepo.get(defaultId) }?.notifyEmails)
        assertEquals(listOf("jina@test.cz"), runBlocking { serviceRepo.get(explicitId) }?.notifyEmails)
    }

    // --- Pomocníci ---

    private object StubQrCode : QrCodeGeneratorService {
        override val accountNumber = "123456789/0100"
        override fun generateQrPng(reservation: Reservation, target: ReservationTarget?) = ByteArray(0)
    }

    /** Zachytí maily, o které v testu jde; ostatní nechá na konzoli. */
    private class CapturingMails(
        private val console: ConsoleEmailService = ConsoleEmailService(),
    ) : EmailService by console, ProviderConfirmationEmailService {
        val confirmations = mutableListOf<String>()
        val awaiting = mutableListOf<String>()
        val requests = mutableListOf<Pair<String, String>>()
        val results = mutableListOf<Pair<String, ProviderConfirmation.State>>()
        val lector = CapturingLector(console)

        override suspend fun sendReservationConfirmation(
            toEmail: String, reservation: Reservation, target: ReservationTarget, bankAccount: String,
            qrCodeImage: ByteArray?, icalBytes: ByteArray,
        ): Either<EmailError.SendReservationConfirmation, Unit> {
            confirmations += toEmail
            return Either.Right(Unit)
        }

        override suspend fun sendAwaitingProviderConfirmation(reservation: Reservation, target: ReservationTarget): Either<EmailError.SendProviderConfirmation, Unit> {
            awaiting += reservation.contactEmail
            return Either.Right(Unit)
        }

        override suspend fun sendProviderConfirmationRequest(toEmail: String, reservation: Reservation, target: ReservationTarget, confirmUrl: String): Either<EmailError.SendProviderConfirmation, Unit> {
            requests += toEmail to confirmUrl
            return Either.Right(Unit)
        }

        override suspend fun sendProviderConfirmationResult(toEmail: String, reservation: Reservation, target: ReservationTarget, confirmation: ProviderConfirmation): Either<EmailError.SendProviderConfirmation, Unit> {
            results += toEmail to confirmation.state
            return Either.Right(Unit)
        }
    }

    private class CapturingLector(
        console: ConsoleEmailService,
    ) : cz.svitaninymburk.projects.reservations.service.LectorEmailService by console {
        val reservations = mutableListOf<String>()

        override suspend fun sendLectorReservationNotification(
            lectorEmail: String, contactName: String, contactEmail: String, contactPhone: String?, seatCount: Int,
            eventTitle: String, target: cz.svitaninymburk.projects.reservations.i18n.LectorTarget, occupiedSpots: Int,
            capacity: Int, locale: String, link: cz.svitaninymburk.projects.reservations.service.LecturerLink?,
        ): Either<EmailError.SendLectorReservation, Unit> {
            reservations += lectorEmail
            return Either.Right(Unit)
        }
    }
}
