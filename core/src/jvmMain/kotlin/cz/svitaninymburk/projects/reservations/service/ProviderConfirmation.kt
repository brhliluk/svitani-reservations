package cz.svitaninymburk.projects.reservations.service

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensureNotNull
import cz.svitaninymburk.projects.reservations.audit.AuditActorType
import cz.svitaninymburk.projects.reservations.audit.AuditEventType
import cz.svitaninymburk.projects.reservations.error.ReservationError
import cz.svitaninymburk.projects.reservations.event.parseOwnerEmails
import cz.svitaninymburk.projects.reservations.repository.audit.InMemoryAuditRepository
import cz.svitaninymburk.projects.reservations.repository.confirmation.ProviderConfirmationToken
import cz.svitaninymburk.projects.reservations.repository.confirmation.ProviderConfirmationTokenRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.ReservationRepository
import cz.svitaninymburk.projects.reservations.reservation.PaymentType
import cz.svitaninymburk.projects.reservations.reservation.ProviderConfirmation
import cz.svitaninymburk.projects.reservations.reservation.ProviderConfirmationView
import cz.svitaninymburk.projects.reservations.reservation.Reference
import cz.svitaninymburk.projects.reservations.reservation.Reservation
import cz.svitaninymburk.projects.reservations.reservation.ReservationTarget
import cz.svitaninymburk.projects.reservations.reservation.paymentStateOf
import cz.svitaninymburk.projects.reservations.util.auditSubjectFor
import cz.svitaninymburk.projects.reservations.util.captureEmailError
import cz.svitaninymburk.projects.reservations.util.withAuditSubject
import io.ktor.util.logging.KtorSimpleLogger
import java.security.SecureRandom
import java.util.Base64
import kotlin.reflect.jvm.jvmName
import kotlin.time.Clock
import kotlin.uuid.Uuid

/** Jak dopadlo potvrzení za poskytovatele v administraci. */
enum class AdminConfirmOutcome {
    CONFIRMED,
    NOT_FOUND,
    /** Rezervace potvrzení nevyžaduje, nebo už potvrzená je. */
    NOT_AWAITING,
    CANCELLED,
}

/**
 * Potvrzení rezervace poskytovatelem — u hlídání chůvou. Rezervace vznikne a drží místo
 * hned, ale rodič s ní počítá až po potvrzení:
 *
 * 1. Při vzniku dostane rodič jen „žádost přijata“ (bez QR a kalendáře) a každá chůva
 *    vlastní odkaz ([requestConfirmation]).
 * 2. Odkaz otevře stránku ([view]); rozhoduje až tlačítko ([respond]). Samotné otevření nic
 *    nezmění — poštovní klienti odkazy kvůli kontrole bezpečnosti sami načítají.
 * 3. Potvrzení: rodiči odejde obvyklé potvrzení s platbou, centru oznámení. „Nemůžu“: jen
 *    centru; rezervace dál drží místo, než ji admin vyřeší (jiná chůva → [confirmAsAdmin],
 *    nebo storno).
 *
 * Potvrzení se vyžaduje u úseku (hlídání), který má uvedenou aspoň jednu chůvu
 * (`ownerEmails`). Bez ní by nebylo komu odkaz poslat a rezervace by visela.
 */
