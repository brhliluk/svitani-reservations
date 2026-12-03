package cz.svitaninymburk.projects.reservations.slot

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import cz.svitaninymburk.projects.reservations.admin.AuditLogPage
import cz.svitaninymburk.projects.reservations.audit.AuditCategory
import cz.svitaninymburk.projects.reservations.audit.AuditEventType
import cz.svitaninymburk.projects.reservations.repository.audit.AuditRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.ReservationRepository
import cz.svitaninymburk.projects.reservations.reservation.Reference
import cz.svitaninymburk.projects.reservations.reservation.Reservation
import cz.svitaninymburk.projects.reservations.service.AdminConfirmOutcome
import cz.svitaninymburk.projects.reservations.service.AuditService
import cz.svitaninymburk.projects.reservations.slot.repository.AvailabilityExceptionRepository
import cz.svitaninymburk.projects.reservations.slot.repository.AvailabilityRuleRepository
import cz.svitaninymburk.projects.reservations.slot.repository.SlotServiceRepository
import cz.svitaninymburk.projects.reservations.util.APP_TIMEZONE
import cz.svitaninymburk.projects.reservations.util.currentCallerEmail
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.uuid.Uuid

/**
 * Stornuje rezervace na mazanou službu stejně, jako jádro ruší rezervace na smazanou
 * akci (oznámení, volitelná vratka). V běhu je to `AdminDashboardService.cancelReservationsOfDeletedTarget`.
 */
fun interface DeletedTargetCanceller {
    suspend fun cancel(references: Collection<Reference>, noticeTitle: String, refund: Boolean)
}

/**
 * Potvrdí rezervaci za chůvu. V běhu je to `ProviderConfirmationService.confirmAsAdmin` z jádra.
 */
fun interface ReservationConfirmer {
    suspend fun confirm(reservationId: Uuid, adminEmail: String): AdminConfirmOutcome
}

/**
 * Správa hlídání pro admina. Rozvrh ani nastavení nikdy samy rezervace neruší —
 * jen je ukážou ([previewSchedule]); rušení je výslovná akce (smazání služby).
 *
 * Správa služby se v historii vede s `instance_id` = id služby — audit jádra o službách
 * neví, takže si je odtud [getAuditLog] dohledá (rezervace podle `reservation_id`).
 */
