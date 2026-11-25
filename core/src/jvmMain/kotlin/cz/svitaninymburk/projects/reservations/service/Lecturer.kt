package cz.svitaninymburk.projects.reservations.service

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import cz.svitaninymburk.projects.reservations.audit.AuditEventType
import cz.svitaninymburk.projects.reservations.error.LecturerError
import cz.svitaninymburk.projects.reservations.event.EventInstance
import cz.svitaninymburk.projects.reservations.event.EventSeries
import cz.svitaninymburk.projects.reservations.event.normalizeEmail
import cz.svitaninymburk.projects.reservations.lecturer.LecturerCourseDetail
import cz.svitaninymburk.projects.reservations.lecturer.LecturerCourseLesson
import cz.svitaninymburk.projects.reservations.lecturer.LecturerEventKind
import cz.svitaninymburk.projects.reservations.lecturer.LecturerEventListItem
import cz.svitaninymburk.projects.reservations.lecturer.LecturerLessonDetail
import cz.svitaninymburk.projects.reservations.lecturer.LecturerLinkResult
import cz.svitaninymburk.projects.reservations.lecturer.LecturerParticipant
import cz.svitaninymburk.projects.reservations.repository.event.EventDefinitionRepository
import cz.svitaninymburk.projects.reservations.repository.event.EventInstanceRepository
import cz.svitaninymburk.projects.reservations.repository.event.EventSeriesRepository
import cz.svitaninymburk.projects.reservations.repository.lecturer.LecturerInviteToken
import cz.svitaninymburk.projects.reservations.repository.lecturer.LecturerRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.ReservationRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.SeriesLessonOptOutRepository
import cz.svitaninymburk.projects.reservations.repository.user.UserRepository
import cz.svitaninymburk.projects.reservations.reservation.Reference
import cz.svitaninymburk.projects.reservations.reservation.Reservation
import cz.svitaninymburk.projects.reservations.user.User
import cz.svitaninymburk.projects.reservations.util.currentCall
import cz.svitaninymburk.projects.reservations.util.nowInAppTimeZone
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.util.logging.KtorSimpleLogger
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlin.reflect.jvm.jvmName
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlin.uuid.Uuid

/** Jak dlouho platí pozvánka z mailu. Lektor ji může otevřít až s dalším termínem. */
internal val LECTURER_INVITE_VALIDITY = 30.days

/**
 * Lektorský přístup: kdo je lektor, co smí vidět a připojení adresy k účtu.
 *
 * Lektor nemá roli ani vlastní záznam akcí. Je to účet s aspoň jednou ověřenou
 * adresou ([LecturerRepository.linkedEmails]) a vidí to, kde je některá z jeho adres
 * v `ownerEmails` lekce, kurzu nebo definice — stejné sčítání, jakým se adresují
 * lektorské maily. Vyhodnocuje se při každém volání, takže odebrání adresy adminem
 * bere přístup okamžitě.
 *
 * Vidí jen zveřejněné akce: mail o přiřazení chodí až při zveřejnění a koncept
 * se může ještě přepsat.
 *
 * Identita a čas chodí parametrem, ať jde třída testovat rovnou nad in-memory
 * repozitáři (viz [ReservationClaimService]).
 */
