package cz.svitaninymburk.projects.reservations.analytics

import cz.svitaninymburk.projects.reservations.event.EventInstance
import cz.svitaninymburk.projects.reservations.reservation.PaymentType
import cz.svitaninymburk.projects.reservations.reservation.Reference
import cz.svitaninymburk.projects.reservations.reservation.Reservation
import cz.svitaninymburk.projects.reservations.reservation.ReservationTarget
import kotlinx.datetime.LocalDateTime
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.uuid.Uuid

private class FakeBridge(var stored: Boolean? = null) : AnalyticsBridge {
    val pageViews = mutableListOf<String>()
    val events = mutableListOf<Pair<String, String>>()

    override fun storedConsent(): Boolean? = stored
    override fun storeConsent(granted: Boolean) { stored = granted }
    override fun pageView(path: String) { pageViews += path }
    override fun event(name: String, paramsJson: String) { events += name to paramsJson }
}

class AnalyticsSpec {

    @AfterTest
    fun tearDown() = Analytics.resetForTest(null)

    @Test
    fun `identifiers and tokens are stripped from path`() {
        assertEquals("/", analyticsPagePath("/"))
        assertEquals("/", analyticsPagePath(""))
        assertEquals("/", analyticsPagePath("/?event=abc&filter=x"))
        assertEquals("/privacy", analyticsPagePath("/privacy"))
        assertEquals("/hlidani", analyticsPagePath("/hlidani/"))
        assertEquals("/reset-password/:id", analyticsPagePath("/reset-password/secret-token"))
        assertEquals("/claim-reservations/:id", analyticsPagePath("/claim-reservations/secret?x=1"))
        assertEquals("/wallet/:id", analyticsPagePath("/wallet/ABC123"))
        assertEquals("/admin/:id", analyticsPagePath("/admin/events/instance/1/edit"))
    }

    @Test
    fun `params are serialized as valid JSON`() {
        val json = analyticsParamsJson(
            linkedMapOf("title" to "Kurz \"Hrátky\"\n\\", "seats" to 2, "value" to 350.5, "waitlist" to false),
        )
        assertEquals("""{"title":"Kurz \"Hrátky\"\n\\","seats":2,"value":350.5,"waitlist":false}""", json)
        assertEquals("{}", analyticsParamsJson(emptyMap()))
    }

    @Test
    fun `nothing is sent without consent`() {
        val bridge = FakeBridge()
        Analytics.resetForTest(bridge)

        assertTrue(Analytics.needsConsentDecision)
        Analytics.pageView("/")
        Analytics.event("generate_lead")
        assertTrue(bridge.pageViews.isEmpty())
        assertTrue(bridge.events.isEmpty())
    }

    @Test
    fun `granting consent sends the page the visitor is on`() {
        val bridge = FakeBridge()
        Analytics.resetForTest(bridge)
        Analytics.pageView("/wallet/ABC")

        Analytics.setConsent(true)

        assertEquals(true, bridge.stored)
        assertFalse(Analytics.needsConsentDecision)
        assertEquals(listOf("/wallet/:id"), bridge.pageViews)
    }

    @Test
    fun `declined consent sends nothing and is remembered`() {
        val bridge = FakeBridge()
        Analytics.resetForTest(bridge)
        Analytics.setConsent(false)
        Analytics.pageView("/")

        assertEquals(false, bridge.stored)
        assertTrue(bridge.pageViews.isEmpty())
        Analytics.resetForTest(bridge)
        assertFalse(Analytics.needsConsentDecision)
    }

    @Test
    fun `admin is not measured nor asked for consent`() {
        val bridge = FakeBridge(stored = true)
        Analytics.resetForTest(bridge)
        Analytics.isSuppressed = true

        Analytics.pageView("/")
        Analytics.event("generate_lead")
        Analytics.reopenConsent()

        assertTrue(bridge.pageViews.isEmpty())
        assertTrue(bridge.events.isEmpty())
        assertFalse(Analytics.needsConsentDecision)
    }

    @Test
    fun `reopening settings shows the banner again`() {
        val bridge = FakeBridge(stored = true)
        Analytics.resetForTest(bridge)
        Analytics.reopenConsent()

        assertTrue(Analytics.needsConsentDecision)
        assertNull(Analytics.consent)
    }

    @Test
    fun `without a bridge nothing is offered`() {
        Analytics.resetForTest(null)
        assertFalse(Analytics.isAvailable)
        assertFalse(Analytics.needsConsentDecision)
        Analytics.pageView("/")
        Analytics.setConsent(true)
    }

    @Test
    fun `a failing bridge does not break the app`() {
        val bridge = object : AnalyticsBridge {
            override fun storedConsent(): Boolean? = true
            override fun storeConsent(granted: Boolean) = error("boom")
            override fun pageView(path: String) = error("boom")
            override fun event(name: String, paramsJson: String) = error("boom")
        }
        Analytics.resetForTest(bridge)
        Analytics.pageView("/")
        Analytics.event("sign_up")
        Analytics.setConsent(true)
    }

    @Test
    fun `waitlist has its own event and no value`() {
        assertEquals("generate_lead", reservationEventName(asWaitlist = false))
        assertEquals("join_waitlist", reservationEventName(asWaitlist = true))

        val paid = reservationEventParams(target, reservation, asWaitlist = false)
        assertEquals("event", paid["reservation_kind"])
        assertEquals(setOf("reservation_kind", "reservation_title", "currency", "value"), paid.keys)
        assertEquals("CZK", paid["currency"])
        assertEquals(200.0, paid["value"])

        val waitlist = reservationEventParams(target, reservation, asWaitlist = true)
        assertNull(waitlist["value"])
        assertNull(waitlist["currency"])
    }

    @Test
    fun `reservation params carry no personal data`() {
        val json = analyticsParamsJson(reservationEventParams(target, reservation, asWaitlist = false))
        listOf("Jan", "jan@test.cz", reservation.id.toString()).forEach { assertFalse(it in json, it) }
    }

    private val target = ReservationTarget.Instance(
        EventInstance(
            id = Uuid.random(),
            definitionId = Uuid.random(),
            title = "Beseda",
            description = "",
            startDateTime = LocalDateTime(2099, 6, 1, 10, 0),
            endDateTime = LocalDateTime(2099, 6, 1, 11, 0),
            price = 100.0,
            capacity = 10,
        ),
    )

    private val reservation = Reservation(
        id = Uuid.random(),
        reference = Reference.Instance(target.id),
        contactName = "Jan Novák",
        contactEmail = "jan@test.cz",
        seatCount = 2,
        totalPrice = 200.0,
        status = Reservation.Status.PENDING_PAYMENT,
        createdAt = Clock.System.now(),
        customValues = emptyMap(),
        paymentType = PaymentType.BANK_TRANSFER,
    )
}
