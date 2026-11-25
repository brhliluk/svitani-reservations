package cz.svitaninymburk.projects.reservations.service

import cz.svitaninymburk.projects.reservations.CapturingLectorEmailService
import cz.svitaninymburk.projects.reservations.event.CreateEventAndInstancesRequest
import cz.svitaninymburk.projects.reservations.event.CreateEventSeriesRequest
import cz.svitaninymburk.projects.reservations.event.EventDefinition
import cz.svitaninymburk.projects.reservations.event.EventSeries
import cz.svitaninymburk.projects.reservations.event.LessonConfig
import cz.svitaninymburk.projects.reservations.event.UpdateEventInstanceRequest
import cz.svitaninymburk.projects.reservations.event.UpdateEventSeriesRequest
import cz.svitaninymburk.projects.reservations.i18n.CsEmailStrings
import cz.svitaninymburk.projects.reservations.repository.audit.InMemoryAuditRepository
import cz.svitaninymburk.projects.reservations.repository.event.InMemoryEventDefinitionRepository
import cz.svitaninymburk.projects.reservations.repository.event.InMemoryEventInstanceRepository
import cz.svitaninymburk.projects.reservations.repository.event.InMemoryEventSeriesRepository
import cz.svitaninymburk.projects.reservations.repository.lecturer.InMemoryLecturerRepository
import cz.svitaninymburk.projects.reservations.repository.payment.InMemoryPaymentEventRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.InMemoryReservationRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.InMemorySeriesLessonOptOutRepository
import cz.svitaninymburk.projects.reservations.repository.user.InMemoryUserRepository
import cz.svitaninymburk.projects.reservations.repository.wallet.InMemoryWalletRepository
import cz.svitaninymburk.projects.reservations.reservation.ReservationTarget
import cz.svitaninymburk.projects.reservations.settings.AppSettings
import cz.svitaninymburk.projects.reservations.settings.AppSettingsProvider
import cz.svitaninymburk.projects.reservations.testWaitlistPromoter
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.uuid.Uuid

/**
 * Lektorské maily mimo rezervace přes skutečné admin operace: přiřazení chodí až
 * se zveřejněním a jen nově přidaným adresám, přesun a zrušení jen u zveřejněného.
 */
class LecturerNotifierSpec {

    private val base = "https://test.example.com"
    private val courseLektor = "jana@lektori.cz"
    private val definitionLektor = "vedouci@lektori.cz"

    private val definitions = InMemoryEventDefinitionRepository()
    private val seriesRepo = InMemoryEventSeriesRepository()
    private val instances = InMemoryEventInstanceRepository()
    private val reservations = InMemoryReservationRepository()
    private val optOuts = InMemorySeriesLessonOptOutRepository()
    private val lecturers = InMemoryLecturerRepository()
    private val mails = CapturingLectorEmailService()

    private val access = LecturerAccess(
        eventDefinitionRepository = definitions,
        eventSeriesRepository = seriesRepo,
        eventInstanceRepository = instances,
        reservationRepository = reservations,
        seriesLessonOptOutRepository = optOuts,
        lecturerRepository = lecturers,
        userRepository = InMemoryUserRepository(),
        audit = AuditService(InMemoryAuditRepository()),
    )

    private val notifier = LecturerNotifier(
        eventDefinitionRepository = definitions,
        eventSeriesRepository = seriesRepo,
        eventInstanceRepository = instances,
        lecturerAccess = access,
        lecturerRepository = lecturers,
        lectorEmailService = mails,
        appBaseUrl = base,
    )

    private val admin = AdminDashboardService(
        eventDefinitionRepository = definitions,
        eventSeriesRepository = seriesRepo,
        eventInstanceRepository = instances,
        reservationRepository = reservations,
        userRepository = InMemoryUserRepository(),
        emailService = ConsoleEmailService(),
        paymentEventRepository = InMemoryPaymentEventRepository(),
        walletService = WalletService(InMemoryWalletRepository()),
        refundService = RefundService(
            walletService = WalletService(InMemoryWalletRepository()),
            walletEmailService = ConsoleEmailService(),
            appSettingsProvider = AppSettingsProvider.forTest(
                AppSettings(bankAccountNumber = "", fioToken = "", senderEmail = "", gmailAppPassword = "", senderDisplayName = ""),
            ),
        ),
        seriesLessonOptOutRepository = optOuts,
        seriesScheduleRefresher = SeriesScheduleRefresher(instances, seriesRepo),
        waitlistPromoter = testWaitlistPromoter(instances, seriesRepo, reservations),
        lecturerNotifier = notifier,
    )

    // Admin operace berou skutečný čas, takže termíny jsou daleko v budoucnu.
    private val firstLesson = LocalDateTime(2030, 3, 4, 17, 0)
    private val secondLesson = LocalDateTime(2030, 3, 11, 17, 0)

