package cz.svitaninymburk.projects.reservations.service

import arrow.core.Either
import cz.svitaninymburk.projects.reservations.bank.BankTransaction
import cz.svitaninymburk.projects.reservations.error.EmailError
import cz.svitaninymburk.projects.reservations.i18n.LectorAssignment
import cz.svitaninymburk.projects.reservations.i18n.LectorTarget
import cz.svitaninymburk.projects.reservations.reservation.MyReservationListItem
import cz.svitaninymburk.projects.reservations.reservation.ProviderConfirmation
import cz.svitaninymburk.projects.reservations.reservation.Reservation
import cz.svitaninymburk.projects.reservations.reservation.ReservationTarget
import dev.kilua.rpc.annotations.RpcService
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.uuid.Uuid

@RpcService
interface EmailService {
    suspend fun sendReservationConfirmation(
        toEmail: String,
        reservation: Reservation,
        target: ReservationTarget,
        bankAccount: String,
        qrCodeImage: ByteArray?,
        icalBytes: ByteArray,
    ): Either<EmailError.SendReservationConfirmation, Unit>

    suspend fun sendCancellationNotice(toEmail: String, eventTitle: String, reservationId: Uuid, locale: String): Either<EmailError.SendCancellation, Unit>

    suspend fun sendPaymentReceivedConfirmation(reservation: Reservation): Either<EmailError.SendPaymentConfirmation, Unit>
    suspend fun sendPaymentNotPaidInFull(reservation: Reservation, paymentInfo: BankTransaction, bankAccount: String, qrCodeImage: ByteArray): Either<EmailError.SendPaymentNotPaidInFull, Unit>

    suspend fun sendPasswordResetEmail(toEmail: String, resetToken: String) : Either<EmailError.SendPasswordReset, Unit>

    /**
     * Odkaz, kterým si uživatel potvrdí, že mu patří schránka, a tím připíše rezervace
     * bez účtu ke svému účtu. Chodí vždy na adresu účtu — proto v něm smí být i výpis
     * rezervací, který se v aplikaci před potvrzením neukazuje.
     */
    suspend fun sendReservationClaimEmail(
        toEmail: String,
        reservations: List<MyReservationListItem>,
        claimToken: String,
        locale: String,
    ): Either<EmailError.SendReservationClaim, Unit>

    suspend fun sendLessonRescheduledNotification(
        reservation: Reservation,
        seriesTitle: String,
        oldDateTime: LocalDateTime,
        newDateTime: LocalDateTime,
    ): Either<EmailError.SendLessonRescheduled, Unit>

    suspend fun sendLessonCancelledNotification(
        toEmail: String,
        reservationId: Uuid,
        contactName: String,
        seriesTitle: String,
        lessonDateTime: LocalDateTime,
        locale: String,
    ): Either<EmailError.SendLessonCancelled, Unit>

    /**
     * Kurz zrušený v půlce: zbývající lekce se nekonají, zápis na kurz ale platí
     * dál. Jeden mail za všechny lekce místo jednoho za každou.
     */
    suspend fun sendRemainingLessonsCancelledNotification(
        toEmail: String,
        reservationId: Uuid,
        contactName: String,
        seriesTitle: String,
        lessonDateTimes: List<LocalDateTime>,
        locale: String,
    ): Either<EmailError.SendLessonCancelled, Unit>

    suspend fun sendLessonOptOutNotice(
        toEmail: String,
        reservationId: Uuid,
        eventTitle: String,
        lessonDate: LocalDate,
        isLateCancellation: Boolean,
        locale: String,
    ): Either<EmailError.SendCancellation, Unit>

    suspend fun sendWaitlistConfirmation(
        toEmail: String,
        eventTitle: String,
        contactName: String,
        reservationId: Uuid,
        locale: String,
    ): Either<EmailError.SendWaitlistConfirmation, Unit>

    suspend fun sendWaitlistPromotion(
        toEmail: String,
        reservation: Reservation,
        target: ReservationTarget,
        bankAccount: String,
        qrCodeImage: ByteArray?,
        icalBytes: ByteArray,
    ): Either<EmailError.SendWaitlistPromotion, Unit>

}

/**
 * Odkaz z lektorského mailu na lekci nebo kurz. [isInvite] = nese pozvánku
 * (adresa ještě není připojená k žádnému účtu) — mail pak vysvětlí, k čemu je.
 */
