package cz.svitaninymburk.projects.reservations.analytics

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import web.console.console

/**
 * Most ke skriptu Google Analytics, který dodává `index.html` aplikace jako
 * `window.svitaniAnalytics`. Jádro o měřicím ID ani o Googlu neví — bez mostu
 * se nic neměří a lišta se souhlasem se neukáže.
 */
interface AnalyticsBridge {
    /** Uložená volba návštěvníka; null = ještě se nerozhodl. */
    fun storedConsent(): Boolean?
    fun storeConsent(granted: Boolean)
    fun pageView(path: String)
    fun event(name: String, paramsJson: String)
}

/** Most z `window.svitaniAnalytics`, nebo null, když ho stránka nedefinuje. */
expect fun platformAnalyticsBridge(): AnalyticsBridge?

/**
 * Měření návštěvnosti. Posílá se jen se souhlasem návštěvníka a nikdy za admina —
 * admin chodí po stejných veřejných stránkách a zkresloval by čísla.
 *
 * Chyba v měření nesmí rozbít aplikaci, proto je každé volání mostu v `runCatching`.
 */
object Analytics {
    private var bridge: AnalyticsBridge? = platformAnalyticsBridge()

    /** Volba návštěvníka; null = lišta se souhlasem je otevřená. */
    var consent: Boolean? by mutableStateOf(safely { bridge?.storedConsent() })
        private set

    /** Přihlášený admin. Nastavuje ho layout podle session. */
    var isSuppressed: Boolean by mutableStateOf(false)

    /** Poslední stránka; po udělení souhlasu se pošle, protože ji Google ještě neviděl. */
    private var lastPath: String? = null

    val isAvailable: Boolean get() = bridge != null

    val needsConsentDecision: Boolean get() = isAvailable && !isSuppressed && consent == null

    private val canSend: Boolean get() = consent == true && !isSuppressed

    fun setConsent(granted: Boolean) {
        val b = bridge ?: return
        safely { b.storeConsent(granted) }
        consent = granted
        if (canSend) lastPath?.let { path -> safely { b.pageView(path) } }
    }

    /** Odkaz „Nastavení cookies“ v patičce — znovu ukáže lištu. Uložená volba platí, dokud se nerozhodne znovu. */
    fun reopenConsent() {
        if (isAvailable) consent = null
    }

    fun pageView(rawPath: String) {
        val path = analyticsPagePath(rawPath)
        lastPath = path
        val b = bridge ?: return
        if (canSend) safely { b.pageView(path) }
    }

    fun event(name: String, params: Map<String, Any> = emptyMap()) {
        val b = bridge ?: return
        if (canSend) safely { b.event(name, analyticsParamsJson(params)) }
    }

    /** Pro testy: podstrčí most a vrátí stav do výchozího. */
    internal fun resetForTest(bridge: AnalyticsBridge?) {
        this.bridge = bridge
        consent = safely { bridge?.storedConsent() }
        isSuppressed = false
        lastPath = null
    }

    private inline fun <T> safely(block: () -> T): T? =
        runCatching(block).onFailure { console.warn("Analytics: ${it.message}") }.getOrNull()
}

/**
 * Cesta, jak ji uvidí Google. Za prvním segmentem bývají jen identifikátory a tajné
 * tokeny (`/reset-password/{token}`, `/claim-reservations/{token}`, `/wallet/{kód}`,
 * `/reservation/{id}`) — ty se nahradí `:id`, aby do GA neodešly. Query parametry se
 * zahodí ze stejného důvodu.
 */
fun analyticsPagePath(rawPath: String): String {
    val segments = rawPath.substringBefore('?').substringBefore('#').split('/').filter { it.isNotEmpty() }
    return when (segments.size) {
        0 -> "/"
        1 -> "/${segments[0]}"
        else -> "/${segments[0]}/:id"
    }
}

/** Parametry události jako JSON objekt. Hodnoty smí být jen text, číslo nebo boolean. */
fun analyticsParamsJson(params: Map<String, Any>): String =
    params.entries.joinToString(separator = ",", prefix = "{", postfix = "}") { (key, value) ->
        val json = when (value) {
            is String -> jsonString(value)
            is Boolean, is Int, is Long -> value.toString()
            is Double -> if (value.isFinite()) value.toString() else "null"
            else -> jsonString(value.toString())
        }
        "${jsonString(key)}:$json"
    }

private fun jsonString(value: String): String = buildString {
    append('"')
    for (ch in value) {
        when {
            ch == '"' -> append("\\\"")
            ch == '\\' -> append("\\\\")
            ch == '\n' -> append("\\n")
            ch == '\r' -> append("\\r")
            ch == '\t' -> append("\\t")
            ch < ' ' -> append("\\u").append(ch.code.toString(16).padStart(4, '0'))
            else -> append(ch)
        }
    }
    append('"')
}
