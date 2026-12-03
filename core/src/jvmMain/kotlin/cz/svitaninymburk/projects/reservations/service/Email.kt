package cz.svitaninymburk.projects.reservations.service

import arrow.core.Either
import arrow.core.raise.catch
import arrow.core.raise.either
import arrow.core.right
import cz.svitaninymburk.projects.reservations.bank.BankTransaction
import cz.svitaninymburk.projects.reservations.error.EmailError
import cz.svitaninymburk.projects.reservations.i18n.CsEmailStrings
import cz.svitaninymburk.projects.reservations.i18n.EmailStrings
import cz.svitaninymburk.projects.reservations.i18n.LectorAssignment
import cz.svitaninymburk.projects.reservations.i18n.LectorTarget
import cz.svitaninymburk.projects.reservations.i18n.emailStringsFor
import cz.svitaninymburk.projects.reservations.repository.event.EventInstanceRepository
import cz.svitaninymburk.projects.reservations.repository.event.EventSeriesRepository
import cz.svitaninymburk.projects.reservations.settings.AppSettingsProvider
import cz.svitaninymburk.projects.reservations.reservation.MyReservationListItem
import cz.svitaninymburk.projects.reservations.event.BooleanValue
import cz.svitaninymburk.projects.reservations.event.NumberValue
import cz.svitaninymburk.projects.reservations.event.TextValue
import cz.svitaninymburk.projects.reservations.event.TimeRangeValue
import cz.svitaninymburk.projects.reservations.reservation.PaymentType
import cz.svitaninymburk.projects.reservations.reservation.ProviderConfirmation
import cz.svitaninymburk.projects.reservations.reservation.paymentStateOf
import cz.svitaninymburk.projects.reservations.reservation.Reference
import cz.svitaninymburk.projects.reservations.reservation.Reservation
import cz.svitaninymburk.projects.reservations.reservation.ReservationTarget
import cz.svitaninymburk.projects.reservations.util.PhoneNumber
import cz.svitaninymburk.projects.reservations.util.hourMinute
import cz.svitaninymburk.projects.reservations.util.humanReadable
import io.ktor.util.logging.KtorSimpleLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.html.a
import kotlinx.html.FlowContent
import kotlinx.html.body
import kotlinx.html.br
import kotlinx.html.h1
import kotlinx.html.html
import kotlinx.html.img
import kotlinx.html.li
import kotlinx.html.p
import kotlinx.html.stream.appendHTML
import kotlinx.html.strong
import kotlinx.html.ul
import kotlinx.datetime.LocalDateTime
import jakarta.mail.Message
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException
import org.eclipse.angus.mail.smtp.SMTPSendFailedException
import org.eclipse.angus.mail.util.MailConnectException
import org.simplejavamail.MailException
import org.simplejavamail.api.email.CalendarMethod
import org.simplejavamail.api.email.Email
import org.simplejavamail.api.email.EmailPopulatingBuilder
import org.simplejavamail.api.email.Recipient
import org.simplejavamail.api.mailer.Mailer
import org.simplejavamail.api.mailer.config.TransportStrategy
import org.simplejavamail.email.EmailBuilder
import org.simplejavamail.mailer.MailerBuilder
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CompletionException
import kotlin.reflect.jvm.jvmName
import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.Uuid


/**
 * Pauzy mezi pokusy o odeslání; počet pokusů je tedy o jeden vyšší.
 *
 * Gmail občas odpoví `451-4.3.0 Mail server temporarily rejected message` a jediný
 * pokus takový mail nenávratně ztratí — zbyde po něm jen FAILURE v historii a nikdo
 * ho už nepošle. Delší čekání ale smysl nemá: maily se posílají uvnitř požadavku,
 * takže každá pauza drží admina nebo zákazníka na odeslaném formuláři.
 */
private val SEND_RETRY_DELAYS = listOf(2.seconds, 5.seconds)

/**
 * Opakovat má smysl jen to, co je dočasné: SMTP odpověď 4xx a chyby spojení.
 * Špatná adresa, odmítnutá autentizace nebo 5xx se opakováním nespraví a jen by
 * prodloužily požadavek o dalších sedm sekund.
 *
 * Chodí se po `cause` — `MailException` ze Simple Java Mail je jen obal, skutečnou
 * příčinu (a u SMTP i návratový kód) nese až zabalená výjimka z Angus Mail.
 */
internal fun Throwable.isTransientSmtpFailure(): Boolean {
    var cause: Throwable? = this
    while (cause != null) {
        val transient = when (cause) {
            is SMTPSendFailedException -> cause.returnCode in 400..499
            is SMTPAddressFailedException -> cause.returnCode in 400..499
            is MailConnectException, is SocketTimeoutException, is ConnectException, is UnknownHostException -> true
            else -> false
        }
        if (transient) return true
        cause = cause.cause
    }
    return false
}

/** Celý řetězec příčin — samotná `MailException` říká jen „Failed to send email“. */
internal fun Throwable.fullMessage(): String = buildString {
    var t: Throwable? = this@fullMessage
    while (t != null) {
        if (isNotEmpty()) append(" → ")
        append(t::class.simpleName).append(": ").append(t.message)
        t = t.cause
    }
}

internal fun gmailMailer(username: String, appPassword: String): Mailer =
    MailerBuilder
        .withSMTPServer("smtp.gmail.com", 465, username, appPassword)
        .withTransportStrategy(TransportStrategy.SMTPS)
        .buildMailer()

/**
 * Synchronní odeslání. Chyba může vyletět rovnou, nebo zabalená do budoucnosti —
 * ven jde v obou případech původní výjimka, aby ji šlo chytit jako [MailException].
 */
internal fun Mailer.sendBlocking(email: Email) {
    try {
        sendMail(email).join()
    } catch (e: CompletionException) {
        throw e.cause ?: e
    }
}

internal fun EmailPopulatingBuilder.addTo(address: String): EmailPopulatingBuilder =
    withRecipients(Recipient(null, address, Message.RecipientType.TO, null))

