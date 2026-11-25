package cz.svitaninymburk.projects.reservations.service

import arrow.core.getOrElse
import cz.svitaninymburk.projects.reservations.audit.AuditEventType
import cz.svitaninymburk.projects.reservations.error.LecturerError
import cz.svitaninymburk.projects.reservations.event.EventDefinition
import cz.svitaninymburk.projects.reservations.event.EventInstance
import cz.svitaninymburk.projects.reservations.event.EventSeries
import cz.svitaninymburk.projects.reservations.lecturer.LecturerEventKind
import cz.svitaninymburk.projects.reservations.repository.audit.AuditRepository
import cz.svitaninymburk.projects.reservations.repository.audit.InMemoryAuditRepository
import cz.svitaninymburk.projects.reservations.repository.audit.NewAuditEvent
import cz.svitaninymburk.projects.reservations.repository.event.InMemoryEventDefinitionRepository
import cz.svitaninymburk.projects.reservations.repository.event.InMemoryEventInstanceRepository
import cz.svitaninymburk.projects.reservations.repository.event.InMemoryEventSeriesRepository
import cz.svitaninymburk.projects.reservations.repository.lecturer.InMemoryLecturerRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.InMemoryReservationRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.InMemorySeriesLessonOptOutRepository
import cz.svitaninymburk.projects.reservations.repository.user.InMemoryUserRepository
import cz.svitaninymburk.projects.reservations.reservation.PaymentType
import cz.svitaninymburk.projects.reservations.reservation.Reference
import cz.svitaninymburk.projects.reservations.reservation.Reservation
import cz.svitaninymburk.projects.reservations.reservation.SeriesLessonOptOut
import cz.svitaninymburk.projects.reservations.user.User
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlin.uuid.Uuid

/**
 * Lektorský přístup. Hlavní otázka je autorizace: lektor vidí jen to, kde je jeho
 * ověřená adresa v `ownerEmails` (lekce ∪ kurz ∪ definice), jen zveřejněné, a přijde
 * o přístup hned, jak mu admin adresu z akce odebere.
 */
class LecturerAccessSpec {

    private val lecturerId = Uuid.parse("00000000-0000-0000-0000-00000000c001")
    private val otherUserId = Uuid.parse("00000000-0000-0000-0000-00000000c002")
    private val lecturerEmail = "jana@lektori.cz"

    private val definitions = InMemoryEventDefinitionRepository()
    private val series = InMemoryEventSeriesRepository()
    private val instances = InMemoryEventInstanceRepository()
    private val reservations = InMemoryReservationRepository()
    private val optOuts = InMemorySeriesLessonOptOutRepository()
    private val lecturers = InMemoryLecturerRepository()
    private val users = InMemoryUserRepository()
    private val recordedAudit = mutableListOf<NewAuditEvent>()
    private val auditLog = object : AuditRepository by InMemoryAuditRepository() {
        override suspend fun record(event: NewAuditEvent) {
            recordedAudit += event
        }
    }

    private val access = LecturerAccess(
        eventDefinitionRepository = definitions,
        eventSeriesRepository = series,
        eventInstanceRepository = instances,
        reservationRepository = reservations,
        seriesLessonOptOutRepository = optOuts,
        lecturerRepository = lecturers,
        userRepository = users,
        audit = AuditService(auditLog),
    )

    private val now: Instant = Clock.System.now()
    private val today = LocalDateTime(2026, 11, 25, 12, 0)

    init {
        runBlocking {
            users.create(emailUser(lecturerId, "ucet-lektorky@seznam.cz"))
            users.create(emailUser(otherUserId, "nekdo@jiny.cz"))
        }
    }

    // --- fixtures ---

    private fun emailUser(id: Uuid, email: String) = User.Email(
        id = id, email = email, name = "Jana", surname = "Lektorka", role = User.Role.USER, passwordHash = "x",
    )

    private suspend fun definition(ownerEmails: List<String> = emptyList()): EventDefinition =
        definitions.create(
            EventDefinition(
                id = Uuid.random(), title = "Cvičení", description = "", defaultPrice = 100.0,
                defaultCapacity = 10, defaultDuration = 1.hours, ownerEmails = ownerEmails,
            )
        )

