package cz.svitaninymburk.projects.reservations.ui.confirmation

import cz.svitaninymburk.projects.reservations.i18n.cs.CsStrings
import cz.svitaninymburk.projects.reservations.reservation.PaymentState
import cz.svitaninymburk.projects.reservations.reservation.ProviderConfirmation
import cz.svitaninymburk.projects.reservations.reservation.ProviderConfirmationView
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Co stránka chůvy nabídne podle toho, jak to s potvrzením zatím je. */
class ProviderConfirmationUiSpec {

    private fun view(
        state: ProviderConfirmation.State,
        resolvedBy: String? = null,
        byAdmin: Boolean = false,
        cancelled: Boolean = false,
    ) = ProviderConfirmationView(
        title = "Hlídání",
        start = LocalDateTime(2099, 6, 2, 9, 0),
        end = LocalDateTime(2099, 6, 2, 11, 0),
        seatCount = 2,
        contactName = "Rodič",
        contactEmail = "rodic@test.cz",
        contactPhone = null,
        customFields = emptyList(),
        customValues = emptyMap(),
        paymentState = PaymentState.AWAITING_TRANSFER,
        unpaidAmount = 400.0,
        confirmation = ProviderConfirmation(state, resolvedBy = resolvedBy, resolvedByAdmin = byAdmin),
        isCancelled = cancelled,
        recipientEmail = "jana@test.cz",
    )

    @Test
    fun pendingOffersBothButtons() {
        val ui = providerConfirmationUi(view(ProviderConfirmation.State.PENDING), CsStrings)
        assertNull(ui.message)
        assertTrue(ui.canAccept)
        assertTrue(ui.canDecline)
    }

    @Test
    fun ownConfirmationThanksAndHidesButtons() {
        val ui = providerConfirmationUi(view(ProviderConfirmation.State.CONFIRMED, resolvedBy = "Jana@Test.cz"), CsStrings)
        assertEquals(CsStrings.providerConfirmAcceptedByYou, ui.message)
        assertTrue(ui.isSuccess)
        assertFalse(ui.canAccept)
        assertFalse(ui.canDecline)
    }

    @Test
    fun confirmationByAnotherBabysitterOrAdminIsShownAsDone() {
        val other = providerConfirmationUi(view(ProviderConfirmation.State.CONFIRMED, resolvedBy = "petra@test.cz"), CsStrings)
        val admin = providerConfirmationUi(view(ProviderConfirmation.State.CONFIRMED, resolvedBy = "admin@test.cz", byAdmin = true), CsStrings)

        assertEquals(CsStrings.providerConfirmAcceptedByOther("petra@test.cz"), other.message)
        assertEquals(CsStrings.providerConfirmAcceptedByAdmin, admin.message)
        assertFalse(other.canAccept || admin.canAccept)
    }

    @Test
    fun afterDeclineOnlyConfirmationRemains() {
        val own = providerConfirmationUi(view(ProviderConfirmation.State.DECLINED, resolvedBy = "jana@test.cz"), CsStrings)
        val other = providerConfirmationUi(view(ProviderConfirmation.State.DECLINED, resolvedBy = "petra@test.cz"), CsStrings)

        assertEquals(CsStrings.providerConfirmDeclinedByYou, own.message)
        assertEquals(CsStrings.providerConfirmDeclinedByOther("petra@test.cz"), other.message)
        listOf(own, other).forEach {
            assertTrue(it.canAccept)
            assertFalse(it.canDecline)
        }
    }

    @Test
    fun cancelledBookingOffersNothing() {
        val ui = providerConfirmationUi(view(ProviderConfirmation.State.PENDING, cancelled = true), CsStrings)
        assertEquals(CsStrings.providerConfirmCancelled, ui.message)
        assertFalse(ui.canAccept)
        assertFalse(ui.canDecline)
    }
}