internal const val PAYMENT_QR_CID = "qr-code-platba"

/** Vloží QR kód platby jako inline obrázek; vrací `cid`, na který se odkáže HTML. */
internal fun EmailPopulatingBuilder.embedPaymentQr(png: ByteArray): String {
    withEmbeddedImage(PAYMENT_QR_CID, png, "image/png")
    return PAYMENT_QR_CID
}

/**
 * iCal rezervace. Gmail nabídne „Přidat do kalendáře“ jen u části `text/calendar`
 * s `method=REQUEST` — přílohám ale Simple Java Mail parametry typu zahodí, proto
 * jde pozvánka jako calendar část zprávy (iMIP, stejně jako od Google Calendar)
 * a soubor navíc jako obyčejná příloha ke stažení.
 */
internal fun EmailPopulatingBuilder.attachIcal(icalBytes: ByteArray) {
    withCalendarText(CalendarMethod.REQUEST, icalBytes.decodeToString())
    withAttachment("rezervace.ics", icalBytes, "text/calendar", "Rezervace do kalendáře")
}


class GmailEmailService(
    private val settings: AppSettingsProvider,
    private val appBaseUrl: String,
    private val eventRepository: EventInstanceRepository,
    private val eventSeriesRepository: EventSeriesRepository,
    private val targetResolver: ReservationTargetResolver = ReservationTargetResolver(eventRepository, eventSeriesRepository),
) : EmailService, LectorEmailService, WalletEmailService, ProviderConfirmationEmailService {

    private val logger = KtorSimpleLogger(this::class.jvmName)

    /**
     * Odešle mail a při dočasném odmítnutí to zkusí znovu — viz [SEND_RETRY_DELAYS].
     * Chyba z posledního pokusu propadne ven.
     */
    private suspend fun EmailPopulatingBuilder.sendWithRetry() {
        val email = buildEmail()
        val mailer = settings.current.let { gmailMailer(it.senderEmail, it.gmailAppPassword) }
        SEND_RETRY_DELAYS.forEachIndexed { index, pause ->
            try {
                mailer.sendBlocking(email)
                return
            } catch (e: MailException) {
                if (!e.isTransientSmtpFailure()) throw e
                logger.warn(
                    "SMTP odmítl zprávu dočasně (pokus ${index + 1}/${SEND_RETRY_DELAYS.size + 1}), " +
                        "zkusím znovu za $pause: ${e.fullMessage()}"
                )
                delay(pause)
            }
        }
        mailer.sendBlocking(email)
    }

    /**
     * Název akce pro platební maily. Přihláška na kurz je rezervace na sérii, ne na
     * instanci — hledat ji jen mezi lekcemi znamenalo "Vaše rezervace na akci: null".
     */
    internal suspend fun titleFor(reservation: Reservation): String? =
        targetResolver.resolve(reservation.reference)?.title

    private fun reservationUrl(reservationId: Uuid) = "$appBaseUrl/reservation/$reservationId"

    private fun setupEmail(): EmailPopulatingBuilder {
        val s = settings.current
        return EmailBuilder.startingBlank().from(s.senderDisplayName, s.senderEmail)
    }

    override suspend fun sendReservationConfirmation(
        toEmail: String,
        reservation: Reservation,
        target: ReservationTarget,
        bankAccount: String,
        qrCodeImage: ByteArray?,
        icalBytes: ByteArray,
    ): Either<EmailError.SendReservationConfirmation, Unit> = either { withContext(Dispatchers.IO) { catch({
        val email = setupEmail()
        val s = emailStringsFor(reservation.locale)

        email.addTo(toEmail)

        val eventDate = target.whenLabel()
        email.withSubject(s.reservationConfirmationSubject(target.title, eventDate))

        // Embed QR only if present (bank transfer payment)
        val cid: String? = qrCodeImage?.let { email.embedPaymentQr(it) }

        email.attachIcal(icalBytes)

        val htmlMessage = buildString { appendHTML().html { body {
            h1 { +s.reservationConfirmationHeading }
            p { +s.reservationConfirmationBody(
                eventTitle = target.title,
                eventDate = eventDate,
                contactName = reservation.contactName,
                seatCount = reservation.seatCount,
                totalPrice = reservation.totalPrice,
            ) }
            if (qrCodeImage != null && cid != null) {
                p { +s.reservationPaymentDetails }
                p { +s.reservationPaymentQrPrompt }
                img {
                    src = "cid:$cid"
                    alt = s.reservationQrAlt
                    width = "200"
                    height = "200"
                    attributes["style"] = "background:white;padding:8px;"
                }
                br
                p { +s.reservationBankTransfer(bankAccount, reservation.variableSymbol) }
                p { +s.reservationPaymentProcessingNote }
            } else if (reservation.paymentType == PaymentType.ON_SITE) {
                p { +s.reservationOnSiteNote }
            }
            p { +s.reservationViewLink("$appBaseUrl/reservation/${reservation.id}") }
        } } }

        email.withHTMLText(htmlMessage)
        email.withPlainText(s.reservationHtmlFallback)

        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendReservationConfirmationFailed(e.fullMessage()))
    } } }

    override suspend fun sendCancellationNotice(toEmail: String, eventTitle: String, reservationId: kotlin.uuid.Uuid, locale: String): Either<EmailError.SendCancellation, Unit> = either { withContext(Dispatchers.IO) { catch({
        val s = emailStringsFor(locale)
        val email = setupEmail()
        email.addTo(toEmail)

        val url = "$appBaseUrl/reservation/$reservationId"
        email.withSubject(s.cancellationSubject(eventTitle))
        email.withHTMLText(buildString { appendHTML().html { body {
            p { +s.cancellationBody(eventTitle) }
            p { +s.reservationViewLink(url) }
        } } })
        email.withPlainText(s.cancellationBody(eventTitle) + "\n" + s.reservationViewLink(url))

        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendCancellationFailed(e.fullMessage()))
    } } }

    override suspend fun sendPaymentReceivedConfirmation(reservation: Reservation): Either<EmailError.SendPaymentConfirmation, Unit> = either { withContext(Dispatchers.IO) { catch({
        val s = emailStringsFor(reservation.locale)
        val email = setupEmail()
        email.addTo(reservation.contactEmail)
        email.withSubject(s.paymentReceivedSubject)

        val eventTitle = titleFor(reservation)
        val url = "$appBaseUrl/reservation/${reservation.id}"

        email.withHTMLText(buildString { appendHTML().html { body {
            p { +s.paymentReceivedBody(eventTitle) }
            p { +s.reservationViewLink(url) }
        } } })
        email.withPlainText(s.paymentReceivedBody(eventTitle) + "\n" + s.reservationViewLink(url))

        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendPaymentConfirmationFailed(e.fullMessage()))
    } } }

    override suspend fun sendPaymentNotPaidInFull(
        reservation: Reservation,
        paymentInfo: BankTransaction,
        bankAccount: String,
        qrCodeImage: ByteArray,
    ): Either<EmailError.SendPaymentNotPaidInFull, Unit> = either { withContext(Dispatchers.IO) { catch({
        val s = emailStringsFor(reservation.locale)
        val email = setupEmail()
        email.addTo(reservation.contactEmail)
        email.withSubject(s.partialPaymentSubject)

        val eventTitle = titleFor(reservation)

        val cid = email.embedPaymentQr(qrCodeImage)

        email.withHTMLText(buildString { appendHTML().html { body {
            p { +s.partialPaymentBody(eventTitle) }
            p { +s.partialPaymentAmount(paymentInfo.amount) }
            p { +s.partialPaymentRemaining(reservation.unpaidAmount) }
            p { +s.partialPaymentDetails }
            img {
                src = "cid:$cid"
                alt = s.reservationQrAlt
                width = "200"
                height = "200"
            }
            br
            p { +s.reservationBankTransfer(bankAccount, reservation.variableSymbol) }
            p { +s.reservationViewLink("$appBaseUrl/reservation/${reservation.id}") }
        } } })

        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendPaymentNotPaidInFullFailed(e.fullMessage()))
    } } }

    override suspend fun sendPasswordResetEmail(toEmail: String, resetToken: String): Either<EmailError.SendPasswordReset, Unit> = either { withContext(Dispatchers.IO) { catch({
        val s = emailStringsFor("cs") // TODO: pass locale when interface supports it
        val email = setupEmail()
        email.addTo(toEmail)
        email.withSubject(s.passwordResetSubject)

        email.withHTMLText(buildString { appendHTML().html { body {
            h1 { +s.passwordResetHeading }

            p { +s.passwordResetBody }
            // href před obsahem — viz claim e-mail níž.
            a(href = "$appBaseUrl/reset-password/$resetToken") {
                +s.passwordResetLinkText
            }
        } } })

        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendPasswordResetFailed(e.fullMessage()))
    } } }

    override suspend fun sendReservationClaimEmail(
        toEmail: String,
        reservations: List<MyReservationListItem>,
        claimToken: String,
        locale: String,
    ): Either<EmailError.SendReservationClaim, Unit> = either { withContext(Dispatchers.IO) { catch({
        val s = emailStringsFor(locale)
        val email = setupEmail()
        email.addTo(toEmail)
        email.withSubject(s.reservationClaimSubject)

        email.withHTMLText(buildString { appendHTML().html { body {
            h1 { +s.reservationClaimHeading }

            p { +s.reservationClaimBody(reservations.size) }
            ul {
                reservations.forEach { item ->
                    li { +"${item.eventTitle} — ${item.startDateTime.humanReadable}" }
                }
            }
            a {
                // href musí jít před obsah — streamovací builder atribut po prvním
                // vloženém uzlu odmítne ("already passed to the downstream").
                href = "$appBaseUrl/claim-reservations/$claimToken"
                +s.reservationClaimLinkText
            }
            p { +s.reservationClaimIgnoreNote }
        } } })

        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendReservationClaimFailed(e.fullMessage()))
    } } }

    override suspend fun sendLessonRescheduledNotification(
        reservation: Reservation,
        seriesTitle: String,
        oldDateTime: LocalDateTime,
        newDateTime: LocalDateTime,
    ): Either<EmailError.SendLessonRescheduled, Unit> = either { withContext(Dispatchers.IO) { catch({
        val email = setupEmail()
        val s = emailStringsFor(reservation.locale)
        email.addTo(reservation.contactEmail)
        email.withSubject(s.lessonRescheduledSubject(seriesTitle))
        email.withPlainText(
            s.lessonRescheduledBody(reservation.contactName, seriesTitle, oldDateTime.humanReadable, newDateTime.humanReadable) +
                "\n\n" + s.reservationViewLink(reservationUrl(reservation.id))
        )
        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendLessonRescheduledFailed(e.fullMessage()))
    } } }

    override suspend fun sendLessonCancelledNotification(
        toEmail: String,
        reservationId: Uuid,
        contactName: String,
        seriesTitle: String,
        lessonDateTime: LocalDateTime,
        locale: String,
    ): Either<EmailError.SendLessonCancelled, Unit> = either { withContext(Dispatchers.IO) { catch({
        val email = setupEmail()
        val s = emailStringsFor(locale)
        email.addTo(toEmail)
        email.withSubject(s.lessonCancelledSubject(seriesTitle))
        email.withPlainText(
            s.lessonCancelledBody(contactName, seriesTitle, lessonDateTime.humanReadable) +
                "\n\n" + s.reservationViewLink(reservationUrl(reservationId))
        )
        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendLessonCancelledFailed(e.fullMessage()))
    } } }

    override suspend fun sendRemainingLessonsCancelledNotification(
        toEmail: String,
        reservationId: Uuid,
        contactName: String,
        seriesTitle: String,
        lessonDateTimes: List<LocalDateTime>,
        locale: String,
    ): Either<EmailError.SendLessonCancelled, Unit> = either { withContext(Dispatchers.IO) { catch({
        val email = setupEmail()
        val s = emailStringsFor(locale)
        email.addTo(toEmail)
        email.withSubject(s.remainingLessonsCancelledSubject(seriesTitle))
        email.withPlainText(
            s.remainingLessonsCancelledBody(contactName, seriesTitle, lessonDateTimes.map { it.humanReadable }) +
                "\n\n" + s.reservationViewLink(reservationUrl(reservationId))
        )
        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendLessonCancelledFailed(e.fullMessage()))
    } } }

    override suspend fun sendLectorReservationNotification(
        lectorEmail: String,
        contactName: String,
        contactEmail: String,
        contactPhone: String?,
        seatCount: Int,
        eventTitle: String,
        target: LectorTarget,
        occupiedSpots: Int,
        capacity: Int,
        locale: String,
        link: LecturerLink?,
    ): Either<EmailError.SendLectorReservation, Unit> = either { withContext(Dispatchers.IO) { catch({
        val s = emailStringsFor(locale)
        val email = setupEmail()
        email.addTo(lectorEmail)
        email.withSubject(s.lectorReservationSubject(eventTitle, target))
        val formattedPhone = contactPhone?.let { PhoneNumber.format(it) }
        email.withPlainText(
            lecturerMailText(s.lectorReservationBody(contactName, contactEmail, formattedPhone, seatCount, eventTitle, target, occupiedSpots, capacity), s, link)
        )
        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendLectorReservationFailed(e.fullMessage()))
    } } }

    override suspend fun sendLectorCancellationNotification(
        lectorEmail: String,
        contactName: String,
        eventTitle: String,
        target: LectorTarget,
        seatCount: Int,
        occupiedSpots: Int,
        capacity: Int,
        locale: String,
        link: LecturerLink?,
    ): Either<EmailError.SendLectorCancellation, Unit> = either { withContext(Dispatchers.IO) { catch({
        val s = emailStringsFor(locale)
        val email = setupEmail()
        email.addTo(lectorEmail)
        email.withSubject(s.lectorCancellationSubject(eventTitle, target))
        email.withPlainText(lecturerMailText(s.lectorCancellationBody(contactName, eventTitle, target, seatCount, occupiedSpots, capacity), s, link))
        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendLectorCancellationFailed(e.fullMessage()))
    } } }

    override suspend fun sendLessonOptOutNotice(
        toEmail: String,
        reservationId: Uuid,
        eventTitle: String,
        lessonDate: kotlinx.datetime.LocalDate,
        isLateCancellation: Boolean,
        locale: String,
    ): Either<EmailError.SendCancellation, Unit> = either { withContext(Dispatchers.IO) { catch({
        val s = emailStringsFor(locale)
        val email = setupEmail()
        email.addTo(toEmail)
        email.withSubject(s.lessonOptOutSubject(eventTitle))
        email.withPlainText(
            s.lessonOptOutBody(eventTitle, lessonDate, isLateCancellation) +
                "\n\n" + s.reservationViewLink(reservationUrl(reservationId))
        )
        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendCancellationFailed(e.fullMessage()))
    } } }

    override suspend fun sendLectorLessonOptOutNotification(
        lectorEmail: String,
        contactName: String,
        eventTitle: String,
        lessonDate: kotlinx.datetime.LocalDate,
        isLateCancellation: Boolean,
        occupiedSpots: Int,
        capacity: Int,
        locale: String,
        link: LecturerLink?,
    ): Either<EmailError.SendLectorCancellation, Unit> = either { withContext(Dispatchers.IO) { catch({
        val s = emailStringsFor(locale)
        val email = setupEmail()
        email.addTo(lectorEmail)
        email.withSubject(s.lectorLessonOptOutSubject(eventTitle))
        email.withPlainText(
            lecturerMailText(s.lectorLessonOptOutBody(contactName, eventTitle, lessonDate, isLateCancellation, occupiedSpots, capacity), s, link)
        )
        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendLectorCancellationFailed(e.fullMessage()))
    } } }

    /** Lektorský mail mimo rezervace — česky, viz [LectorEmailService]. */
    private suspend fun sendLectorNotice(
        lectorEmail: String,
        subject: String,
        body: String,
        link: LecturerLink,
    ): Either<EmailError.SendLectorNotice, Unit> = either { withContext(Dispatchers.IO) { catch({
        val email = setupEmail()
        email.addTo(lectorEmail)
        email.withSubject(subject)
        email.withPlainText(lecturerMailText(body, CsEmailStrings, link))
        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendLectorNoticeFailed(e.fullMessage()))
    } } }

    override suspend fun sendLectorAssigned(lectorEmail: String, assignment: LectorAssignment, link: LecturerLink) =
        sendLectorNotice(lectorEmail, CsEmailStrings.lectorAssignedSubject(assignment), CsEmailStrings.lectorAssignedBody(assignment), link)

    override suspend fun sendLectorLessonRescheduled(
        lectorEmail: String, title: String, courseTitle: String?, oldStart: LocalDateTime, newStart: LocalDateTime,
        newEnd: LocalDateTime, occupiedSpots: Int, capacity: Int, link: LecturerLink,
    ) = sendLectorNotice(
        lectorEmail,
        CsEmailStrings.lectorLessonRescheduledSubject(title, newStart),
        CsEmailStrings.lectorLessonRescheduledBody(title, courseTitle, oldStart, newStart, newEnd, occupiedSpots, capacity),
        link,
    )

    override suspend fun sendLectorLessonCancelled(
        lectorEmail: String, title: String, courseTitle: String?, start: LocalDateTime, end: LocalDateTime, link: LecturerLink,
    ) = sendLectorNotice(
        lectorEmail,
        CsEmailStrings.lectorLessonCancelledSubject(title, start),
        CsEmailStrings.lectorLessonCancelledBody(title, courseTitle, start, end),
        link,
    )

    override suspend fun sendLectorCourseCancelled(
        lectorEmail: String, title: String, cancelledLessons: List<LocalDateTime>, link: LecturerLink,
    ) = sendLectorNotice(
        lectorEmail,
        CsEmailStrings.lectorCourseCancelledSubject(title),
        CsEmailStrings.lectorCourseCancelledBody(title, cancelledLessons),
        link,
    )

    override suspend fun sendWalletCredited(
        toEmail: String,
        walletCode: String,
        creditedAmount: Double,
        newBalance: Double,
        resetMonth: Int,
        resetDay: Int,
        locale: String,
    ): Either<EmailError.SendWallet, Unit> = either { withContext(Dispatchers.IO) { catch({
        val strings = emailStringsFor(locale)
        val resetDate = "%02d. %02d.".format(resetDay, resetMonth)
        val walletLink = "$appBaseUrl/wallet/$walletCode"
        val email = setupEmail()
        email.addTo(toEmail)
        email.withSubject(strings.walletCreditedSubject("%.0f".format(creditedAmount)))
        email.withHTMLText(strings.walletCreditedBody(walletCode, "%.0f".format(creditedAmount), "%.0f".format(newBalance), resetDate, walletLink))
        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendWalletFailed(e.fullMessage()))
    } } }

    override suspend fun sendWalletApplied(
        toEmail: String,
        walletCode: String,
        deductedAmount: Double,
        remainingBalance: Double,
        locale: String,
    ): Either<EmailError.SendWallet, Unit> = either { withContext(Dispatchers.IO) { catch({
        val strings = emailStringsFor(locale)
        val walletLink = "$appBaseUrl/wallet/$walletCode"
        val email = setupEmail()
        email.addTo(toEmail)
        email.withSubject(strings.walletAppliedSubject())
        email.withHTMLText(strings.walletAppliedBody(walletCode, "%.0f".format(deductedAmount), "%.0f".format(remainingBalance), walletLink))
        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendWalletFailed(e.fullMessage()))
    } } }

    override suspend fun sendWalletResetWarning(
        toEmail: String,
        walletCode: String,
        currentBalance: Double,
        resetMonth: Int,
        resetDay: Int,
        locale: String,
    ): Either<EmailError.SendWallet, Unit> = either { withContext(Dispatchers.IO) { catch({
        val strings = emailStringsFor(locale)
        val resetDate = "%02d. %02d.".format(resetDay, resetMonth)
        val walletLink = "$appBaseUrl/wallet/$walletCode"
        val email = setupEmail()
        email.addTo(toEmail)
        email.withSubject(strings.walletResetWarningSubject(resetDate))
        email.withHTMLText(strings.walletResetWarningBody("%.0f".format(currentBalance), walletCode, resetDate, walletLink))
        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendWalletFailed(e.fullMessage()))
    } } }

    override suspend fun sendWaitlistConfirmation(
        toEmail: String,
        eventTitle: String,
        contactName: String,
        reservationId: Uuid,
        locale: String,
    ): Either<EmailError.SendWaitlistConfirmation, Unit> = either { withContext(Dispatchers.IO) { catch({
        val s = emailStringsFor(locale)
        val email = setupEmail()
        email.addTo(toEmail)
        email.withSubject(s.waitlistConfirmationSubject(eventTitle))
        val url = "$appBaseUrl/reservation/$reservationId"
        email.withHTMLText(buildString { appendHTML().html { body {
            h1 { +s.waitlistConfirmationHeading }
            p { +s.waitlistConfirmationBody(eventTitle, contactName) }
            p { +s.reservationViewLink(url) }
        } } })
        email.withPlainText(s.waitlistConfirmationBody(eventTitle, contactName) + "\n" + s.reservationViewLink(url))
        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendWaitlistConfirmationFailed(e.fullMessage()))
    } } }

    override suspend fun sendWaitlistPromotion(
        toEmail: String,
        reservation: Reservation,
        target: ReservationTarget,
        bankAccount: String,
        qrCodeImage: ByteArray?,
        icalBytes: ByteArray,
    ): Either<EmailError.SendWaitlistPromotion, Unit> = either { withContext(Dispatchers.IO) { catch({
        val email = setupEmail()
        val s = emailStringsFor(reservation.locale)
        email.addTo(toEmail)
        val eventDate = target.whenLabel()
        email.withSubject(s.waitlistPromotionSubject(target.title, eventDate))

        val cid: String? = qrCodeImage?.let { email.embedPaymentQr(it) }
        email.attachIcal(icalBytes)

        val htmlMessage = buildString { appendHTML().html { body {
            h1 { +s.waitlistPromotionHeading }
            p { +s.waitlistPromotionIntro(reservation.contactName, target.title) }
            p { +s.reservationConfirmationBody(
                eventTitle = target.title,
                eventDate = eventDate,
                contactName = reservation.contactName,
                seatCount = reservation.seatCount,
                totalPrice = reservation.totalPrice,
            ) }
            if (qrCodeImage != null && cid != null) {
                p { +s.reservationPaymentQrPrompt }
                img { src = "cid:$cid"; alt = s.reservationQrAlt; width = "200"; height = "200"; attributes["style"] = "background:white;padding:8px;" }
                br
                p { +s.reservationBankTransfer(bankAccount, reservation.variableSymbol) }
                p { +s.reservationPaymentProcessingNote }
            } else if (reservation.paymentType == PaymentType.ON_SITE) {
                p { +s.reservationOnSiteNote }
            }
            p { +s.reservationViewLink("$appBaseUrl/reservation/${reservation.id}") }
        } } }
        email.withHTMLText(htmlMessage)
        email.withPlainText(s.reservationHtmlFallback)
        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendWaitlistPromotionFailed(e.fullMessage()))
    } } }

    // --- ProviderConfirmationEmailService ------------------------------------

    override suspend fun sendAwaitingProviderConfirmation(
        reservation: Reservation,
        target: ReservationTarget,
    ): Either<EmailError.SendProviderConfirmation, Unit> = either { withContext(Dispatchers.IO) { catch({
        val s = emailStringsFor(reservation.locale)
        val email = setupEmail()
        email.addTo(reservation.contactEmail)
        val term = target.whenLabel()
        email.withSubject(s.awaitingConfirmationSubject(target.title, term))
        val text = s.awaitingConfirmationBody(reservation.contactName, target.title, term, reservation.seatCount, reservation.totalPrice)
        val link = s.reservationViewLink(reservationUrl(reservation.id))
        email.withHTMLText(buildString { appendHTML().html { body {
            h1 { +s.awaitingConfirmationHeading }
            textParagraphs(text)
            p { +link }
        } } })
        email.withPlainText("$text\n\n$link")
        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendProviderConfirmationFailed(e.fullMessage()))
    } } }

    override suspend fun sendProviderConfirmationRequest(
        toEmail: String,
        reservation: Reservation,
        target: ReservationTarget,
        confirmUrl: String,
    ): Either<EmailError.SendProviderConfirmation, Unit> = either { withContext(Dispatchers.IO) { catch({
        val s = CsEmailStrings
        val email = setupEmail()
        email.addTo(toEmail)
        val term = target.whenLabel()
        email.withSubject(s.confirmationRequestSubject(target.title, term))
        val intro = s.confirmationRequestIntro(target.title, term)
        val contact = contactLines(reservation)
        val details = listOf(s.confirmationRequestSeats(reservation.seatCount)) +
            customFieldLines(target, reservation, s)
        val payment = s.paymentStateLine(paymentStateOf(reservation), reservation.unpaidAmount, ProviderConfirmation.State.PENDING)
        email.withHTMLText(buildString { appendHTML().html { body {
            textParagraphs(intro)
            p {
                strong { +s.confirmationRequestContactHeading }
                contact.forEach { br; +it }
            }
            textLines(details)
            p { strong { +payment } }
            p {
                a(href = confirmUrl) {
                    attributes["style"] = CONFIRM_BUTTON_STYLE
                    +s.confirmationRequestButton
                }
            }
            p { attributes["style"] = "color:#6b7280;font-size:0.9em"; +s.confirmationRequestNote }
        } } })
        email.withPlainText(
            listOf(
                intro,
                (listOf(s.confirmationRequestContactHeading) + contact).joinToString("\n"),
                details.joinToString("\n"),
                payment,
                "${s.confirmationRequestButton}: $confirmUrl",
                s.confirmationRequestNote,
            ).joinToString("\n\n")
        )
        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendProviderConfirmationFailed(e.fullMessage()))
    } } }

    override suspend fun sendProviderConfirmationResult(
        toEmail: String,
        reservation: Reservation,
        target: ReservationTarget,
        confirmation: ProviderConfirmation,
    ): Either<EmailError.SendProviderConfirmation, Unit> = either { withContext(Dispatchers.IO) { catch({
        val s = CsEmailStrings
        val email = setupEmail()
        email.addTo(toEmail)
        val term = target.whenLabel()
        val confirmed = confirmation.state == ProviderConfirmation.State.CONFIRMED
        email.withSubject(s.confirmationResultSubject(confirmed, target.title, term, reservation.contactName))
        val parts = buildList {
            add(s.confirmationResultIntro(confirmed, confirmation.resolvedBy.orEmpty(), confirmation.resolvedByAdmin, target.title, term))
            if (!confirmed) add(s.confirmationResultDeclinedNote)
            add(
                s.confirmationResultContact(
                    reservation.contactName,
                    reservation.contactEmail,
                    reservation.contactPhone?.takeIf { it.isNotBlank() }?.let { PhoneNumber.format(it) },
                    reservation.seatCount,
                )
            )
            customFieldLines(target, reservation, s).takeIf { it.isNotEmpty() }?.let { add(it.joinToString("\n")) }
            add(s.paymentStateLine(paymentStateOf(reservation), reservation.unpaidAmount, confirmation.state))
            reservation.variableSymbol?.let { vs ->
                add(s.confirmationResultAdminLink("$appBaseUrl/admin/reservations?search=$vs"))
            }
        }
        email.withHTMLText(buildString { appendHTML().html { body { parts.forEach { textParagraphs(it) } } } })
        email.withPlainText(parts.joinToString("\n\n"))
        email.sendWithRetry()
    }) { e: MailException ->
        raise(EmailError.SendProviderConfirmationFailed(e.fullMessage()))
    } } }

    private fun contactLines(reservation: Reservation): List<String> = listOfNotNull(
        reservation.contactName,
        reservation.contactEmail,
        reservation.contactPhone?.takeIf { it.isNotBlank() }?.let { PhoneNumber.format(it) },
    )
}

