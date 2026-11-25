package cz.svitaninymburk.projects.reservations.service

import cz.svitaninymburk.projects.reservations.event.EventInstance
import cz.svitaninymburk.projects.reservations.event.EventSeries
import cz.svitaninymburk.projects.reservations.event.normalizeEmail
import cz.svitaninymburk.projects.reservations.event.parseOwnerEmails
import cz.svitaninymburk.projects.reservations.i18n.LectorAssignment
import cz.svitaninymburk.projects.reservations.repository.event.EventDefinitionRepository
import cz.svitaninymburk.projects.reservations.repository.event.EventInstanceRepository
import cz.svitaninymburk.projects.reservations.repository.event.EventSeriesRepository
import cz.svitaninymburk.projects.reservations.repository.lecturer.LecturerRepository
import cz.svitaninymburk.projects.reservations.reservation.ReservationTarget
import cz.svitaninymburk.projects.reservations.util.AuditSubject
import cz.svitaninymburk.projects.reservations.util.captureEmailError
import cz.svitaninymburk.projects.reservations.util.nowInAppTimeZone
import cz.svitaninymburk.projects.reservations.util.withAuditSubject
import io.ktor.util.logging.KtorSimpleLogger
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalDateTime
import kotlin.reflect.jvm.jvmName
import kotlin.time.Clock
import kotlin.uuid.Uuid

/** Komu a za co lektor odpovídá — jednotka, o které dostane mail o přiřazení. */
data class LecturerAssignmentKey(val email: String, val target: Target) {
    sealed interface Target {
        /** Celý kurz: lektor je na kurzu nebo na jeho šabloně. */
        data class Course(val seriesId: Uuid) : Target

        /** Jednorázová akce, nebo lekce kurzu, kde je lektor uvedený jen na ní. */
        data class Occasion(val instanceId: Uuid) : Target
    }
}

/**
 * Lektorské maily, které nejsou o rezervaci, a odkazy na lekci/kurz do všech
 * lektorských mailů.
 *
 * **Přiřazení** se nehlídá polem „už posláno“, ale porovnáním: admin operace si
 * vyfotí přiřazení před a po ([assignmentsOfSeries] …) a mail dostanou jen nová
 * ([notifyNewAssignments]). Přiřazení existuje jen u zveřejněné, nezrušené
 * a neproběhlé akce, takže stejné porovnání pokryje zveřejnění konceptu i adresu
 * přidanou k už zveřejněné akci. Skrytí a nové zveřejnění mail pošle znovu.
 *
 * Adresát je vždy adresa z `ownerEmails` (normalizovaná), ne e-mail účtu.
 */
