package cz.svitaninymburk.projects.reservations.service

import cz.svitaninymburk.projects.reservations.CapturingLectorEmailService
import cz.svitaninymburk.projects.reservations.StubQrCodeGenerator
import cz.svitaninymburk.projects.reservations.event.EventInstance
import cz.svitaninymburk.projects.reservations.event.EventSeries
import cz.svitaninymburk.projects.reservations.i18n.CsEmailStrings
import cz.svitaninymburk.projects.reservations.repository.event.InMemoryEventDefinitionRepository
import cz.svitaninymburk.projects.reservations.repository.event.InMemoryEventInstanceRepository
import cz.svitaninymburk.projects.reservations.repository.event.InMemoryEventSeriesRepository
import cz.svitaninymburk.projects.reservations.repository.event.InMemorySeriesAwareCapacityGuard
import cz.svitaninymburk.projects.reservations.repository.event.InMemorySeriesLessonLoad
import cz.svitaninymburk.projects.reservations.repository.event.SeriesAwareEventInstanceRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.InMemoryReservationRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.InMemorySeriesLessonOptOutRepository
import cz.svitaninymburk.projects.reservations.repository.wallet.InMemoryWalletRepository
import cz.svitaninymburk.projects.reservations.reservation.PaymentType
import cz.svitaninymburk.projects.reservations.reservation.Reference
import cz.svitaninymburk.projects.reservations.reservation.Reservation
import cz.svitaninymburk.projects.reservations.settings.AppSettings
import cz.svitaninymburk.projects.reservations.settings.AppSettingsProvider
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.uuid.Uuid

/**
 * Lektorka z mailu o omluvence potřebuje vědět, kolik lidí na lekci zbývá — stejně
 * jako z mailu o přihlášce či stornu. Počet musí být až po omluvence a musí
 * zahrnovat účastníky kurzu, kteří se do uloženého čítače lekce nezapisují.
 */
class LessonOptOutLectorOccupancySpec {

    private val seriesId = Uuid.parse("00000000-0000-0000-0000-0000000000a1")
    private val lessonId = Uuid.parse("00000000-0000-0000-0000-0000000000c1")

    private val innerInstances = InMemoryEventInstanceRepository()
    private val seriesRepo = InMemoryEventSeriesRepository()
    private val reservationRepo = InMemoryReservationRepository()
    private val optOutRepo = InMemorySeriesLessonOptOutRepository()
    private val load = InMemorySeriesLessonLoad(reservationRepo, optOutRepo)
    private val instanceRepo = SeriesAwareEventInstanceRepository(
        delegate = innerInstances,
        load = load,
        guard = InMemorySeriesAwareCapacityGuard(innerInstances, load),
    )
    private val lectorEmails = CapturingLectorEmailService()

    private val service = ReservationService(
        eventInstanceRepository = instanceRepo,
        eventSeriesRepository = seriesRepo,
        eventDefinitionRepository = InMemoryEventDefinitionRepository(),
        reservationRepository = reservationRepo,
        emailService = ConsoleEmailService(),
        lectorEmailService = lectorEmails,
        qrCodeService = StubQrCodeGenerator(),
        paymentTrigger = PaymentTrigger(),
        appBaseUrl = "https://test.example.com",
        seriesLessonOptOutRepository = optOutRepo,
        walletService = WalletService(InMemoryWalletRepository()),
        walletEmailService = ConsoleEmailService(),
        appSettingsProvider = AppSettingsProvider.forTest(
            AppSettings(
                bankAccountNumber = "", fioToken = "", senderEmail = "",
                gmailAppPassword = "", senderDisplayName = "",
            )
        ),
    )

    private val createdAt = Clock.System.now()

    private suspend fun reserve(id: String, reference: Reference, order: Int) =
        reservationRepo.save(
            Reservation(
                id = Uuid.parse(id),
                reference = reference,
                contactName = "Tester $id",
                contactEmail = "tester$order@example.com",
                seatCount = 1,
                totalPrice = 100.0,
                status = Reservation.Status.CONFIRMED,
                createdAt = createdAt + order.minutes,
                customValues = emptyMap(),
                paymentType = PaymentType.BANK_TRANSFER,
            )
        )

    @Test
    fun `lector opt-out email carries lesson occupancy after the opt-out`() = runBlocking {
        seriesRepo.create(
            EventSeries(
                id = seriesId,
                definitionId = Uuid.random(),
                title = "Hravé cvičení",
                description = "",
                price = 500.0,
                capacity = 10,
                occupiedSpots = 3,
                startDate = LocalDate(2099, 12, 1),
                endDate = LocalDate(2099, 12, 31),
                lessonCount = 1,
                ownerEmails = listOf("lektorka@example.com"),
            )
        )
        // Uložený čítač lekce drží jen jednu přímou rezervaci (drop-in).
        innerInstances.create(
            EventInstance(
                id = lessonId,
                definitionId = Uuid.random(),
                seriesId = seriesId,
                title = "Hravé cvičení",
                description = "",
                startDateTime = LocalDateTime(2099, 12, 1, 10, 0),
                endDateTime = LocalDateTime(2099, 12, 1, 11, 0),
                price = 100.0,
                capacity = 10,
                occupiedSpots = 1,
                isDropIn = true,
            )
        )
        val leaving = reserve("00000000-0000-0000-0000-0000000000d1", Reference.Series(seriesId), 0)
        reserve("00000000-0000-0000-0000-0000000000d2", Reference.Series(seriesId), 1)
        reserve("00000000-0000-0000-0000-0000000000d3", Reference.Series(seriesId), 2)
        reserve("00000000-0000-0000-0000-0000000000d4", Reference.Instance(lessonId), 3)
        assertEquals(4, instanceRepo.get(lessonId)!!.occupiedSpots, "předpoklad: 3 z kurzu + 1 drop-in")

        val result = service.cancelReservation(leaving.id, lessonId)
        assertTrue(result.isRight(), "omluvenka musí projít, dostal: $result")

        assertEquals(listOf("lektorka@example.com"), lectorEmails.sentEmails)
        assertEquals(listOf(3 to 10), lectorEmails.optOutOccupancies, "po omluvence zbývají 2 z kurzu + 1 drop-in")
    }

    @Test
    fun `opt-out email body states the occupancy`() {
        val body = CsEmailStrings.lectorLessonOptOutBody("Jana", "Hravé cvičení", LocalDate(2026, 11, 26), false, 7, 10)
        assertContains(body, "Obsazenost lekce: 7 / 10 míst")
    }
}