private const val CONFIRM_BUTTON_STYLE =
    "display:inline-block;background:#f25200;color:#ffffff;text-decoration:none;font-weight:bold;" +
        "padding:12px 24px;border-radius:8px"

/** Text s prázdnými řádky jako odstavce, jednotlivé řádky zalomené — HTML by je jinak slilo. */
private fun FlowContent.textParagraphs(text: String) {
    text.split("\n\n").forEach { paragraph -> textLines(paragraph.split("\n")) }
}

private fun FlowContent.textLines(lines: List<String>) {
    if (lines.isEmpty()) return
    p {
        lines.forEachIndexed { index, line ->
            if (index > 0) br
            +line
        }
    }
}

/**
 * Vyplněná vlastní pole („Děti: Anička 3 roky“) v pořadí z formuláře. Prázdná
 * se vynechají — v mailu chůvě by jen překážela.
 */
internal fun customFieldLines(target: ReservationTarget, reservation: Reservation, s: EmailStrings): List<String> =
    target.customFields.mapNotNull { field ->
        val text = when (val value = reservation.customValues[field.key]) {
            null -> null
            is TextValue -> value.value.trim().takeIf { it.isNotEmpty() }
            is NumberValue -> value.value.let { if (it % 1f == 0f) it.toLong().toString() else it.toString() }
            is BooleanValue -> if (value.value) s.yes else s.no
            is TimeRangeValue -> "${value.from.hourMinute}\u2013${value.to.hourMinute}"
        }
        text?.let { "${field.label}: $it" }
    }