data class LecturerLink(val url: String, val isInvite: Boolean)

interface LectorEmailService {
    suspend fun sendLectorReservationNotification(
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
    ): Either<EmailError.SendLectorReservation, Unit>

    suspend fun sendLectorCancellationNotification(
        lectorEmail: String,
        contactName: String,
        eventTitle: String,
        target: LectorTarget,
        seatCount: Int,
        occupiedSpots: Int,
        capacity: Int,
        locale: String,
        link: LecturerLink?,
    ): Either<EmailError.SendLectorCancellation, Unit>

    suspend fun sendLectorLessonOptOutNotification(
        lectorEmail: String,
        contactName: String,
        eventTitle: String,
        lessonDate: LocalDate,
        isLateCancellation: Boolean,
        occupiedSpots: Int,
        capacity: Int,
        locale: String,
        link: LecturerLink?,
    ): Either<EmailError.SendLectorCancellation, Unit>

    // Maily mimo rezervace nemají zákazníka, podle jehož jazyka by se psaly — jdou česky.

    /** Lektor byl uvedený u zveřejněné akce nebo kurzu. */
    suspend fun sendLectorAssigned(
        lectorEmail: String,
        assignment: LectorAssignment,
        link: LecturerLink,
    ): Either<EmailError.SendLectorNotice, Unit>

    suspend fun sendLectorLessonRescheduled(
        lectorEmail: String,
        title: String,
        courseTitle: String?,
        oldStart: LocalDateTime,
        newStart: LocalDateTime,
        newEnd: LocalDateTime,
        occupiedSpots: Int,
        capacity: Int,
        link: LecturerLink,
    ): Either<EmailError.SendLectorNotice, Unit>

    suspend fun sendLectorLessonCancelled(
        lectorEmail: String,
        title: String,
        courseTitle: String?,
        start: LocalDateTime,
        end: LocalDateTime,
        link: LecturerLink,
    ): Either<EmailError.SendLectorNotice, Unit>

    suspend fun sendLectorCourseCancelled(
        lectorEmail: String,
        title: String,
        cancelledLessons: List<LocalDateTime>,
        link: LecturerLink,
    ): Either<EmailError.SendLectorNotice, Unit>
}

/**
 * Maily kolem potvrzení rezervace poskytovatelem (hlídání), viz `ProviderConfirmationService`.
 * Zákazníkovi v jeho jazyce; chůvě a centru česky, stejně jako lektorské maily mimo rezervace.
 */
interface ProviderConfirmationEmailService {
    /** Zákazníkovi: žádost přijata, čeká na potvrzení — bez platebních údajů. */
    suspend fun sendAwaitingProviderConfirmation(
        reservation: Reservation,
        target: ReservationTarget,
    ): Either<EmailError.SendProviderConfirmation, Unit>

    /** Poskytovateli: podrobnosti, stav platby a odkaz na stránku s potvrzením. */
    suspend fun sendProviderConfirmationRequest(
        toEmail: String,
        reservation: Reservation,
        target: ReservationTarget,
        confirmUrl: String,
    ): Either<EmailError.SendProviderConfirmation, Unit>

    /** Centru: poskytovatel potvrdil (nebo za něj admin), nebo dal „Nemůžu“. */
    suspend fun sendProviderConfirmationResult(
        toEmail: String,
        reservation: Reservation,
        target: ReservationTarget,
        confirmation: ProviderConfirmation,
    ): Either<EmailError.SendProviderConfirmation, Unit>
}

interface WalletEmailService {
    suspend fun sendWalletCredited(
        toEmail: String,
        walletCode: String,
        creditedAmount: Double,
        newBalance: Double,
        resetMonth: Int,
        resetDay: Int,
        locale: String,
    ): Either<EmailError.SendWallet, Unit>

    suspend fun sendWalletApplied(
        toEmail: String,
        walletCode: String,
        deductedAmount: Double,
        remainingBalance: Double,
        locale: String,
    ): Either<EmailError.SendWallet, Unit>

    suspend fun sendWalletResetWarning(
        toEmail: String,
        walletCode: String,
        currentBalance: Double,
        resetMonth: Int,
        resetDay: Int,
        locale: String,
    ): Either<EmailError.SendWallet, Unit>
}