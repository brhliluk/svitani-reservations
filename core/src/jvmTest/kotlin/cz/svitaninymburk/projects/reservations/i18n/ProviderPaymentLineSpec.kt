package cz.svitaninymburk.projects.reservations.i18n

import cz.svitaninymburk.projects.reservations.reservation.PaymentState
import cz.svitaninymburk.projects.reservations.reservation.ProviderConfirmation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Řádek o platbě v mailu chůvě a paní z centra. Převodem rodič před potvrzením
 * zaplatit nemůže (platební údaje ještě nedostal), takže „nezaplaceno“ by chůvě
 * nic neřeklo — řádek místo toho říká, kdy rodič údaje dostane.
 */
class ProviderPaymentLineSpec {

    private fun cs(state: PaymentState, confirmation: ProviderConfirmation.State) =
        CsEmailStrings.paymentStateLine(state, 300.0, confirmation)

    @Test
    fun `transfer before confirmation says the parent gets payment details after it`() {
        val line = cs(PaymentState.AWAITING_TRANSFER, ProviderConfirmation.State.PENDING)
        assertEquals("Platba: převodem (300 Kč). Platební údaje rodič dostane, až hlídání potvrdíte.", line)
        assertFalse(line.contains("nezaplaceno"), line)
    }

    @Test
    fun `transfer in the result mail follows the confirmation outcome`() {
        assertTrue(cs(PaymentState.AWAITING_TRANSFER, ProviderConfirmation.State.CONFIRMED).contains("dostal s potvrzením"))
        assertTrue(cs(PaymentState.AWAITING_TRANSFER, ProviderConfirmation.State.DECLINED).contains("zatím nedostal"))
    }

    @Test
    fun `on site and paid lines do not depend on the confirmation`() {
        ProviderConfirmation.State.entries.forEach { confirmation ->
            assertEquals("Platba: platí se na místě — vybrat 300 Kč", cs(PaymentState.ON_SITE, confirmation))
            assertEquals("Platba: zaplaceno", cs(PaymentState.PAID, confirmation))
        }
    }

    @Test
    fun `english transfer line before confirmation`() {
        assertEquals(
            "Payment: bank transfer (300 CZK). The parent gets the payment details once you confirm.",
            EnEmailStrings.paymentStateLine(PaymentState.AWAITING_TRANSFER, 300.0, ProviderConfirmation.State.PENDING),
        )
    }
}