class ConsoleEmailService : EmailService, LectorEmailService, WalletEmailService, ProviderConfirmationEmailService {
    override suspend fun sendReservationConfirmation(
        toEmail: String,
        reservation: Reservation,
        target: ReservationTarget,
        bankAccount: String,
        qrCodeImage: ByteArray?,
        icalBytes: ByteArray,
    ): Either<EmailError.SendReservationConfirmation, Unit> {
        println("📧 [MOCK EMAIL] Rezervace na: $toEmail | Akce: ${target.title} | QR: ${qrCodeImage != null}")
        return Unit.right()
    }

    override suspend fun sendCancellationNotice(
        toEmail: String,
        eventTitle: String,
        reservationId: kotlin.uuid.Uuid,
        locale: String,
    ): Either<EmailError.SendCancellation, Unit> {
        println("📧 [MOCK EMAIL] Odesílám storno na: $toEmail | Akce: $eventTitle | Rezervace: $reservationId")
        return Unit.right()
    }

    override suspend fun sendPaymentReceivedConfirmation(
        reservation: Reservation
    ): Either<EmailError.SendPaymentConfirmation, Unit> {
        println("📧 [MOCK EMAIL] Potvrzení platby pro: ${reservation.contactEmail}")
        return Unit.right()
    }

    override suspend fun sendPaymentNotPaidInFull(
        reservation: Reservation,
        paymentInfo: BankTransaction,
        bankAccount: String,
        qrCodeImage: ByteArray
    ): Either<EmailError.SendPaymentNotPaidInFull, Unit> {
        println("📧 [MOCK EMAIL] Nedoplatek pro: ${reservation.contactEmail}")
        return Unit.right()
    }