    private suspend fun definition(ownerEmails: List<String> = emptyList()) = definitions.create(
        EventDefinition(
            id = Uuid.random(), title = "Keramika", description = "", defaultPrice = 100.0,
            defaultCapacity = 8, defaultDuration = 1.hours, ownerEmails = ownerEmails,
        )
    )

    private suspend fun draftCourse(definitionId: Uuid, ownerEmails: List<String>): EventSeries {
        val id = admin.createEventSeries(
            CreateEventSeriesRequest(
                definitionId = definitionId, title = "Keramika pro děti", description = "", price = 1000.0, capacity = 8,
                startDate = firstLesson.date, endDate = secondLesson.date, lessonCount = 2, ownerEmails = ownerEmails,
                customLessons = listOf(
                    LessonConfig(firstLesson, LocalDateTime(firstLesson.date, kotlinx.datetime.LocalTime(18, 0))),
                    LessonConfig(secondLesson, LocalDateTime(secondLesson.date, kotlinx.datetime.LocalTime(18, 0))),
                ),
                isPublished = false,
            )
        ).getOrNull()!!
        return seriesRepo.get(id)!!
    }

    private fun seriesUpdate(series: EventSeries, ownerEmails: List<String>) = UpdateEventSeriesRequest(
        title = series.title, description = series.description, price = series.price, capacity = series.capacity,
        waitlistCapacity = series.waitlistCapacity, allowedPaymentTypes = series.allowedPaymentTypes,
        customFields = series.customFields, ownerEmails = ownerEmails,
    )

    private fun assigned() = mails.notices.filter { it.kind == "assigned" }

    @Test
    fun draftSendsNothingPublishingMailsCourseAndDefinitionLecturersOnce() = runBlocking {
        val def = definition(listOf(definitionLektor))
        val course = draftCourse(def.id, listOf(courseLektor))
        assertTrue(mails.notices.isEmpty(), "koncept nikomu nic neposílá")

        admin.setSeriesPublished(course.id, true)
        assertEquals(setOf(courseLektor, definitionLektor), assigned().map { it.email }.toSet())
        assertEquals(2, assigned().size, "kurz = jeden mail za celý kurz, ne za každou lekci")
        assertTrue(assigned().all { it.link.url.startsWith("$base/lektor/kurz/${course.id}?pozvanka=") && it.link.isInvite })

        admin.setSeriesPublished(course.id, true)
        assertEquals(2, assigned().size, "opakované zveřejnění nic dalšího neposílá")
    }

    @Test
    fun addressAddedToPublishedCourseGetsMailOthersDoNot() = runBlocking {
        val def = definition()
        val course = draftCourse(def.id, listOf(courseLektor))
        admin.setSeriesPublished(course.id, true)
        mails.notices.clear()

        admin.updateEventSeries(course.id, seriesUpdate(course, listOf(courseLektor, "Novy@Lektori.cz")))

        assertEquals(listOf("novy@lektori.cz"), assigned().map { it.email })
    }

    @Test
    fun linkedAddressGetsPlainLinkAndInviteIsReused() = runBlocking {
        lecturers.link(Uuid.random(), courseLektor, Clock.System.now())
        val linked = notifier.courseLink(courseLektor, Uuid.random())
        assertFalse(linked.isInvite)
        assertFalse("pozvanka" in linked.url)

        val first = notifier.lessonLink(definitionLektor, Uuid.random())
        val second = notifier.lessonLink(definitionLektor, Uuid.random())
        assertTrue(first.isInvite)
        assertEquals(first.url.substringAfter("pozvanka="), second.url.substringAfter("pozvanka="), "do všech mailů jde tatáž pozvánka")
    }

    @Test
    fun lessonOnlyLecturerGetsLessonMailWithLessonLink() = runBlocking {
        val def = definition()
        val course = draftCourse(def.id, listOf(courseLektor))
        val lesson = instances.findBySeries(course.id).minBy { it.startDateTime }
        instances.update(lesson.copy(ownerEmails = listOf(courseLektor, "zaskok@lektori.cz")))

        admin.setSeriesPublished(course.id, true)

        val substitute = assigned().single { it.email == "zaskok@lektori.cz" }
        assertTrue(substitute.link.url.startsWith("$base/lektor/lekce/${lesson.id}?pozvanka="))
    }

    @Test
    fun pastEventIsNotAnnounced() = runBlocking {
        admin.createEventAndInstances(
            CreateEventAndInstancesRequest(
                title = "Dávno", description = "", defaultPrice = 0.0, defaultCapacity = 5, defaultDuration = 1.hours,
                ownerEmails = listOf(courseLektor), dateTimes = listOf(LocalDateTime(2020, 1, 1, 10, 0)), isPublished = true,
            )
        )
        admin.createEventAndInstances(
            CreateEventAndInstancesRequest(
                title = "Brzy", description = "", defaultPrice = 0.0, defaultCapacity = 5, defaultDuration = 1.hours,
                ownerEmails = listOf(courseLektor), dateTimes = listOf(firstLesson), isPublished = true,
            )
        )
        assertEquals(listOf("Brzy"), assigned().map { it.title })
    }

