package cz.svitaninymburk.projects.reservations.util

import io.sentry.Breadcrumb
import io.sentry.SentryEvent
import io.sentry.protocol.SentryTransaction

/**
 * FIO token je součástí URL (`/v1/rest/last/<token>/transactions.json`) a Ktor ho vypisuje
 * do textu výjimek (timeout, chyba spojení). Bez maskování skončil v názvech issues
 * v Sentry (KOTLIN-G, KOTLIN-J) — a token dává plný přístup k výpisům z účtu.
 */
private val fioTokenInUrl = Regex("""(fioapi\.fio\.cz/v\d+/rest/[A-Za-z-]+/)[^/\s?#\]"']+""")

const val SCRUBBED = "[Filtered]"

fun scrubSecrets(text: String): String = fioTokenInUrl.replace(text) { "${it.groupValues[1]}$SCRUBBED" }

private fun String?.scrubbed(): String? = this?.let(::scrubSecrets)

/** Projde vše, kam se z textu výjimky nebo logu může dostat URL s tokenem. */
fun scrubSentryEvent(event: SentryEvent): SentryEvent {
    event.message?.let { message ->
        message.message = message.message.scrubbed()
        message.formatted = message.formatted.scrubbed()
    }
    event.exceptions?.forEach { it.value = it.value.scrubbed() }
    event.breadcrumbs?.forEach(::scrubBreadcrumb)
    event.request?.let { it.url = it.url.scrubbed() }
    event.extras?.forEach { (key, value) -> if (value is String) event.setExtra(key, scrubSecrets(value)) }
    return event
}

fun scrubSentryTransaction(transaction: SentryTransaction): SentryTransaction {
    transaction.spans.forEach { span ->
        // SentrySpan nemá setter popisu, ale popis HTTP klienta Ktor nevytváří; hlídáme data.
        span.data?.let { data -> data.replaceAll { _, value -> (value as? String)?.let(::scrubSecrets) ?: value } }
    }
    transaction.breadcrumbs?.forEach(::scrubBreadcrumb)
    transaction.request?.let { it.url = it.url.scrubbed() }
    return transaction
}

fun scrubBreadcrumb(breadcrumb: Breadcrumb): Breadcrumb {
    breadcrumb.message = breadcrumb.message.scrubbed()
    breadcrumb.data.replaceAll { _, value -> (value as? String)?.let(::scrubSecrets) ?: value }
    return breadcrumb
}