    override suspend fun sendPasswordResetEmail(
        toEmail: String,
        resetToken: String
    ): Either<EmailError.SendPasswordReset, Unit> {
        println("📧 [MOCK EMAIL] Odesílám reset hesla na: $toEmail")
        return Unit.right()
    }

    override suspend fun sendReservationClaimEmail(
        toEmail: String,
        reservations: List<MyReservationListItem>,
        claimToken: String,
        locale: String,
    ): Either<EmailError.SendReservationClaim, Unit> {
        println("📧 [MOCK EMAIL] Přidání ${reservations.size} rezervací k účtu: $toEmail")
        println("   👉 /claim-reservations/$claimToken")
        return Unit.right()
    }

    override suspend fun sendLessonRescheduledNotification(
        reservation: Reservation, seriesTitle: String,
        oldDateTime: LocalDateTime, newDateTime: LocalDateTime,
    ): Either<EmailError.SendLessonRescheduled, Unit> {
        println("📧 [MOCK] Lekce přeplánována: $seriesTitle | ${reservation.contactEmail} | ${oldDateTime} → ${newDateTime}")
        return Unit.right()
    }

    override suspend fun sendLessonCancelledNotification(
        toEmail: String, reservationId: Uuid, contactName: String, seriesTitle: String,
        lessonDateTime: LocalDateTime, locale: String,
    ): Either<EmailError.SendLessonCancelled, Unit> {
        println("📧 [MOCK] Lekce zrušena: $seriesTitle | $toEmail | $lessonDateTime")
        return Unit.right()
    }