    private suspend fun event(
        definitionId: Uuid,
        start: LocalDateTime = LocalDateTime(2026, 12, 1, 10, 0),
        ownerEmails: List<String> = emptyList(),
        seriesId: Uuid? = null,
        published: Boolean = true,
        title: String = "Akce",
    ): EventInstance = instances.create(
        EventInstance(
            id = Uuid.random(), definitionId = definitionId, seriesId = seriesId, title = title, description = "",
            startDateTime = start, endDateTime = LocalDateTime(start.date, LocalTime(start.hour + 1, 0)),
            price = 100.0, capacity = 10, isPublished = published, ownerEmails = ownerEmails,
        )
    )

    private suspend fun course(
        definitionId: Uuid,
        ownerEmails: List<String> = emptyList(),
        published: Boolean = true,
        lessonStarts: List<LocalDateTime> = listOf(LocalDateTime(2026, 12, 2, 9, 0), LocalDateTime(2026, 12, 9, 9, 0)),
    ): Pair<EventSeries, List<EventInstance>> {
        val s = series.create(
            EventSeries(
                id = Uuid.random(), definitionId = definitionId, title = "Kurz", description = "", price = 1000.0,
                capacity = 8, isPublished = published, startDate = lessonStarts.first().date,
                endDate = lessonStarts.last().date, lessonCount = lessonStarts.size, ownerEmails = ownerEmails,
            )
        )
        val lessons = lessonStarts.map { event(definitionId, it, seriesId = s.id, published = published, title = "Kurz") }
        return s to lessons
    }

    private suspend fun reservation(
        reference: Reference,
        status: Reservation.Status = Reservation.Status.CONFIRMED,
        name: String = "Petr Rodič",
    ): Reservation = reservations.save(
        Reservation(
            id = Uuid.random(), reference = reference, contactName = name, contactEmail = "petr@rodic.cz",
            contactPhone = "+420777000111", seatCount = 1, totalPrice = 100.0, status = status,
            createdAt = now, customValues = emptyMap(), paymentType = PaymentType.BANK_TRANSFER,
        )
    )

    private suspend fun linkLecturer() {
        lecturers.link(lecturerId, lecturerEmail, now)
    }

    private suspend fun myEvents(includePast: Boolean = false) = access.myEvents(lecturerId, includePast, today)

    // --- kdo je lektor ---

    @Test
    fun accountWithoutLinkedAddressIsNotLecturerAndSeesNothing() = runBlocking {
        val def = definition()
        event(def.id, ownerEmails = listOf(lecturerEmail))

        assertFalse(access.isLecturer(lecturerId))
        assertEquals(emptyList(), myEvents())
    }

    // --- co vidí ---

    @Test
    fun lecturerSeesEventsWhereAddressIsOnInstanceSeriesOrDefinition() = runBlocking {
        linkLecturer()
        val plain = definition()
        val onInstance = event(plain.id, ownerEmails = listOf(lecturerEmail), title = "Na akci")
        val (onSeries, _) = course(plain.id, ownerEmails = listOf(lecturerEmail))
        val ownedDefinition = definition(ownerEmails = listOf(lecturerEmail))
        val viaDefinition = event(ownedDefinition.id, title = "Přes definici")
        val (courseViaDefinition, _) = course(ownedDefinition.id)
        event(plain.id, title = "Cizí")

        val ids = myEvents().map { it.id }.toSet()

        assertEquals(setOf(onInstance.id, onSeries.id, viaDefinition.id, courseViaDefinition.id), ids)
    }

    @Test
    fun ownerEmailMatchIgnoresCaseAndSurroundingSpaces() = runBlocking {
        linkLecturer()
        val def = definition()
        val e = event(def.id, ownerEmails = listOf(" Jana@Lektori.CZ"))

        assertEquals(listOf(e.id), myEvents().map { it.id })
    }

    @Test
    fun unpublishedEventsAndCoursesStayHidden() = runBlocking {
        linkLecturer()
        val def = definition(ownerEmails = listOf(lecturerEmail))
        val draft = event(def.id, published = false)
        val (draftCourse, _) = course(def.id, published = false)

        assertEquals(emptyList(), myEvents())
        assertEquals(LecturerError.EventNotFound, access.lessonDetail(lecturerId, draft.id).leftOrNull())
        assertEquals(LecturerError.EventNotFound, access.courseDetail(lecturerId, draftCourse.id).leftOrNull())
    }