class ProviderConfirmationService(
    private val reservationRepository: ReservationRepository,
    private val tokenRepository: ProviderConfirmationTokenRepository,
    private val targetResolver: ReservationTargetResolver,
    private val emailService: EmailService,
    private val confirmationEmails: ProviderConfirmationEmailService,
    private val qrCodeService: QrCodeGeneratorService,
    private val appBaseUrl: String,
    private val slotBookingProvider: SlotBookingProvider? = null,
    private val emailDispatcher: EmailDispatcher = InlineEmailDispatcher,
    private val audit: AuditService = AuditService(InMemoryAuditRepository()),
    private val clock: Clock = Clock.System,
) {
    private val logger = KtorSimpleLogger(this::class.jvmName)
    private val random = SecureRandom()

    /** Potřebuje rezervace na tenhle cíl potvrzení poskytovatelem? */
    fun requiresConfirmation(target: ReservationTarget): Boolean = providerEmailsOf(target).isNotEmpty()

    /**
     * Po uložení rezervace: odkazy pro chůvy uloží hned (v požadavku, ať odkaz v mailu
     * vždycky platí) a maily pošle přes dispatcher. Volá ho rezervační tok místo
     * obvyklého potvrzení a lektorského oznámení.
     */
    suspend fun requestConfirmation(reservation: Reservation, target: ReservationTarget) {
        val now = clock.now()
        val tokens = providerEmailsOf(target).map { email ->
            ProviderConfirmationToken(token = newToken(), reservationId = reservation.id, email = email, createdAt = now)
        }
        tokenRepository.saveAll(tokens)
        emailDispatcher.dispatch {
            confirmationEmails.sendAwaitingProviderConfirmation(reservation, target)
                .onLeft { captureEmailError(logger, "Failed to send awaiting-confirmation email for reservation ${reservation.id}: $it") }
            tokens.forEach { token ->
                confirmationEmails.sendProviderConfirmationRequest(token.email, reservation, target, confirmUrl(token.token))
                    .onLeft { captureEmailError(logger, "Failed to send confirmation request to ${token.email}: $it") }
            }
        }
    }

    /** Stránka chůvy. Jen čte — nic nepotvrzuje. */
    suspend fun view(token: String): Either<ReservationError.ProviderConfirmationLink, ProviderConfirmationView> = either {
        val (link, reservation, target) = load(token).bind()
        viewOf(link, reservation, target)
    }

    /**
     * Chůva klikla „Potvrzuji“ ([accept]) nebo „Nemůžu“. Potvrdit jde i po „Nemůžu“
     * (druhá chůva může, nebo si to ta první rozmyslela); „Nemůžu“ jen, dokud nikdo
     * neodpověděl. Jinak (potvrzeno, zrušeno) se nic nemění a stránka ukáže, jak to je.
     */
    suspend fun respond(token: String, accept: Boolean): Either<ReservationError.ProviderConfirmationLink, ProviderConfirmationView> = either {
        val (link, reservation, target) = load(token).bind()
        val allowedFrom = if (accept) {
            setOf(ProviderConfirmation.State.PENDING, ProviderConfirmation.State.DECLINED)
        } else {
            setOf(ProviderConfirmation.State.PENDING)
        }
        if (reservation.isActive() && reservation.providerConfirmation?.state in allowedFrom) {
            val resolution = ProviderConfirmation(
                state = if (accept) ProviderConfirmation.State.CONFIRMED else ProviderConfirmation.State.DECLINED,
                resolvedAt = clock.now(),
                resolvedBy = link.email,
            )
            val actor = AuditService.Actor(AuditActorType.CUSTOMER, link.email)
            resolve(reservation, target, resolution, allowedFrom, actor)
        }
        val fresh = reservationRepository.findById(reservation.id) ?: reservation
        viewOf(link, fresh, target)
    }

    /**
     * Admin potvrdil za chůvu (domluvili se po telefonu, nebo zajistil jinou). Jde i po
     * „Nemůžu“. [adminEmail] je e-mail přihlášeného admina, do historie a do mailu centru.
     */
    suspend fun confirmAsAdmin(reservationId: Uuid, adminEmail: String): AdminConfirmOutcome {
        val reservation = reservationRepository.findById(reservationId) ?: return AdminConfirmOutcome.NOT_FOUND
        if (!reservation.isActive()) return AdminConfirmOutcome.CANCELLED
        if (!reservation.awaitsProviderConfirmation) return AdminConfirmOutcome.NOT_AWAITING
        val target = targetResolver.resolve(reservation.reference) ?: return AdminConfirmOutcome.NOT_FOUND
        val resolution = ProviderConfirmation(
            state = ProviderConfirmation.State.CONFIRMED,
            resolvedAt = clock.now(),
            resolvedBy = adminEmail,
            resolvedByAdmin = true,
        )
        val resolved = resolve(
            reservation,
            target,
            resolution,
            setOf(ProviderConfirmation.State.PENDING, ProviderConfirmation.State.DECLINED),
            actor = null, // z JWT: admin
        )
        return if (resolved) AdminConfirmOutcome.CONFIRMED else AdminConfirmOutcome.NOT_AWAITING
    }

    /** Zapíše rozhodnutí a rozešle maily. false = mezitím rozhodl někdo jiný. */
    private suspend fun resolve(
        reservation: Reservation,
        target: ReservationTarget,
        resolution: ProviderConfirmation,
        allowedFrom: Set<ProviderConfirmation.State>,
        actor: AuditService.Actor?,
    ): Boolean {
        if (!reservationRepository.resolveProviderConfirmation(reservation.id, resolution, allowedFrom)) return false
        val confirmed = resolution.state == ProviderConfirmation.State.CONFIRMED
        logger.info("Provider confirmation id=${reservation.id} state=${resolution.state} by=${resolution.resolvedBy}")

        val subject = auditSubjectFor(target, reservation.id)
        audit.record(
            type = if (confirmed) AuditEventType.RESERVATION_PROVIDER_CONFIRMED else AuditEventType.RESERVATION_PROVIDER_DECLINED,
            subjectLabel = reservation.contactName,
            seriesId = subject.seriesId,
            instanceId = subject.instanceId,
            reservationId = reservation.id,
            detail = when {
                confirmed && resolution.resolvedByAdmin -> "Potvrzeno v administraci za chůvu"
                confirmed -> "Potvrdila chůva ${resolution.resolvedBy}"
                else -> "Chůva ${resolution.resolvedBy} nemůže"
            },
            actor = actor,
        )

        // Maily se skládají z čerstvé rezervace: mezitím mohla dorazit platba.
        val current = (reservationRepository.findById(reservation.id) ?: reservation).copy(providerConfirmation = resolution)
        val notify = notifyEmailsOf(reservation.reference)
        withAuditSubject(subject) {
            emailDispatcher.dispatch {
                if (confirmed) sendCustomerConfirmation(current, target)
                notify.forEach { email ->
                    confirmationEmails.sendProviderConfirmationResult(email, current, target, resolution)
                        .onLeft { captureEmailError(logger, "Failed to send confirmation result to $email: $it") }
                }
            }
        }
        return true
    }

    /** Totéž potvrzení, jaké jinak rodič dostane hned po rezervaci: QR k převodu a kalendář. */
    private suspend fun sendCustomerConfirmation(reservation: Reservation, target: ReservationTarget) {
        val qrImage = if (reservation.paymentType == PaymentType.BANK_TRANSFER && reservation.unpaidAmount > 0.0) {
            qrCodeService.generateQrPng(reservation, target)
        } else null
        val icalBytes = ICalGenerator.forTarget(target, reservation.id, appBaseUrl).toByteArray(Charsets.UTF_8)
        emailService.sendReservationConfirmation(
            toEmail = reservation.contactEmail,
            reservation = reservation,
            target = target,
            bankAccount = qrCodeService.accountNumber,
            qrCodeImage = qrImage,
            icalBytes = icalBytes,
        ).onLeft { captureEmailError(logger, "Failed to send confirmation email for reservation ${reservation.id}: $it") }
    }

    private suspend fun load(token: String): Either<ReservationError.ProviderConfirmationLink, Triple<ProviderConfirmationToken, Reservation, ReservationTarget>> = either {
        val link = ensureNotNull(tokenRepository.findByToken(token.trim())) { ReservationError.ConfirmationLinkInvalid }
        val reservation = ensureNotNull(reservationRepository.findById(link.reservationId)) { ReservationError.ConfirmationLinkInvalid }
        ensureNotNull(reservation.providerConfirmation) { ReservationError.ConfirmationLinkInvalid }
        // Smazaná služba: rezervace je zrušená a bez cíle není co ukázat.
        val target = ensureNotNull(targetResolver.resolve(reservation.reference)) { ReservationError.ConfirmationLinkInvalid }
        Triple(link, reservation, target)
    }

    private fun viewOf(link: ProviderConfirmationToken, reservation: Reservation, target: ReservationTarget) = ProviderConfirmationView(
        title = target.title,
        start = target.startDateTime,
        end = target.endDateTime,
        seatCount = reservation.seatCount,
        contactName = reservation.contactName,
        contactEmail = reservation.contactEmail,
        contactPhone = reservation.contactPhone?.takeIf { it.isNotBlank() },
        customFields = target.customFields,
        customValues = reservation.customValues,
        paymentState = paymentStateOf(reservation),
        unpaidAmount = reservation.unpaidAmount.coerceAtLeast(0.0),
        confirmation = checkNotNull(reservation.providerConfirmation),
        isCancelled = !reservation.isActive(),
        recipientEmail = link.email,
    )

    private fun providerEmailsOf(target: ReservationTarget): List<String> = when (target) {
        is ReservationTarget.Slot -> parseOwnerEmails(target.ownerEmails)
        is ReservationTarget.Instance, is ReservationTarget.Series -> emptyList()
    }

    private suspend fun notifyEmailsOf(reference: Reference): List<String> = when (reference) {
        is Reference.Slot -> parseOwnerEmails(slotBookingProvider?.notifyEmailsFor(reference).orEmpty())
        is Reference.Instance, is Reference.Series -> emptyList()
    }

    private fun confirmUrl(token: String) = "$appBaseUrl/confirm/$token"

    private fun newToken(): String {
        val bytes = ByteArray(24).also(random::nextBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}

private fun Reservation.isActive(): Boolean =
    status != Reservation.Status.CANCELLED && status != Reservation.Status.REJECTED