class LecturerAccess(
    private val eventDefinitionRepository: EventDefinitionRepository,
    private val eventSeriesRepository: EventSeriesRepository,
    private val eventInstanceRepository: EventInstanceRepository,
    private val reservationRepository: ReservationRepository,
    seriesLessonOptOutRepository: SeriesLessonOptOutRepository,
    private val lecturerRepository: LecturerRepository,
    private val userRepository: UserRepository,
    private val audit: AuditService,
) {
    private val logger = KtorSimpleLogger(this::class.jvmName)
    private val lessonParticipants = LessonParticipants(reservationRepository, seriesLessonOptOutRepository)

    suspend fun isLecturer(userId: Uuid): Boolean = lecturerRepository.linkedEmails(userId).isNotEmpty()

    // --- co lektor smí vidět ---

    /** Id definic, kurzů a akcí, kde je některá z adres lektora ve vlastních `ownerEmails`. */
    private class Scope(
        val definitionIds: Set<Uuid>,
        val seriesIds: Set<Uuid>,
        val instanceIds: Set<Uuid>,
    ) {
        fun canSee(series: EventSeries): Boolean =
            series.isPublished && (series.id in seriesIds || series.definitionId in definitionIds)

        /** [series] = kurz, do kterého lekce patří (u jednorázové akce null). */
        fun canSee(instance: EventInstance, series: EventSeries?): Boolean {
            if (!instance.isPublished) return false
            if (instance.seriesId != null && series?.isPublished != true) return false
            return instance.id in instanceIds ||
                instance.definitionId in definitionIds ||
                (series != null && canSee(series))
        }
    }

    private suspend fun scopeOf(userId: Uuid): Scope {
        val emails = lecturerRepository.linkedEmails(userId)
        if (emails.isEmpty()) return Scope(emptySet(), emptySet(), emptySet())
        return Scope(
            definitionIds = eventDefinitionRepository.findByOwnerEmails(emails).map { it.id }.toSet(),
            seriesIds = eventSeriesRepository.findByOwnerEmails(emails).map { it.id }.toSet(),
            instanceIds = eventInstanceRepository.findByOwnerEmails(emails).map { it.id }.toSet(),
        )
    }

    // --- přehled ---

    /**
     * Kurzy, lekce a jednorázové akce lektora. Nadcházející od nejbližší, za nimi
     * (s [includePast]) proběhlé od nejčerstvější.
     *
     * Kurz, na kterém je lektor uvedený (sám nebo přes definici), je jeden řádek;
     * jednotlivé lekce se vypisují jen tam, kde je lektor uvedený pouze na lekci.
     */
    suspend fun myEvents(userId: Uuid, includePast: Boolean, now: LocalDateTime): List<LecturerEventListItem> {
        val scope = scopeOf(userId)
        if (scope.definitionIds.isEmpty() && scope.seriesIds.isEmpty() && scope.instanceIds.isEmpty()) return emptyList()
        val definitionIds = scope.definitionIds.toList()

        val courses = (eventSeriesRepository.getAll(scope.seriesIds.toList()) +
            eventSeriesRepository.getAllByDefinitionIds(definitionIds))
            .distinctBy { it.id }
            .filter { scope.canSee(it) }
        val courseIds = courses.map { it.id }.toSet()

        val instances = (eventInstanceRepository.getAll(scope.instanceIds.toList()) +
            eventInstanceRepository.getAllByDefinitionIds(definitionIds))
            .distinctBy { it.id }
            // Lekce kurzu, který už je v seznamu celý, by se jen opakovaly.
            .filter { it.seriesId == null || it.seriesId !in courseIds }
        val seriesOfLessons = eventSeriesRepository.getAll(instances.mapNotNull { it.seriesId }.distinct())
            .associateBy { it.id }

        val items = courses.map { courseItem(it, now) } +
            instances
                .filter { scope.canSee(it, it.seriesId?.let(seriesOfLessons::get)) }
                .map { instanceItem(it, now) }

        val (past, upcoming) = items.partition { it.isPast }
        return upcoming.sortedBy { it.startDateTime } +
            if (includePast) past.sortedByDescending { it.startDateTime } else emptyList()
    }

    private suspend fun courseItem(series: EventSeries, now: LocalDateTime): LecturerEventListItem {
        val lessons = publishedLessons(series.id)
        val active = lessons.filterNot { it.isCancelled }
        // Řadí se podle nejbližší lekce, která ještě neskončila; u proběhlého kurzu podle poslední.
        val shown = active.firstOrNull { it.endDateTime >= now } ?: active.lastOrNull() ?: lessons.lastOrNull()
        val start = shown?.startDateTime ?: series.startDate.atTime(series.lessonStartTime ?: LocalTime(0, 0))
        val end = shown?.endDateTime ?: series.endDate.atTime(series.lessonEndTime ?: LocalTime(23, 59))
        val isPast = if (active.isNotEmpty()) active.last().endDateTime < now else end < now
        return LecturerEventListItem(
            id = series.id,
            kind = LecturerEventKind.COURSE,
            title = series.title,
            startDateTime = start,
            endDateTime = end,
            capacity = series.capacity,
            occupiedSpots = series.occupiedSpots,
            waitlistCount = waitlistOf(Reference.Series(series.id)).size,
            isCancelled = series.isCancelled,
            lessonCount = active.size,
            isPast = isPast,
        )
    }

    private suspend fun instanceItem(instance: EventInstance, now: LocalDateTime) = LecturerEventListItem(
        id = instance.id,
        kind = if (instance.seriesId != null) LecturerEventKind.LESSON else LecturerEventKind.EVENT,
        title = instance.title,
        startDateTime = instance.startDateTime,
        endDateTime = instance.endDateTime,
        capacity = instance.capacity,
        occupiedSpots = instance.occupiedSpots,
        waitlistCount = waitlistOf(Reference.Instance(instance.id)).size,
        isCancelled = instance.isCancelled,
        seriesId = instance.seriesId,
        isPast = instance.endDateTime < now,
    )

    // --- detaily ---

    suspend fun lessonDetail(userId: Uuid, id: Uuid): Either<LecturerError.GetDetail, LecturerLessonDetail> = either {
        val instance = ensureNotNull(eventInstanceRepository.get(id)) { LecturerError.EventNotFound }
        val series = instance.seriesId?.let { eventSeriesRepository.get(it) }
        val scope = scopeOf(userId)
        ensure(scope.canSee(instance, series)) { LecturerError.EventNotFound }

        // Stejné složení jako na admin detailu: přímé rezervace, za nimi zapsaní na kurz.
        val direct = lessonParticipants.direct(instance.id).sortedBy { it.createdAt }.map { it.toParticipant() }
        val enrollees = lessonParticipants.courseEnrollees(instance)
        val fromCourse = enrollees.attending.sortedBy { it.createdAt }.map { it.toParticipant(fromSeries = true) }
        val optedOut = enrollees.optedOut.sortedBy { it.createdAt }.map { it.toParticipant(fromSeries = true) }

        LecturerLessonDetail(
            id = instance.id,
            title = instance.title,
            startDateTime = instance.startDateTime,
            endDateTime = instance.endDateTime,
            capacity = instance.capacity,
            occupiedSpots = instance.occupiedSpots,
            waitlistCapacity = instance.waitlistCapacity,
            isCancelled = instance.isCancelled,
            customFields = instance.customFields,
            participants = direct + fromCourse,
            optedOut = optedOut,
            waitlist = waitlistOf(Reference.Instance(instance.id)).map { it.toParticipant() },
            seriesId = series?.id,
            seriesTitle = series?.title,
            canOpenSeries = series != null && scope.canSee(series),
        )
    }

    suspend fun courseDetail(userId: Uuid, id: Uuid): Either<LecturerError.GetDetail, LecturerCourseDetail> = either {
        val series = ensureNotNull(eventSeriesRepository.get(id)) { LecturerError.EventNotFound }
        ensure(scopeOf(userId).canSee(series)) { LecturerError.EventNotFound }

        val lessons = publishedLessons(series.id).map { lesson ->
            LecturerCourseLesson(
                id = lesson.id,
                startDateTime = lesson.startDateTime,
                endDateTime = lesson.endDateTime,
                isCancelled = lesson.isCancelled,
                capacity = lesson.capacity,
                occupiedSpots = lesson.occupiedSpots,
                optedOutCount = lessonParticipants.courseEnrollees(lesson).optedOut.size,
            )
        }
        val reservations = reservationRepository.findByReference(Reference.Series(series.id))

        LecturerCourseDetail(
            id = series.id,
            title = series.title,
            startDate = series.startDate,
            endDate = series.endDate,
            capacity = series.capacity,
            occupiedSpots = series.occupiedSpots,
            waitlistCapacity = series.waitlistCapacity,
            isCancelled = series.isCancelled,
            customFields = series.customFields,
            lessons = lessons,
            participants = reservations.filter { it.holdsSeat }.sortedBy { it.createdAt }.map { it.toParticipant() },
            waitlist = reservations.waitlisted().map { it.toParticipant() },
        )
    }

    private suspend fun publishedLessons(seriesId: Uuid): List<EventInstance> =
        eventInstanceRepository.findBySeries(seriesId)
            .filter { it.isPublished }
            .sortedBy { it.startDateTime }

    private suspend fun waitlistOf(reference: Reference): List<Reservation> =
        reservationRepository.findByReference(reference).waitlisted()

    private fun List<Reservation>.waitlisted(): List<Reservation> =
        filter { it.status == Reservation.Status.WAITLISTED }.sortedBy { it.createdAt }

    // --- připojení adresy ---

    /**
     * Pozvánka pro adresu do mailu lektorovi. Platná pozvánka se použije znovu —
     * na adresu se posílá víc mailů a v každém má být týž funkční odkaz.
     */
    suspend fun inviteTokenFor(email: String, now: Instant): String {
        val normalized = normalizeEmail(email)
        lecturerRepository.findActiveToken(normalized, now)?.let { return it.token }
        lecturerRepository.deleteExpiredTokens(normalized, now)
        val token = LecturerInviteToken(
            token = Uuid.random().toString(),
            email = normalized,
            createdAt = now,
            expiresAt = now + LECTURER_INVITE_VALIDITY,
        )
        lecturerRepository.saveToken(token)
        return token.token
    }

    /**
     * Připojí k účtu adresu z pozvánky. Adresa nemusí být e-mail účtu — průkazem
     * je odkaz doručený do její schránky.
     *
     * Kdo už adresu připojenou má, dostane úspěch i s prošlým odkazem: obnovení
     * stránky nebo starý mail nemá vypadat jako chyba.
     */
    suspend fun linkWithToken(userId: Uuid, token: String, now: Instant): Either<LecturerError.LinkEmail, LecturerLinkResult> = either {
        val invite = ensureNotNull(lecturerRepository.findToken(token)) { LecturerError.LinkInvalid }
        if (invite.email in lecturerRepository.linkedEmails(userId)) {
            return@either LecturerLinkResult(email = invite.email, alreadyLinked = true)
        }
        ensure(invite.expiresAt > now) { LecturerError.LinkExpired }
        val user = ensureNotNull(userRepository.findById(userId)) { LecturerError.NotLoggedIn }

        val newlyLinked = lecturerRepository.link(userId, invite.email, now)
        if (newlyLinked) recordLinked(user.fullName(), invite.email, "odkaz z e-mailu")
        LecturerLinkResult(email = invite.email, alreadyLinked = !newlyLinked)
    }

    /**
     * Připojí adresu, kterou ověřil někdo jiný (Google při přihlášení) — bez pozvánky.
     * Jen když je adresa opravdu někde uvedená jako lektorská; jinak by se lektorem
     * stal každý, kdo se přihlásí přes Google.
     */
    suspend fun linkVerifiedEmail(userId: Uuid, email: String, now: Instant, source: String) {
        val normalized = normalizeEmail(email)
        if (normalized in lecturerRepository.linkedEmails(userId)) return
        if (!isOwnerAnywhere(normalized)) return
        val user = userRepository.findById(userId) ?: return
        if (lecturerRepository.link(userId, normalized, now)) {
            recordLinked(user.fullName(), normalized, source)
        }
    }

    private suspend fun isOwnerAnywhere(email: String): Boolean {
        val emails = setOf(email)
        return eventDefinitionRepository.findByOwnerEmails(emails).isNotEmpty() ||
            eventSeriesRepository.findByOwnerEmails(emails).isNotEmpty() ||
            eventInstanceRepository.findByOwnerEmails(emails).isNotEmpty()
    }

    private suspend fun recordLinked(userLabel: String, email: String, source: String) {
        logger.info("Lecturer email linked email=$email source=$source")
        audit.record(
            type = AuditEventType.LECTURER_LINKED,
            subjectLabel = userLabel,
            recipient = email,
            detail = "lektorská adresa $email připojena k účtu ($source)",
        )
    }

    private fun User.fullName(): String =
        "$name $surname".trim().ifBlank { email }
}