    @Test
    fun courseIsOneRowAndLessonOnlyOwnerSeesJustTheLesson() = runBlocking {
        linkLecturer()
        val def = definition()
        val (ownedCourse, _) = course(def.id, ownerEmails = listOf(lecturerEmail))
        val (otherCourse, otherLessons) = course(def.id)
        val substitute = instances.update(otherLessons[1].copy(ownerEmails = listOf(lecturerEmail)))

        val items = myEvents()

        assertEquals(
            listOf(ownedCourse.id to LecturerEventKind.COURSE, substitute.id to LecturerEventKind.LESSON),
            items.map { it.id to it.kind },
        )
        assertEquals(otherCourse.id, items.last().seriesId)
        // Zástup na jednu lekci kurz celý neotevře.
        assertEquals(LecturerError.EventNotFound, access.courseDetail(lecturerId, otherCourse.id).leftOrNull())
        val detail = access.lessonDetail(lecturerId, substitute.id).getOrElse { error("$it") }
        assertFalse(detail.canOpenSeries)
    }

    @Test
    fun upcomingSortedFromNearestAndPastOnlyOnRequest() = runBlocking {
        linkLecturer()
        val def = definition(ownerEmails = listOf(lecturerEmail))
        val later = event(def.id, LocalDateTime(2026, 12, 20, 10, 0))
        val sooner = event(def.id, LocalDateTime(2026, 11, 30, 10, 0))
        val past = event(def.id, LocalDateTime(2026, 11, 1, 10, 0))
        val olderPast = event(def.id, LocalDateTime(2026, 10, 1, 10, 0))
        // Kurz se řadí podle nejbližší lekce, ne podle prvního termínu.
        val (runningCourse, _) = course(
            def.id,
            lessonStarts = listOf(LocalDateTime(2026, 11, 18, 9, 0), LocalDateTime(2026, 12, 5, 9, 0)),
        )

        assertEquals(listOf(sooner.id, runningCourse.id, later.id), myEvents().map { it.id })
        assertEquals(
            listOf(sooner.id, runningCourse.id, later.id, past.id, olderPast.id),
            myEvents(includePast = true).map { it.id },
        )
        assertTrue(myEvents(includePast = true).last().isPast)
    }

    // --- odebrání adresy ---

    @Test
    fun removingAddressFromEventRevokesAccessImmediately() = runBlocking {
        linkLecturer()
        val def = definition()
        val e = event(def.id, ownerEmails = listOf(lecturerEmail))
        assertTrue(access.lessonDetail(lecturerId, e.id).isRight())

        instances.update(e.copy(ownerEmails = listOf("nekdo@jiny.cz")))

        assertEquals(emptyList(), myEvents())
        assertEquals(LecturerError.EventNotFound, access.lessonDetail(lecturerId, e.id).leftOrNull())
    }

    @Test
    fun otherAccountCannotOpenLecturersEvent() = runBlocking {
        linkLecturer()
        val def = definition()
        val e = event(def.id, ownerEmails = listOf(lecturerEmail))

        assertEquals(LecturerError.EventNotFound, access.lessonDetail(otherUserId, e.id).leftOrNull())
        assertEquals(LecturerError.EventNotFound, access.lessonDetail(lecturerId, Uuid.random()).leftOrNull())
    }

    // --- detaily ---

    @Test
    fun lessonDetailListsDirectThenCourseParticipantsWithOptOutsAndWaitlist() = runBlocking {
        linkLecturer()
        val def = definition()
        val (s, lessons) = course(def.id, ownerEmails = listOf(lecturerEmail))
        val lesson = lessons.first()
        reservation(Reference.Instance(lesson.id), name = "Jednorázová")
        reservation(Reference.Series(s.id), name = "Kurzistka")
        val excused = reservation(Reference.Series(s.id), name = "Omluvená")
        optOuts.save(SeriesLessonOptOut(Uuid.random(), excused.id, lesson.id, now, isLateCancellation = false))
        reservation(Reference.Instance(lesson.id), status = Reservation.Status.WAITLISTED, name = "Čekající")
        reservation(Reference.Instance(lesson.id), status = Reservation.Status.CANCELLED, name = "Zrušená")

        val detail = access.lessonDetail(lecturerId, lesson.id).getOrElse { error("$it") }

        assertEquals(listOf("Jednorázová" to false, "Kurzistka" to true), detail.participants.map { it.contactName to it.fromSeries })
        assertEquals(listOf("Omluvená"), detail.optedOut.map { it.contactName })
        assertEquals(listOf("Čekající"), detail.waitlist.map { it.contactName })
        assertEquals(Reservation.Status.CONFIRMED, detail.participants.first().status)
        assertEquals("+420777000111", detail.participants.first().contactPhone)
        assertTrue(detail.canOpenSeries)
    }