class LecturerNotifier(
    private val eventDefinitionRepository: EventDefinitionRepository,
    private val eventSeriesRepository: EventSeriesRepository,
    private val eventInstanceRepository: EventInstanceRepository,
    private val lecturerAccess: LecturerAccess,
    private val lecturerRepository: LecturerRepository,
    private val lectorEmailService: LectorEmailService,
    private val appBaseUrl: String,
    private val emailDispatcher: EmailDispatcher = InlineEmailDispatcher,
    private val clock: Clock = Clock.System,
) {
    private val logger = KtorSimpleLogger(this::class.jvmName)

    // --- odkazy ---

    suspend fun lessonLink(email: String, instanceId: Uuid): LecturerLink = link(email, "/lektor/lekce/$instanceId")

    suspend fun courseLink(email: String, seriesId: Uuid): LecturerLink = link(email, "/lektor/kurz/$seriesId")

    /** Odkaz pro mail o rezervaci; úsek hlídání lektorskou stránku nemá. */
    suspend fun linkFor(email: String, target: ReservationTarget): LecturerLink? = when (target) {
        is ReservationTarget.Instance -> lessonLink(email, target.event.id)
        is ReservationTarget.Series -> courseLink(email, target.series.id)
        is ReservationTarget.Slot -> null
    }

    /**
     * Dokud adresa není připojená k žádnému účtu, nese odkaz pozvánku. Kvůli
     * odkazu mail nesmí neodejít — při chybě jde holý odkaz (po přihlášení funguje
     * stejně, jen bez připojení adresy).
     */
    private suspend fun link(email: String, path: String): LecturerLink {
        val plain = LecturerLink("$appBaseUrl$path", isInvite = false)
        return try {
            val normalized = normalizeEmail(email)
            if (lecturerRepository.isLinkedToAnyUser(normalized)) plain
            else LecturerLink("$appBaseUrl$path?pozvanka=${lecturerAccess.inviteTokenFor(normalized, clock.now())}", isInvite = true)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logger.warn("Pozvánku pro lektora se nepodařilo připravit, posílám odkaz bez ní: ${e.message}")
            plain
        }
    }

    // --- kdo je lektor čeho ---

    private suspend fun definitionOwners(definitionId: Uuid): List<String> =
        eventDefinitionRepository.get(definitionId)?.ownerEmails.orEmpty()

    private fun normalized(emails: List<String>): Set<String> = parseOwnerEmails(emails).map(::normalizeEmail).toSet()

    private suspend fun courseOwners(series: EventSeries): Set<String> =
        normalized(series.ownerEmails + definitionOwners(series.definitionId))

    /** Stejné sčítání jako u mailů o rezervacích: lekce ∪ kurz ∪ definice. */
    private suspend fun instanceOwners(instance: EventInstance, series: EventSeries?): Set<String> =
        normalized(instance.ownerEmails + series?.ownerEmails.orEmpty() + definitionOwners(instance.definitionId))

    /** Vidí lektor akci? Stejná podmínka jako v [LecturerAccess]. */
    private fun isVisible(instance: EventInstance, series: EventSeries?): Boolean =
        instance.isPublished && (instance.seriesId == null || series?.isPublished == true)

    // --- přiřazení ---

    private suspend fun seriesAssignments(series: EventSeries, now: LocalDateTime): Set<LecturerAssignmentKey> {
        if (!series.isPublished || series.isCancelled) return emptySet()
        val lessons = eventInstanceRepository.findBySeries(series.id).filter { it.isPublished && !it.isCancelled }
        val upcoming = lessons.filter { it.endDateTime >= now }
        val courseOwners = courseOwners(series)
        val running = upcoming.isNotEmpty() || (lessons.isEmpty() && series.endDate >= now.date)

        val course = if (running) courseOwners.map { LecturerAssignmentKey(it, LecturerAssignmentKey.Target.Course(series.id)) } else emptyList()
        // Lekce zdědí lektory kurzu; samostatný mail dostane jen ten, kdo je jen na lekci.
        val lessonOnly = upcoming.flatMap { lesson ->
            (normalized(lesson.ownerEmails) - courseOwners).map { LecturerAssignmentKey(it, LecturerAssignmentKey.Target.Occasion(lesson.id)) }
        }
        return (course + lessonOnly).toSet()
    }

    private suspend fun standaloneAssignments(instance: EventInstance, now: LocalDateTime): Set<LecturerAssignmentKey> {
        if (!instance.isPublished || instance.isCancelled || instance.endDateTime < now) return emptySet()
        return instanceOwners(instance, series = null)
            .map { LecturerAssignmentKey(it, LecturerAssignmentKey.Target.Occasion(instance.id)) }
            .toSet()
    }

    /**
     * Snímky pro [notifyNewAssignments]. Při chybě null — porovnání se pak vynechá,
     * ať se z prázdného „před“ nerozešle mail všem.
     */
    private suspend fun snapshot(block: suspend (LocalDateTime) -> Set<LecturerAssignmentKey>): Set<LecturerAssignmentKey>? =
        try {
            block(nowInAppTimeZone(clock))
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logger.error("Přiřazení lektorů se nepodařilo zjistit", e)
            null
        }

    suspend fun assignmentsOfSeries(seriesId: Uuid): Set<LecturerAssignmentKey>? = snapshot { now ->
        eventSeriesRepository.get(seriesId)?.let { seriesAssignments(it, now) }.orEmpty()
    }

    /** U lekce kurzu se fotí celý kurz — lektor kurzu je lektorem i jeho lekcí. */
    suspend fun assignmentsOfInstance(instanceId: Uuid): Set<LecturerAssignmentKey>? = snapshot { now ->
        val instance = eventInstanceRepository.get(instanceId) ?: return@snapshot emptySet()
        val seriesId = instance.seriesId
        if (seriesId != null) eventSeriesRepository.get(seriesId)?.let { seriesAssignments(it, now) }.orEmpty()
        else standaloneAssignments(instance, now)
    }

    suspend fun assignmentsOfDefinition(definitionId: Uuid): Set<LecturerAssignmentKey>? = snapshot { now ->
        val ids = listOf(definitionId)
        eventSeriesRepository.getAllByDefinitionIds(ids).flatMap { seriesAssignments(it, now) }.toSet() +
            eventInstanceRepository.getAllByDefinitionIds(ids)
                .filter { it.seriesId == null }
                .flatMap { standaloneAssignments(it, now) }
    }

    /** Pošle mail o přiřazení těm, kdo jsou v [after] a nebyli v [before]. */
    suspend fun notifyNewAssignments(before: Set<LecturerAssignmentKey>?, after: Set<LecturerAssignmentKey>?) {
        if (before == null || after == null) return
        (after - before).forEach { key ->
            try {
                sendAssigned(key)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                logger.error("Mail lektorovi o přiřazení se nepodařilo připravit (${key.email})", e)
            }
        }
    }

    private suspend fun sendAssigned(key: LecturerAssignmentKey) {
        when (val target = key.target) {
            is LecturerAssignmentKey.Target.Course -> {
                val series = eventSeriesRepository.get(target.seriesId) ?: return
                val lessons = eventInstanceRepository.findBySeries(series.id).filter { it.isPublished && !it.isCancelled }
                val assignment = LectorAssignment.Course(series.title, series.startDate, series.endDate, lessons.size)
                send(AuditSubject(seriesId = series.id, label = series.title)) {
                    lectorEmailService.sendLectorAssigned(key.email, assignment, courseLink(key.email, series.id))
                        .onLeft { captureEmailError(logger, "Failed to send lecturer assignment email to ${key.email}: $it") }
                }
            }
            is LecturerAssignmentKey.Target.Occasion -> {
                val instance = eventInstanceRepository.get(target.instanceId) ?: return
                val series = instance.seriesId?.let { eventSeriesRepository.get(it) }
                val assignment = LectorAssignment.Occasion(instance.title, instance.startDateTime, instance.endDateTime, series?.title)
                send(AuditSubject(seriesId = instance.seriesId, instanceId = instance.id, label = series?.title ?: instance.title)) {
                    lectorEmailService.sendLectorAssigned(key.email, assignment, lessonLink(key.email, instance.id))
                        .onLeft { captureEmailError(logger, "Failed to send lecturer assignment email to ${key.email}: $it") }
                }
            }
        }
    }

    // --- změny termínů ---

    /** Přesun lekce nebo jednorázové akce. [before] je stav před úpravou. */
    suspend fun notifyRescheduled(before: EventInstance, instanceId: Uuid) = guarded("přesun") {
        val after = eventInstanceRepository.get(instanceId) ?: return@guarded
        if (after.startDateTime == before.startDateTime || after.isCancelled) return@guarded
        val series = after.seriesId?.let { eventSeriesRepository.get(it) }
        if (!isVisible(after, series)) return@guarded
        instanceOwners(after, series).forEach { email ->
            send(AuditSubject(seriesId = after.seriesId, instanceId = after.id, label = series?.title ?: after.title)) {
                lectorEmailService.sendLectorLessonRescheduled(
                    lectorEmail = email,
                    title = after.title,
                    courseTitle = series?.title,
                    oldStart = before.startDateTime,
                    newStart = after.startDateTime,
                    newEnd = after.endDateTime,
                    occupiedSpots = after.occupiedSpots,
                    capacity = after.capacity,
                    link = lessonLink(email, after.id),
                ).onLeft { captureEmailError(logger, "Failed to send lecturer reschedule email to $email: $it") }
            }
        }
    }

    /** Zrušení jedné lekce nebo jednorázové akce. [instance] je stav před zrušením. */
    suspend fun notifyLessonCancelled(instance: EventInstance) = guarded("zrušení lekce") {
        val series = instance.seriesId?.let { eventSeriesRepository.get(it) }
        if (!isVisible(instance, series)) return@guarded
        sendLessonCancelled(instance, series, instanceOwners(instance, series))
    }

    /**
     * Zrušení kurzu: lektoři kurzu dostanou jeden mail se zrušenými lekcemi,
     * lektor jen na některé lekci mail o té lekci.
     */
    suspend fun notifyCourseCancelled(series: EventSeries, cancelledLessons: List<EventInstance>) = guarded("zrušení kurzu") {
        if (!series.isPublished) return@guarded
        val courseOwners = courseOwners(series)
        val shown = cancelledLessons.filter { it.isPublished }.sortedBy { it.startDateTime }
        courseOwners.forEach { email ->
            send(AuditSubject(seriesId = series.id, label = series.title)) {
                lectorEmailService.sendLectorCourseCancelled(email, series.title, shown.map { it.startDateTime }, courseLink(email, series.id))
                    .onLeft { captureEmailError(logger, "Failed to send lecturer course-cancelled email to $email: $it") }
            }
        }
        shown.forEach { lesson ->
            sendLessonCancelled(lesson, series, normalized(lesson.ownerEmails) - courseOwners)
        }
    }

    private suspend fun sendLessonCancelled(instance: EventInstance, series: EventSeries?, recipients: Set<String>) {
        recipients.forEach { email ->
            send(AuditSubject(seriesId = instance.seriesId, instanceId = instance.id, label = series?.title ?: instance.title)) {
                lectorEmailService.sendLectorLessonCancelled(
                    email, instance.title, series?.title, instance.startDateTime, instance.endDateTime, lessonLink(email, instance.id),
                ).onLeft { captureEmailError(logger, "Failed to send lecturer lesson-cancelled email to $email: $it") }
            }
        }
    }

    /** Mail mimo požadavek; subjekt historie si dispatcher vezme při předání. */
    private suspend fun send(subject: AuditSubject, block: suspend () -> Unit) {
        withAuditSubject(subject) { emailDispatcher.dispatch(block) }
    }

    /** Lektorský mail je doplněk — jeho chyba nesmí shodit admin operaci, která už proběhla. */
    private suspend fun guarded(what: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logger.error("Mail lektorovi ($what) se nepodařilo připravit", e)
        }
    }
}