private fun Reservation.toParticipant(fromSeries: Boolean = false) = LecturerParticipant(
    contactName = contactName,
    contactEmail = contactEmail,
    contactPhone = contactPhone,
    seatCount = seatCount,
    status = status,
    paymentType = paymentType,
    customValues = customValues,
    fromSeries = fromSeries,
)

/**
 * RPC obal nad [LecturerAccess]: přihlášeného bere z JWT, čas ze serveru.
 * Žádný parametr s cizím id účtu — lektor se dívá jen svýma očima.
 */
open class LecturerService(
    private val access: LecturerAccess,
    private val clock: Clock = Clock.System,
) : LecturerServiceInterface {

    internal open suspend fun currentUserId(): Uuid? =
        currentCall()
            ?.principal<JWTPrincipal>()
            ?.payload
            ?.getClaim("id")
            ?.asString()
            ?.let { runCatching { Uuid.parse(it) }.getOrNull() }

    override suspend fun isLecturer(): Either<LecturerError.GetEvents, Boolean> = either {
        val userId = ensureNotNull(currentUserId()) { LecturerError.NotLoggedIn }
        access.isLecturer(userId)
    }

    override suspend fun getMyEvents(includePast: Boolean): Either<LecturerError.GetEvents, List<LecturerEventListItem>> = either {
        val userId = ensureNotNull(currentUserId()) { LecturerError.NotLoggedIn }
        access.myEvents(userId, includePast, nowInAppTimeZone(clock))
    }

    override suspend fun getLessonDetail(id: Uuid): Either<LecturerError.GetDetail, LecturerLessonDetail> = either {
        val userId = ensureNotNull(currentUserId()) { LecturerError.NotLoggedIn }
        access.lessonDetail(userId, id).bind()
    }

    override suspend fun getCourseDetail(id: Uuid): Either<LecturerError.GetDetail, LecturerCourseDetail> = either {
        val userId = ensureNotNull(currentUserId()) { LecturerError.NotLoggedIn }
        access.courseDetail(userId, id).bind()
    }

    override suspend fun linkLecturerEmail(token: String): Either<LecturerError.LinkEmail, LecturerLinkResult> = either {
        val userId = ensureNotNull(currentUserId()) { LecturerError.NotLoggedIn }
        access.linkWithToken(userId, token, clock.now()).bind()
    }
}