    @Test
    fun courseDetailHasLessonsAndParticipants() = runBlocking {
        linkLecturer()
        val def = definition(ownerEmails = listOf(lecturerEmail))
        val (s, lessons) = course(def.id)
        val enrolled = reservation(Reference.Series(s.id), name = "Kurzistka")
        optOuts.save(SeriesLessonOptOut(Uuid.random(), enrolled.id, lessons[1].id, now, isLateCancellation = false))
        reservation(Reference.Series(s.id), status = Reservation.Status.WAITLISTED, name = "Čekající")

        val detail = access.courseDetail(lecturerId, s.id).getOrElse { error("$it") }

        assertEquals(lessons.map { it.id }, detail.lessons.map { it.id })
        assertEquals(listOf(0, 1), detail.lessons.map { it.optedOutCount })
        assertEquals(listOf("Kurzistka"), detail.participants.map { it.contactName })
        assertEquals(listOf("Čekající"), detail.waitlist.map { it.contactName })
    }

    // --- připojení adresy ---

    @Test
    fun inviteLinkAttachesAddressToAnyAccountAndIsAudited() = runBlocking {
        val token = access.inviteTokenFor(" Jana@Lektori.cz ", now)

        val result = access.linkWithToken(lecturerId, token, now + 1.hours).getOrElse { error("$it") }

        assertEquals(lecturerEmail, result.email)
        assertFalse(result.alreadyLinked)
        assertTrue(access.isLecturer(lecturerId))
        assertEquals(setOf(lecturerEmail), lecturers.linkedEmails(lecturerId))
        assertEquals(1, recordedAudit.count { it.type == AuditEventType.LECTURER_LINKED })
    }

    @Test
    fun reopeningLinkIsSuccessEvenAfterExpiry() = runBlocking {
        val token = access.inviteTokenFor(lecturerEmail, now)
        access.linkWithToken(lecturerId, token, now)

        val again = access.linkWithToken(lecturerId, token, now + 40.days).getOrElse { error("$it") }

        assertTrue(again.alreadyLinked)
        assertEquals(1, recordedAudit.count { it.type == AuditEventType.LECTURER_LINKED })
    }

    @Test
    fun expiredOrUnknownLinkIsRejected() = runBlocking {
        val token = access.inviteTokenFor(lecturerEmail, now)

        assertEquals(LecturerError.LinkExpired, access.linkWithToken(lecturerId, token, now + 31.days).leftOrNull())
        assertEquals(LecturerError.LinkInvalid, access.linkWithToken(lecturerId, "nesmysl", now).leftOrNull())
        assertFalse(access.isLecturer(lecturerId))
    }

    @Test
    fun activeInviteIsReusedAndExpiredOneReplaced() = runBlocking {
        val first = access.inviteTokenFor(lecturerEmail, now)

        assertEquals(first, access.inviteTokenFor("JANA@lektori.cz", now + 10.days))
        val renewed = access.inviteTokenFor(lecturerEmail, now + 31.days)
        assertTrue(renewed != first)
        assertEquals(null, lecturers.findToken(first))
    }

    @Test
    fun googleVerifiedAddressLinksOnlyWhenItIsAnOwnerSomewhere() = runBlocking {
        access.linkVerifiedEmail(lecturerId, lecturerEmail, now, "google")
        assertFalse(access.isLecturer(lecturerId), "adresa nikde uvedená nedělá z účtu lektora")

        val def = definition()
        event(def.id, ownerEmails = listOf("Jana@lektori.cz"))
        access.linkVerifiedEmail(lecturerId, lecturerEmail, now, "google")

        assertTrue(access.isLecturer(lecturerId))
    }
}