    override suspend fun sendRemainingLessonsCancelledNotification(
        toEmail: String, reservationId: Uuid, contactName: String, seriesTitle: String,
        lessonDateTimes: List<LocalDateTime>, locale: String,
    ): Either<EmailError.SendLessonCancelled, Unit> {
        println("📧 [MOCK] Zbytek kurzu zrušen: $seriesTitle | $toEmail | ${lessonDateTimes.size} lekcí")
        return Unit.right()
    }

    override suspend fun sendLectorReservationNotification(
        lectorEmail: String, contactName: String, contactEmail: String, contactPhone: String?,
        seatCount: Int, eventTitle: String, target: LectorTarget, occupiedSpots: Int, capacity: Int, locale: String,
        link: LecturerLink?,
    ): Either<EmailError.SendLectorReservation, Unit> {
        println("[LECTOR EMAIL] To: $lectorEmail | New booking for '$eventTitle' ($target) | Customer: $contactName ($contactEmail${if (contactPhone != null) ", ${PhoneNumber.format(contactPhone)}" else ""}) | Seats: $seatCount | Occupancy: $occupiedSpots/$capacity")
        return Unit.right()
    }

    override suspend fun sendLectorCancellationNotification(
        lectorEmail: String, contactName: String, eventTitle: String, target: LectorTarget,
        seatCount: Int, occupiedSpots: Int, capacity: Int, locale: String,
        link: LecturerLink?,
    ): Either<EmailError.SendLectorCancellation, Unit> {
        println("[LECTOR EMAIL] To: $lectorEmail | Cancelled booking for '$eventTitle' ($target) | Customer: $contactName | Freed: $seatCount | Occupancy: $occupiedSpots/$capacity")
        return Unit.right()
    }