    @Test
    fun movingPublishedLessonMailsItsLecturersDraftDoesNot() = runBlocking {
        val def = definition()
        val course = draftCourse(def.id, listOf(courseLektor))
        val lesson = instances.findBySeries(course.id).minBy { it.startDateTime }
        fun moveTo(start: LocalDateTime) = UpdateEventInstanceRequest(
            title = lesson.title, description = lesson.description, startDateTime = start,
            endDateTime = LocalDateTime(start.date, kotlinx.datetime.LocalTime(start.hour + 1, 0)),
            price = lesson.price, capacity = lesson.capacity, allowedPaymentTypes = lesson.allowedPaymentTypes,
            customFields = lesson.customFields, ownerEmails = lesson.ownerEmails,
        )

        admin.updateEventInstance(lesson.id, moveTo(LocalDateTime(2030, 3, 5, 17, 0)))
        assertTrue(mails.notices.none { it.kind == "rescheduled" }, "koncept lektor nevidí, přesun mu nepíšeme")

        admin.setSeriesPublished(course.id, true)
        admin.updateEventInstance(lesson.id, moveTo(LocalDateTime(2030, 3, 6, 17, 0)))
        val moved = mails.notices.single { it.kind == "rescheduled" }
        assertEquals(courseLektor, moved.email)
        assertTrue(moved.link.url.startsWith("$base/lektor/lekce/${lesson.id}"))
    }

    @Test
    fun cancellingLessonAndCourseMailsLecturers() = runBlocking {
        val def = definition()
        val course = draftCourse(def.id, listOf(courseLektor))
        val (first, second) = instances.findBySeries(course.id).sortedBy { it.startDateTime }
        instances.update(second.copy(ownerEmails = listOf(courseLektor, "zaskok@lektori.cz")))
        admin.setSeriesPublished(course.id, true)
        mails.notices.clear()

        admin.cancelSeriesLesson(first.id, emptySet())
        assertEquals(listOf("lessonCancelled" to courseLektor), mails.notices.map { it.kind to it.email })
        mails.notices.clear()

        admin.cancelEventSeries(course.id, refund = false)
        assertEquals(
            setOf("courseCancelled" to courseLektor, "lessonCancelled" to "zaskok@lektori.cz"),
            mails.notices.map { it.kind to it.email }.toSet(),
        )
        assertTrue(mails.notices.single { it.kind == "courseCancelled" }.link.url.startsWith("$base/lektor/kurz/${course.id}"))
    }

    @Test
    fun reservationMailLinksPointToLessonOrCourse() = runBlocking {
        val def = definition()
        val course = draftCourse(def.id, listOf(courseLektor))
        val lesson = instances.findBySeries(course.id).first()
        assertTrue(notifier.linkFor(courseLektor, ReservationTarget.Series(course))!!.url.startsWith("$base/lektor/kurz/${course.id}"))
        assertTrue(notifier.linkFor(courseLektor, ReservationTarget.Instance(lesson))!!.url.startsWith("$base/lektor/lekce/${lesson.id}"))
    }

    @Test
    fun mailTextExplainsInviteOnlyWhenLinkCarriesIt() {
        val withInvite = lecturerMailText("Tělo", CsEmailStrings, LecturerLink("$base/lektor/kurz/1?pozvanka=t", isInvite = true))
        val plain = lecturerMailText("Tělo", CsEmailStrings, LecturerLink("$base/lektor/kurz/1", isInvite = false))
        assertTrue(withInvite.contains("?pozvanka=t") && withInvite.contains(CsEmailStrings.lectorInviteNote))
        assertTrue(plain.endsWith("Detail a seznam účastníků: $base/lektor/kurz/1"))
        assertEquals("Tělo", lecturerMailText("Tělo", CsEmailStrings, null))
    }

    @Test
    fun assignmentMailWordsCourseAndLessonInCzech() {
        val course = CsEmailStrings.lectorAssignedBody(
            cz.svitaninymburk.projects.reservations.i18n.LectorAssignment.Course("Keramika", LocalDate(2030, 3, 4), LocalDate(2030, 3, 11), 2),
        )
        assertTrue(course.contains("lektor kurzu Keramika") && course.contains("2 lekce"), course)
        val lesson = CsEmailStrings.lectorAssignedBody(
            cz.svitaninymburk.projects.reservations.i18n.LectorAssignment.Occasion("Keramika", firstLesson, LocalDateTime(2030, 3, 4, 18, 0), "Keramika pro děti"),
        )
        assertTrue(lesson.contains("lekce kurzu Keramika pro děti") && lesson.contains("4.3.2030 17:00–18:00"), lesson)
    }
}
