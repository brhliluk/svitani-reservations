package cz.svitaninymburk.projects.reservations.util

/**
 * Kontrola kontaktního e-mailu, společná pro formulář i server. Má odpovídat tomu, co
 * při odesílání odmítne Simple Java Mail — jinak se rezervace uloží a zákazník nedostane
 * potvrzení ani platební údaje (Sentry KOTLIN-12: `gerhardova.z.@seznam.cz`, tečka před
 * zavináčem). Shodu na běžných i hraničních adresách hlídá `EmailAddressTest`.
 *
 * Záměrně jen běžný tvar `místní@doména.tld`: uvozovky, IP adresy v hranatých závorkách
 * a komentáře RFC sice povoluje, ale pro rezervace je nikdo nepotřebuje.
 */
object EmailAddress {

    private const val LOCAL_SPECIALS = "!#$%&'*+/=?^_`{|}~.-"

    fun isValid(raw: String): Boolean {
        val email = raw.trim()
        if (email.length > 254) return false
        val at = email.lastIndexOf('@')
        if (at <= 0 || at == email.lastIndex) return false
        return isValidLocalPart(email.substring(0, at)) && isValidDomain(email.substring(at + 1))
    }

    private fun isValidLocalPart(local: String): Boolean =
        local.length <= 64 &&
            local.all { it.isAsciiLetterOrDigit() || it in LOCAL_SPECIALS } &&
            !local.startsWith('.') &&
            !local.endsWith('.') &&
            ".." !in local

    private fun isValidDomain(domain: String): Boolean {
        val labels = domain.split('.')
        if (labels.size < 2) return false
        val tld = labels.last()
        return labels.all(::isValidDomainLabel) && tld.length >= 2 && !tld.all { it.isDigit() }
    }

    private fun isValidDomainLabel(label: String): Boolean =
        label.length in 1..63 &&
            label.all { it.isAsciiLetterOrDigit() || it == '-' } &&
            !label.startsWith('-') &&
            !label.endsWith('-')

    private fun Char.isAsciiLetterOrDigit() = this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'
}