    override suspend fun sendLessonOptOutNotice(
        toEmail: String,
        reservationId: Uuid,
        eventTitle: String,
        lessonDate: kotlinx.datetime.LocalDate,
        isLateCancellation: Boolean,
        locale: String,
    ): Either<EmailError.SendCancellation, Unit> {
        println("📧 [MOCK] Lesson opt-out → $toEmail | $eventTitle | $lessonDate | late=$isLateCancellation")
        return Unit.right()
    }

    override suspend fun sendLectorLessonOptOutNotification(
        lectorEmail: String,
        contactName: String,
        eventTitle: String,
        lessonDate: kotlinx.datetime.LocalDate,
        isLateCancellation: Boolean,
        occupiedSpots: Int,
        capacity: Int,
        locale: String,
        link: LecturerLink?,
    ): Either<EmailError.SendLectorCancellation, Unit> {
        println("📧 [MOCK] Lector lesson opt-out → $lectorEmail | $contactName | $eventTitle | $lessonDate | Occupancy: $occupiedSpots/$capacity")
        return Unit.right()
    }

    override suspend fun sendLectorAssigned(lectorEmail: String, assignment: LectorAssignment, link: LecturerLink): Either<EmailError.SendLectorNotice, Unit> {
        println("📧 [MOCK] Lector assigned → $lectorEmail | ${assignment.title} | ${link.url}")
        return Unit.right()
    }

