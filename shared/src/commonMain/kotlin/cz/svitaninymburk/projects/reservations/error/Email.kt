package cz.svitaninymburk.projects.reservations.error

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable


@Serializable @SerialName("email") sealed interface EmailError : AppError {
    @Serializable @SerialName("reservation_confirmation") sealed interface SendReservationConfirmation: EmailError
    @Serializable @SerialName("cancellation") sealed interface SendCancellation: EmailError
    @Serializable @SerialName("payment_confirmation") sealed interface SendPaymentConfirmation : EmailError
    @Serializable @SerialName("payment_not_paid_in_full") sealed interface SendPaymentNotPaidInFull : EmailError
    @Serializable @SerialName("password_reset") sealed interface SendPasswordReset : EmailError
    @Serializable @SerialName("lesson_rescheduled") sealed interface SendLessonRescheduled : EmailError
    @Serializable @SerialName("lesson_cancelled") sealed interface SendLessonCancelled : EmailError
    @Serializable @SerialName("lector_reservation") sealed interface SendLectorReservation : EmailError
    @Serializable @SerialName("lector_cancellation") sealed interface SendLectorCancellation : EmailError
    @Serializable @SerialName("send_wallet") sealed interface SendWallet : EmailError
    @Serializable @SerialName("waitlist_confirmation") sealed interface SendWaitlistConfirmation : EmailError
    @Serializable @SerialName("waitlist_promotion") sealed interface SendWaitlistPromotion : EmailError
    @Serializable @SerialName("reservation_claim") sealed interface SendReservationClaim : EmailError
    /** Mail lektorovi mimo rezervace: přiřazení, přesun a zrušení lekce nebo kurzu. */
    @Serializable @SerialName("lector_notice") sealed interface SendLectorNotice : EmailError
    /** Potvrzování rezervace poskytovatelem (hlídání): čeká na potvrzení, žádost chůvě, výsledek centru. */
    @Serializable @SerialName("provider_confirmation") sealed interface SendProviderConfirmation : EmailError

    @Serializable data class SendReservationConfirmationFailed(val message: String) : SendReservationConfirmation
    @Serializable data class SendCancellationFailed(val message: String) : SendCancellation
    @Serializable data class SendPaymentConfirmationFailed(val message: String) : SendPaymentConfirmation
    @Serializable data class SendPaymentNotPaidInFullFailed(val message: String) : SendPaymentNotPaidInFull
    @Serializable data class SendPasswordResetFailed(val message: String) : SendPasswordReset
    @Serializable data class SendLessonRescheduledFailed(val message: String) : SendLessonRescheduled
    @Serializable data class SendLessonCancelledFailed(val message: String) : SendLessonCancelled
    @Serializable data class SendLectorReservationFailed(val message: String) : SendLectorReservation
    @Serializable data class SendLectorCancellationFailed(val message: String) : SendLectorCancellation
    @Serializable data class SendWalletFailed(val message: String) : SendWallet
    @Serializable data class SendWaitlistConfirmationFailed(val message: String) : SendWaitlistConfirmation
    @Serializable data class SendWaitlistPromotionFailed(val message: String) : SendWaitlistPromotion
    @Serializable data class SendReservationClaimFailed(val message: String) : SendReservationClaim
    @Serializable data class SendLectorNoticeFailed(val message: String) : SendLectorNotice
    @Serializable data class SendProviderConfirmationFailed(val message: String) : SendProviderConfirmation
}

val EmailError.localizedMessage: String get() = when (this) {
    is EmailError.SendReservationConfirmationFailed -> message
    is EmailError.SendCancellationFailed -> message
    is EmailError.SendPaymentConfirmationFailed -> message
    is EmailError.SendPaymentNotPaidInFullFailed -> message
    is EmailError.SendPasswordResetFailed -> message
    is EmailError.SendLessonRescheduledFailed -> message
    is EmailError.SendLessonCancelledFailed -> message
    is EmailError.SendLectorReservationFailed -> message
    is EmailError.SendLectorCancellationFailed -> message
    is EmailError.SendWalletFailed -> message
    is EmailError.SendWaitlistConfirmationFailed -> message
    is EmailError.SendWaitlistPromotionFailed -> message
    is EmailError.SendReservationClaimFailed -> message
    is EmailError.SendLectorNoticeFailed -> message
    is EmailError.SendProviderConfirmationFailed -> message
}
