package cz.svitaninymburk.projects.reservations.event

private val OWNER_EMAIL_SPLIT_REGEX = Regex("""[,;\s]+""")

// Znaky zakázané v adrese (RFC "specials") adresu vyřadí úplně — jinak by ji odmítl
// až SMTP výjimkou a notifikace vlastníkovi by se neodeslala.
private const val OWNER_EMAIL_CHAR = """[^\s@,;:<>()\[\]\\"]"""
private val OWNER_EMAIL_PATTERN = Regex("^$OWNER_EMAIL_CHAR+@$OWNER_EMAIL_CHAR+\\.$OWNER_EMAIL_CHAR+$")

/**
 * Podoba adresy pro porovnávání: bez okrajových mezer a malými písmeny. Lektor
 * zapsaný jako `Jana@X.cz` je tentýž člověk jako `jana@x.cz` — na shodě adres stojí
 * jeho přístup k lekcím, takže se nesmí rozpadnout na velikosti písmen.
 */
fun normalizeEmail(email: String): String = email.trim().lowercase()

/**
 * Rozseká vstup z formuláře na adresy vlastníků. Duplicity se poznávají bez ohledu
 * na velikost písmen; zůstává první zápis, jak ho admin napsal.
 */
fun parseOwnerEmails(rawEntries: List<String>): List<String> {
    val result = LinkedHashMap<String, String>()
    for (raw in rawEntries) {
        for (token in raw.split(OWNER_EMAIL_SPLIT_REGEX)) {
            val trimmed = token.trim()
            if (trimmed.isNotEmpty() && OWNER_EMAIL_PATTERN.matches(trimmed)) {
                val key = normalizeEmail(trimmed)
                if (key !in result) result[key] = trimmed
            }
        }
    }
    return result.values.toList()
}
