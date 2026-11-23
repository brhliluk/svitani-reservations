package cz.svitaninymburk.projects.reservations.util

import cz.svitaninymburk.projects.reservations.service.addTo
import org.simplejavamail.api.mailer.config.TransportStrategy
import org.simplejavamail.email.EmailBuilder
import org.simplejavamail.mailer.MailerBuilder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EmailAddressTest {

    private val valid = listOf(
        "jana.novakova@seznam.cz",
        "Anet.cernovska@gmail.com",
        "andrea_beranova@centrum.cz",
        "semeradova.b1@seznam.cz",
        "jan+rezervace@example.com",
        "o'neil@example.co.uk",
        "x@svitaninymburk.cz",
        "info@sub.domena-s-pomlckou.cz",
        "1234@email.cz",
        "a@xn--hlidn-dta.cz",
    )

    private val invalid = listOf(
        "gerhardova.z.@seznam.cz", // KOTLIN-12
        ".jana@seznam.cz",
        "jana..novakova@seznam.cz",
        "jana@seznam",
        "jana@seznam.",
        "jana@.seznam.cz",
        "jana@seznam..cz",
        "jana@-seznam.cz",
        "jana@seznam-.cz",
        "jana@seznam.c",
        "jana@@seznam.cz",
        "jana@seznam,cz",
        "jana novakova@seznam.cz",
        "jana@seznam.cz;",
        "jana;petr@seznam.cz",
        "jana",
        "@seznam.cz",
        "jana@",
        "",
        "jana@192.168.0.1",
    )

    @Test
    fun acceptsCommonAddresses() {
        valid.forEach { assertTrue(EmailAddress.isValid(it), "should accept: $it") }
    }

    @Test
    fun rejectsMalformedAddresses() {
        invalid.forEach { assertFalse(EmailAddress.isValid(it), "should reject: $it") }
    }

    @Test
    fun surroundingWhitespaceIsIgnored() {
        assertTrue(EmailAddress.isValid("  jana@seznam.cz "))
    }

    /**
     * Pravidlo nesmí pustit nic, co pak Simple Java Mail při odeslání odmítne (to je celý
     * smysl), a nemá odmítat adresy, které by odeslal. Výjimka je jednopísmenná koncovka
     * domény — Simple Java Mail ji pustí, ale žádná taková neexistuje, je to překlep.
     */
    @Test
    fun agreesWithSimpleJavaMail() {
        val mailer = MailerBuilder.withSMTPServer("smtp.example.test", 465, "u@example.test", "x")
            .withTransportStrategy(TransportStrategy.SMTPS)
            .buildMailer()
        fun sendable(address: String) = runCatching {
            val builder = EmailBuilder.startingBlank().from("Svítání", "info@example.test")
            builder.addTo(address)
            mailer.validate(builder.withSubject("x").withPlainText("x").buildEmail())
        }.isSuccess

        val deliberatelyStricter = setOf("jana@seznam.c")
        val disagreements = (valid + invalid).filter { it.isNotEmpty() && it !in deliberatelyStricter }
            .filter { sendable(it) != EmailAddress.isValid(it) }
        assertEquals(emptyList(), disagreements, "disagrees with Simple Java Mail")
    }
}
