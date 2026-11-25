package cz.svitaninymburk.projects.reservations.error

import cz.svitaninymburk.projects.reservations.i18n.ErrorStrings
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable @SerialName("lecturer") sealed interface LecturerError : AppError {
    @Serializable @SerialName("get_events") sealed interface GetEvents : LecturerError
    @Serializable @SerialName("get_detail") sealed interface GetDetail : LecturerError
    @Serializable @SerialName("link_email") sealed interface LinkEmail : LecturerError

    /** Volání bez platného přihlášení — lektorský přehled je jen pro účty. */
    @Serializable data object NotLoggedIn : GetEvents, GetDetail, LinkEmail

    /**
     * Lekce nebo kurz neexistuje, není zveřejněný, nebo na něm lektor (už) není uvedený.
     * Záměrně jedna chyba pro všechno — odpověď nesmí prozradit, že cizí akce existuje.
     */
    @Serializable data object EventNotFound : GetDetail

    /** Neznámý odkaz z pozvánky. */
    @Serializable data object LinkInvalid : LinkEmail

    /** Odkaz z pozvánky je starší, než dokud platí. */
    @Serializable data object LinkExpired : LinkEmail
}

fun LecturerError.localizedMessage(strings: ErrorStrings): String = when (this) {
    is LecturerError.NotLoggedIn -> strings.errorLecturerNotLoggedIn
    is LecturerError.EventNotFound -> strings.errorLecturerEventNotFound
    is LecturerError.LinkInvalid -> strings.errorLecturerLinkInvalid
    is LecturerError.LinkExpired -> strings.errorLecturerLinkExpired
}