    override suspend fun sendLectorLessonRescheduled(
        lectorEmail: String, title: String, courseTitle: String?, oldStart: LocalDateTime, newStart: LocalDateTime,
        newEnd: LocalDateTime, occupiedSpots: Int, capacity: Int, link: LecturerLink,
    ): Either<EmailError.SendLectorNotice, Unit> {
        println("📧 [MOCK] Lector lesson moved → $lectorEmail | $title | $oldStart → $newStart | ${link.url}")
        return Unit.right()
    }

    override suspend fun sendLectorLessonCancelled(
        lectorEmail: String, title: String, courseTitle: String?, start: LocalDateTime, end: LocalDateTime, link: LecturerLink,
    ): Either<EmailError.SendLectorNotice, Unit> {
        println("📧 [MOCK] Lector lesson cancelled → $lectorEmail | $title | $start | ${link.url}")
        return Unit.right()
    }

    override suspend fun sendLectorCourseCancelled(
        lectorEmail: String, title: String, cancelledLessons: List<LocalDateTime>, link: LecturerLink,
    ): Either<EmailError.SendLectorNotice, Unit> {
        println("📧 [MOCK] Lector course cancelled → $lectorEmail | $title | ${cancelledLessons.size} lekcí | ${link.url}")
        return Unit.right()
    }

    override suspend fun sendWalletCredited(
        toEmail: String, walletCode: String, creditedAmount: Double,
        newBalance: Double, resetMonth: Int, resetDay: Int, locale: String,
    ): Either<EmailError.SendWallet, Unit> {
        println("[EMAIL] Wallet credited: $walletCode +$creditedAmount → balance: $newBalance")
        return Unit.right()
    }

    override suspend fun sendWalletApplied(
        toEmail: String, walletCode: String, deductedAmount: Double, remainingBalance: Double, locale: String,
    ): Either<EmailError.SendWallet, Unit> {
        println("[EMAIL] Wallet applied: $walletCode -$deductedAmount remaining: $remainingBalance")
        return Unit.right()
    }

    override suspend fun sendWalletResetWarning(
        toEmail: String, walletCode: String, currentBalance: Double,
        resetMonth: Int, resetDay: Int, locale: String,
    ): Either<EmailError.SendWallet, Unit> {
        println("[EMAIL] Wallet reset warning: $walletCode balance: $currentBalance")
        return Unit.right()
    }

    override suspend fun sendWaitlistConfirmation(toEmail: String, eventTitle: String, contactName: String, reservationId: Uuid, locale: String): Either<EmailError.SendWaitlistConfirmation, Unit> {
        println("📧 [MOCK] Waitlist confirmation → $toEmail | $eventTitle")
        return Unit.right()
    }

    override suspend fun sendWaitlistPromotion(toEmail: String, reservation: Reservation, target: ReservationTarget, bankAccount: String, qrCodeImage: ByteArray?, icalBytes: ByteArray): Either<EmailError.SendWaitlistPromotion, Unit> {
        println("📧 [MOCK] Waitlist promotion → $toEmail | ${target.title}")
        return Unit.right()
    }

    override suspend fun sendAwaitingProviderConfirmation(reservation: Reservation, target: ReservationTarget): Either<EmailError.SendProviderConfirmation, Unit> {
        println("📧 [MOCK] Awaiting provider confirmation → ${reservation.contactEmail} | ${target.title}")
        return Unit.right()
    }

    override suspend fun sendProviderConfirmationRequest(toEmail: String, reservation: Reservation, target: ReservationTarget, confirmUrl: String): Either<EmailError.SendProviderConfirmation, Unit> {
        println("📧 [MOCK] Provider confirmation request → $toEmail | ${target.title} | $confirmUrl")
        return Unit.right()
    }

    override suspend fun sendProviderConfirmationResult(toEmail: String, reservation: Reservation, target: ReservationTarget, confirmation: ProviderConfirmation): Either<EmailError.SendProviderConfirmation, Unit> {
        println("📧 [MOCK] Provider confirmation result → $toEmail | ${target.title} | ${confirmation.state}")
        return Unit.right()
    }
}

/**
 * Text lektorského mailu s odkazem na lekci/kurz. Pozvánku mail vysvětlí — jinak
 * by lektor nevěděl, proč ho odkaz posílá k přihlášení.
 */
internal fun lecturerMailText(body: String, strings: EmailStrings, link: LecturerLink?): String = buildString {
    append(body)
    if (link == null) return@buildString
    append("\n\n").append(strings.lectorDetailLink(link.url))
    if (link.isInvite) append("\n").append(strings.lectorInviteNote)
}

/** Kdy cíl rezervace je, pro e-maily: u úseku i s koncem („20.10.2026 9:00–11:30“). */
internal fun ReservationTarget.whenLabel(): String = when (this) {
    is ReservationTarget.Slot -> "${startDateTime.humanReadable}\u2013${endDateTime.time.hourMinute}"
    is ReservationTarget.Instance, is ReservationTarget.Series -> startDateTime.humanReadable
}
