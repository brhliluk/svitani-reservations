package cz.svitaninymburk.projects.reservations.reservation

import cz.svitaninymburk.projects.reservations.event.CustomFieldDefinition
import cz.svitaninymburk.projects.reservations.event.CustomFieldValue
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/**
 * Potvrzení rezervace tím, kdo službu poskytuje (u hlídání chůva). Dokud nepotvrdí,
 * rodič s hlídáním nepočítá: dostane jen „čeká na potvrzení“, platební údaje až potom.
 *
 * Je to jiná osa než [Reservation.Status] (ta říká, jestli je zaplaceno a jestli
 * rezervace drží místo). Rezervace bez potvrzení (akce, kurzy, starší hlídání) mají
 * `null` a chovají se jako potvrzené.
 */
@Serializable
data class ProviderConfirmation(
    val state: State,
    val resolvedAt: Instant? = null,
    /** Kdo rozhodl: e-mail chůvy, nebo e-mail admina, který potvrdil za ni. */
    val resolvedBy: String? = null,
    /** Potvrdil admin v administraci, ne chůva odkazem z mailu. */
    val resolvedByAdmin: Boolean = false,
) {
    @Serializable
    enum class State {
        PENDING,
        CONFIRMED,
        /** Chůva dala „Nemůžu“. Rezervace dál drží místo, než ji admin vyřeší. */
        DECLINED,
    }
}

/** Jak je na tom rezervace s platbou — jeden řádek do mailu chůvě a paní z centra. */
@Serializable
enum class PaymentState {
    /** Zaplaceno celé (převodem, z peněženky), nebo se nic neplatí. */
    PAID,
    /** Čeká se na převod (případně na doplatek). */
    AWAITING_TRANSFER,
    /** Platí se na místě. */
    ON_SITE,
}

fun paymentStateOf(reservation: Reservation): PaymentState = when {
    reservation.isFree || reservation.unpaidAmount <= 0.0 || reservation.paymentType == PaymentType.FREE -> PaymentState.PAID
    reservation.paymentType == PaymentType.ON_SITE -> PaymentState.ON_SITE
    else -> PaymentState.AWAITING_TRANSFER
}

/**
 * Co uvidí chůva na stránce z odkazu v mailu. Jen to, co k hlídání potřebuje —
 * žádné id rezervace (to je u rezervace bez účtu průkaz pro storno), VS ani peněženka.
 */
@Serializable
data class ProviderConfirmationView(
    val title: String,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val seatCount: Int,
    val contactName: String,
    val contactEmail: String,
    val contactPhone: String?,
    val customFields: List<CustomFieldDefinition>,
    val customValues: Map<String, CustomFieldValue>,
    val paymentState: PaymentState,
    /** Kolik zbývá zaplatit (u platby na místě kolik vybrat). */
    val unpaidAmount: Double,
    val confirmation: ProviderConfirmation,
    val isCancelled: Boolean,
    /** Komu odkaz přišel — stránka podle toho pozná, jestli rozhodla „ona“, nebo někdo jiný. */
    val recipientEmail: String,
)
