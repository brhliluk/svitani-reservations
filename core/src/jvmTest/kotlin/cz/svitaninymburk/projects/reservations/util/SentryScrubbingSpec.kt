package cz.svitaninymburk.projects.reservations.util

import io.sentry.Breadcrumb
import io.sentry.SentryEvent
import io.sentry.protocol.Message
import io.sentry.protocol.SentryException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class SentryScrubbingSpec {

    private val token = "fakeFioToken0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOP"

    /** Tvar textu z KOTLIN-J, s vymyšleným tokenem. */
    private val timeoutMessage =
        "Request timeout has expired [url=https://fioapi.fio.cz/v1/rest/last/$token/transactions.json, request_timeout=30000 ms]"

    @Test
    fun fioTokenInUrlIsMasked() {
        assertEquals(
            "Request timeout has expired [url=https://fioapi.fio.cz/v1/rest/last/[Filtered]/transactions.json, request_timeout=30000 ms]",
            scrubSecrets(timeoutMessage),
        )
    }

    @Test
    fun otherFioEndpointsAreMaskedToo() {
        assertEquals(
            "https://fioapi.fio.cz/v1/rest/periods/[Filtered]/2026-11-01/2026-11-21/transactions.json",
            scrubSecrets("https://fioapi.fio.cz/v1/rest/periods/$token/2026-11-01/2026-11-21/transactions.json"),
        )
        assertEquals(
            "https://fioapi.fio.cz/v1/rest/set-last-id/[Filtered]/123/",
            scrubSecrets("https://fioapi.fio.cz/v1/rest/set-last-id/$token/123/"),
        )
    }

    @Test
    fun textWithoutTokenIsUntouched() {
        val text = "Payment check failed: 500 Internal Server Error"
        assertEquals(text, scrubSecrets(text))
    }

    @Test
    fun eventIsScrubbedEverywhereTheUrlEndsUp() {
        val event = SentryEvent().apply {
            message = Message().apply { message = timeoutMessage; formatted = timeoutMessage }
            exceptions = listOf(SentryException().apply { value = timeoutMessage })
            breadcrumbs = listOf(Breadcrumb(timeoutMessage).apply { setData("url", timeoutMessage) })
            setExtra("last_error", timeoutMessage)
        }

        val scrubbed = scrubSentryEvent(event)

        val texts = listOfNotNull(
            scrubbed.message?.message,
            scrubbed.message?.formatted,
            scrubbed.exceptions?.single()?.value,
            scrubbed.breadcrumbs?.single()?.message,
            scrubbed.breadcrumbs?.single()?.getData("url") as String?,
            scrubbed.getExtra("last_error") as String?,
        )
        assertEquals(6, texts.size)
        texts.forEach { assertFalse(token in it, "token leaked: $it") }
    }
}