class SlotAdminService(
    private val services: SlotServiceRepository,
    private val rules: AvailabilityRuleRepository,
    private val exceptions: AvailabilityExceptionRepository,
    private val availability: SlotAvailability,
    private val reservations: ReservationRepository,
    private val audit: AuditService,
    private val auditLog: AuditRepository,
    private val canceller: DeletedTargetCanceller,
    private val confirmer: ReservationConfirmer = ReservationConfirmer { _, _ -> AdminConfirmOutcome.NOT_AWAITING },
    private val clock: Clock = Clock.System,
    /** Testovací seam: e-mail přihlášeného admina. */
    private val callerEmail: suspend () -> String? = { currentCallerEmail() },
) : SlotAdminServiceInterface {

    private fun now(): LocalDateTime = clock.now().toLocalDateTime(APP_TIMEZONE)

    override suspend fun listServices(): List<SlotService> = services.getAll()

    override suspend fun getService(id: Uuid): Either<SlotAdminError, SlotServiceDetail> = either {
        val service = ensureNotNull(services.get(id)) { SlotAdminError.ServiceNotFound }
        SlotServiceDetail(
            service = service,
            rules = rules.findByService(id),
            exceptions = exceptions.findByService(id),
            upcomingReservationCount = upcomingReservations(id).size,
        )
    }

    override suspend fun createService(service: SlotService): Either<SlotAdminError, Uuid> = either {
        val withId = service.normalized().copy(id = Uuid.random())
        // Kdo službu zakládá, dostává oznámení, dokud nastavení neřekne jinak.
        val normalized = if (withId.notifyEmails.isEmpty()) {
            withId.copy(notifyEmails = listOfNotNull(callerEmail()))
        } else withId
        val problems = validateSlotService(normalized)
        ensure(problems.isEmpty()) { SlotAdminError.InvalidService(problems) }
        services.create(normalized)
        audit.record(
            type = AuditEventType.EVENT_CREATED,
            subjectLabel = normalized.title,
            instanceId = normalized.id,
            detail = "Hlídání: založena služba ${normalized.title}",
        )
        normalized.id
    }

    override suspend fun updateService(service: SlotService): Either<SlotAdminError, Unit> = either {
        val stored = ensureNotNull(services.get(service.id)) { SlotAdminError.ServiceNotFound }
        // Publikace má vlastní akci (a vlastní záznam v historii), formulář ji nemění.
        val normalized = service.normalized().copy(isPublished = stored.isPublished)
        val problems = validateSlotService(normalized)
        ensure(problems.isEmpty()) { SlotAdminError.InvalidService(problems) }
        services.update(normalized)
        audit.record(
            type = AuditEventType.EVENT_UPDATED,
            subjectLabel = normalized.title,
            instanceId = normalized.id,
            detail = "Hlídání: upraveno nastavení služby",
        )
    }

    override suspend fun setPublished(id: Uuid, published: Boolean): Either<SlotAdminError, Unit> = either {
        val stored = ensureNotNull(services.get(id)) { SlotAdminError.ServiceNotFound }
        if (stored.isPublished == published) return@either
        services.update(stored.copy(isPublished = published))
        audit.record(
            type = if (published) AuditEventType.EVENT_PUBLISHED else AuditEventType.EVENT_UNPUBLISHED,
            subjectLabel = stored.title,
            instanceId = id,
            detail = if (published) "Hlídání: služba zveřejněna" else "Hlídání: služba skryta",
        )
    }

    override suspend fun deleteService(id: Uuid, refund: Boolean): Either<SlotAdminError, Unit> = either {
        val stored = ensureNotNull(services.get(id)) { SlotAdminError.ServiceNotFound }
        val active = reservations.findActiveSlotReservations(id, EARLIEST, LATEST)

        // Ještě před smazáním — pak už nebude z čeho vzít název (stejně jako u akcí).
        audit.record(
            type = AuditEventType.EVENT_DELETED,
            subjectLabel = stored.title,
            instanceId = id,
            detail = "Hlídání: smazána služba ${stored.title}, zrušeno rezervací: ${active.size}" +
                if (refund) ", kredit vracen" else ", bez vracení kreditu",
        )
        canceller.cancel(active.map { it.reference }, stored.title, refund)
        services.delete(id)
    }

    override suspend fun previewSchedule(
        id: Uuid,
        rules: List<AvailabilityRule>,
        exceptions: List<AvailabilityException>,
    ): Either<SlotAdminError, List<SlotReservationRow>> = either {
        val service = ensureNotNull(services.get(id)) { SlotAdminError.ServiceNotFound }
        val newRules = rules.map { it.copy(serviceId = id) }
        val newExceptions = exceptions.map { it.copy(serviceId = id) }
        val problems = validateSchedule(newRules, newExceptions)
        ensure(problems.isEmpty()) { SlotAdminError.InvalidSchedule(problems) }

        upcomingReservations(id).filter { reservation ->
            val slot = reservation.reference as? Reference.Slot ?: return@filter false
            val day = expandAvailability(
                service = service,
                rules = newRules,
                exceptions = newExceptions.filter { it.date == slot.start.date },
                bookedIntervals = emptyList(),
                from = slot.start.date,
                to = slot.start.date,
            ).firstOrNull()
            stepsCovering(day, slot.start, slot.end) == null
        }.map { it.toRow() }
    }

    override suspend fun saveSchedule(
        id: Uuid,
        rules: List<AvailabilityRule>,
        exceptions: List<AvailabilityException>,
    ): Either<SlotAdminError, Unit> = either {
        val service = ensureNotNull(services.get(id)) { SlotAdminError.ServiceNotFound }
        val newRules = rules.map { it.copy(id = Uuid.random(), serviceId = id) }
        val newExceptions = exceptions.map { it.copy(serviceId = id) }
        val problems = validateSchedule(newRules, newExceptions)
        ensure(problems.isEmpty()) { SlotAdminError.InvalidSchedule(problems) }

        this@SlotAdminService.rules.replaceForService(id, newRules)
        val keptIds = newExceptions.map { it.id }.toSet()
        this@SlotAdminService.exceptions.findByService(id)
            .filter { it.id !in keptIds }
            .forEach { this@SlotAdminService.exceptions.delete(it.id) }
        newExceptions.forEach { this@SlotAdminService.exceptions.save(it) }

        audit.record(
            type = AuditEventType.EVENT_UPDATED,
            subjectLabel = service.title,
            instanceId = id,
            detail = "Hlídání: upraven rozvrh (oken: ${newRules.size}, výjimek: ${newExceptions.size})",
        )
    }

    override suspend fun getDayOverview(id: Uuid, date: LocalDate): Either<SlotAdminError, SlotDayOverview> = either {
        val service = ensureNotNull(services.get(id)) { SlotAdminError.ServiceNotFound }
        val segments = availability.days(service, date, date).firstOrNull()?.segments.orEmpty()
        val dayReservations = reservations
            .findActiveSlotReservations(id, date.atStartOfDay(), date.plus(1, DateTimeUnit.DAY).atStartOfDay())
            .map { it.toRow() }
            .sortedWith(compareBy({ it.start }, { it.contactName }))
        SlotDayOverview(date, segments, dayReservations)
    }

    override suspend fun confirmReservation(reservationId: Uuid): Either<SlotAdminError, Unit> = either {
        val reservation = ensureNotNull(reservations.findById(reservationId)) { SlotAdminError.ReservationNotFound }
        ensure(reservation.reference is Reference.Slot) { SlotAdminError.ReservationNotFound }
        val adminEmail = callerEmail() ?: "admin"
        when (confirmer.confirm(reservationId, adminEmail)) {
            AdminConfirmOutcome.CONFIRMED -> Unit
            AdminConfirmOutcome.NOT_FOUND -> raise(SlotAdminError.ReservationNotFound)
            AdminConfirmOutcome.NOT_AWAITING -> raise(SlotAdminError.ReservationNotAwaitingConfirmation)
            AdminConfirmOutcome.CANCELLED -> raise(SlotAdminError.ReservationCancelled)
        }
    }

    override suspend fun getAuditLog(
        id: Uuid,
        page: Int,
        pageSize: Int,
        category: AuditCategory?,
    ): Either<SlotAdminError, AuditLogPage> = either {
        // Smazaná služba historii mít může (rezervace zůstávají), proto se existence neověřuje.
        val safePage = page.coerceAtLeast(0)
        val safeSize = pageSize.coerceIn(1, 200)
        val reservationIds = reservations.findSlotReservationIds(id)
        val items = auditLog.findForReservations(id, reservationIds, category, safePage, safeSize)
        val total = auditLog.countForReservations(id, reservationIds, category)

        // Telefon se v historii neukládá — doplní se z aktuální rezervace, stejně jako u akcí.
        val phones = reservations.findByIds(items.mapNotNull { it.reservationId }.toSet())
            .mapNotNull { res -> res.contactPhone?.takeIf { it.isNotBlank() }?.let { res.id to it } }
            .toMap()
        val withPhones = items.map { event ->
            event.reservationId?.let(phones::get)?.let { event.copy(contactPhone = it) } ?: event
        }
        AuditLogPage(items = withPhones, page = safePage, pageSize = safeSize, totalCount = total)
    }

    /** Aktivní rezervace, které ještě neskončily. */
    private suspend fun upcomingReservations(serviceId: Uuid): List<Reservation> =
        reservations.findActiveSlotReservations(serviceId, now(), LATEST)

    private companion object {
        val EARLIEST = LocalDateTime(1970, 1, 1, 0, 0)
        val LATEST = LocalDateTime(9999, 12, 31, 0, 0)
    }
}

/** Ořezané texty a e-maily bez prázdných řádků z formuláře. */
private fun SlotService.normalized(): SlotService = copy(
    title = title.trim(),
    description = description.trim(),
    ownerEmails = ownerEmails.map { it.trim() }.filter { it.isNotEmpty() },
    notifyEmails = notifyEmails.map { it.trim() }.filter { it.isNotEmpty() },
)

private fun Reservation.toRow(): SlotReservationRow {
    val slot = reference as Reference.Slot
    return SlotReservationRow(
        id = id,
        start = slot.start,
        end = slot.end,
        contactName = contactName,
        contactEmail = contactEmail,
        contactPhone = contactPhone,
        seatCount = seatCount,
        status = status,
        paymentType = paymentType,
        totalPrice = totalPrice,
        variableSymbol = variableSymbol,
        customValues = customValues,
        providerConfirmation = providerConfirmation,
    )
}
