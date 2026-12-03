package cz.svitaninymburk.projects.reservations.i18n

import cz.svitaninymburk.projects.reservations.reservation.PaymentState
import cz.svitaninymburk.projects.reservations.reservation.ProviderConfirmation
import cz.svitaninymburk.projects.reservations.reservation.isFreePrice
import cz.svitaninymburk.projects.reservations.util.hourMinute
import cz.svitaninymburk.projects.reservations.util.humanReadable

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/**
 * Na co rezervace míří. Lektorský mail se jinak jmenuje stejně pro jednu lekci
 * i pro celý kurz, a obsazenost přitom hlásí z jiné kapacity — bez tohoto
 * rozlišení vypadají dva nesouvisející maily jako skok v obsazenosti.
 */
sealed interface LectorTarget {
    /** Jednorázová akce nebo jedna lekce kurzu. */
    data class Occasion(val dateTime: LocalDateTime) : LectorTarget

    /** Přihláška na celý kurz. */
    data class Course(val startDate: LocalDate, val endDate: LocalDate, val lessonCount: Int) : LectorTarget

    /** Rezervace časového úseku (hlídání); obsazenost je nejvyšší v jeho průběhu. */
    data class Slot(val start: LocalDateTime, val end: LocalDateTime) : LectorTarget {
        /** „20.10.2026 9:00–11:30“ */
        val label: String get() = "${start.humanReadable}\u2013${end.time.hourMinute}"
    }
}

/** Za co lektor odpovídá — obsah mailu o přiřazení. */
sealed interface LectorAssignment {
    val title: String

    /** Celý kurz (lektor je uvedený na kurzu nebo na jeho šabloně). */
    data class Course(
        override val title: String,
        val startDate: LocalDate,
        val endDate: LocalDate,
        val lessonCount: Int,
    ) : LectorAssignment

    /** Jednorázová akce, nebo jedna lekce kurzu, kde je lektor uvedený jen na ní ([courseTitle]). */
    data class Occasion(
        override val title: String,
        val start: LocalDateTime,
        val end: LocalDateTime,
        val courseTitle: String? = null,
    ) : LectorAssignment
}

/** „1.12.2026 9:00–10:30“; přes půlnoc s datem konce. */
fun lectorTermLabel(start: LocalDateTime, end: LocalDateTime): String =
    if (start.date == end.date) "${start.humanReadable}\u2013${end.time.hourMinute}"
    else "${start.humanReadable} \u2013 ${end.humanReadable}"

interface EmailStrings {
    // Reservation confirmation
    fun reservationConfirmationSubject(eventTitle: String, eventDate: String): String
    val reservationConfirmationHeading: String
    fun reservationConfirmationBody(eventTitle: String, eventDate: String, contactName: String, seatCount: Int, totalPrice: Double): String
    val reservationPaymentDetails: String
    val reservationPrice: String
    val reservationPaymentQrPrompt: String
    val reservationQrAlt: String
    fun reservationBankTransfer(bankAccount: String, variableSymbol: String?): String
    val reservationPaymentProcessingNote: String
    val reservationHtmlFallback: String
    val reservationOnSiteNote: String
    fun reservationViewLink(url: String): String

    // Cancellation
    fun cancellationSubject(eventTitle: String?): String
    fun cancellationBody(eventTitle: String?): String

    // Payment received
    val paymentReceivedSubject: String
    fun paymentReceivedBody(eventTitle: String?): String

    // Partial payment
    val partialPaymentSubject: String
    fun partialPaymentBody(eventTitle: String?): String
    fun partialPaymentAmount(amount: Double): String
    fun partialPaymentRemaining(amount: Double): String
    val partialPaymentDetails: String

    // Password reset
    val passwordResetSubject: String
    val passwordResetHeading: String
    val passwordResetBody: String
    val passwordResetLinkText: String

    // Přidání rezervací bez účtu k účtu
    val reservationClaimSubject: String
    val reservationClaimHeading: String
    fun reservationClaimBody(count: Int): String
    val reservationClaimLinkText: String
    val reservationClaimIgnoreNote: String

    // Lesson reschedule/cancel notifications
    fun lessonRescheduledSubject(seriesTitle: String): String
    fun lessonRescheduledBody(contactName: String, seriesTitle: String, oldDateTime: String, newDateTime: String): String
    fun lessonCancelledSubject(seriesTitle: String): String
    fun lessonCancelledBody(contactName: String, seriesTitle: String, lessonDateTime: String): String
    fun remainingLessonsCancelledSubject(seriesTitle: String): String
    fun remainingLessonsCancelledBody(contactName: String, seriesTitle: String, lessonDateTimes: List<String>): String

    // Lector notifications
    fun lectorReservationSubject(eventTitle: String, target: LectorTarget): String
    fun lectorReservationBody(contactName: String, contactEmail: String, contactPhone: String?, seatCount: Int, eventTitle: String, target: LectorTarget, occupiedSpots: Int, capacity: Int): String
    fun lectorCancellationSubject(eventTitle: String, target: LectorTarget): String
    fun lectorCancellationBody(contactName: String, eventTitle: String, target: LectorTarget, seatCount: Int, occupiedSpots: Int, capacity: Int): String

    // Lektorský přístup: odkaz na lekci/kurz a maily mimo rezervace
    fun lectorDetailLink(url: String): String
    val lectorInviteNote: String
    fun lectorAssignedSubject(assignment: LectorAssignment): String
    fun lectorAssignedBody(assignment: LectorAssignment): String
    fun lectorLessonRescheduledSubject(title: String, newStart: LocalDateTime): String
    fun lectorLessonRescheduledBody(title: String, courseTitle: String?, oldStart: LocalDateTime, newStart: LocalDateTime, newEnd: LocalDateTime, occupiedSpots: Int, capacity: Int): String
    fun lectorLessonCancelledSubject(title: String, start: LocalDateTime): String
    fun lectorLessonCancelledBody(title: String, courseTitle: String?, start: LocalDateTime, end: LocalDateTime): String
    fun lectorCourseCancelledSubject(title: String): String
    fun lectorCourseCancelledBody(title: String, cancelledLessons: List<LocalDateTime>): String

    // Lesson opt-out notifications
    fun lessonOptOutSubject(eventTitle: String): String
    fun lessonOptOutBody(eventTitle: String, lessonDate: LocalDate, isLate: Boolean): String
    fun lectorLessonOptOutSubject(eventTitle: String): String
    fun lectorLessonOptOutBody(contactName: String, eventTitle: String, lessonDate: LocalDate, isLate: Boolean, occupiedSpots: Int, capacity: Int): String

    // Waitlist
    fun waitlistConfirmationSubject(eventTitle: String): String
    val waitlistConfirmationHeading: String
    fun waitlistConfirmationBody(eventTitle: String, contactName: String): String
    fun waitlistPromotionSubject(eventTitle: String, eventDate: String): String
    val waitlistPromotionHeading: String
    fun waitlistPromotionIntro(contactName: String, eventTitle: String): String

    // Wallet notifications
    fun walletCreditedSubject(amount: String): String
    fun walletCreditedBody(walletCode: String, creditedAmount: String, newBalance: String, resetDate: String, walletLink: String): String
    fun walletAppliedSubject(): String
    fun walletAppliedBody(walletCode: String, deductedAmount: String, remainingBalance: String, walletLink: String): String
    fun walletResetWarningSubject(resetDate: String): String
    fun walletResetWarningBody(currentBalance: String, walletCode: String, resetDate: String, walletLink: String): String

    // Potvrzení rezervace poskytovatelem (hlídání): rodiči, chůvě, centru
    fun awaitingConfirmationSubject(title: String, term: String): String
    val awaitingConfirmationHeading: String
    fun awaitingConfirmationBody(contactName: String, title: String, term: String, seatCount: Int, totalPrice: Double): String
    /** „Platba: zaplaceno“ / „čeká na převod, 250 Kč“ / „platí se na místě, vybrat 250 Kč“. */
    /**
     * Řádek o platbě v mailu chůvě a paní z centra. U převodu rodič před potvrzením
     * zaplatit nemůže (platební údaje nedostal), proto se místo „nezaplaceno“ píše,
     * kdy údaje dostane — podle toho, v jakém stavu je potvrzení chůvou.
     */
    fun paymentStateLine(state: PaymentState, unpaidAmount: Double, confirmation: ProviderConfirmation.State): String
    fun confirmationRequestSubject(title: String, term: String): String
    fun confirmationRequestIntro(title: String, term: String): String
    val confirmationRequestContactHeading: String
    fun confirmationRequestSeats(seatCount: Int): String
    val confirmationRequestButton: String
    val confirmationRequestNote: String
    fun confirmationResultSubject(confirmed: Boolean, title: String, term: String, contactName: String): String
    fun confirmationResultIntro(confirmed: Boolean, resolvedBy: String, byAdmin: Boolean, title: String, term: String): String
    val confirmationResultDeclinedNote: String
    fun confirmationResultAdminLink(url: String): String
    fun confirmationResultContact(contactName: String, contactEmail: String, contactPhone: String?, seatCount: Int): String
    val yes: String
    val no: String
}

fun emailStringsFor(locale: String): EmailStrings = when (locale) {
    "en" -> EnEmailStrings
    else -> CsEmailStrings
}

object CsEmailStrings : EmailStrings {
    override fun reservationConfirmationSubject(eventTitle: String, eventDate: String) =
        "Rezervace potvrzena: $eventTitle – $eventDate"
    override val reservationConfirmationHeading = "Děkujeme za rezervaci!"
    override fun reservationConfirmationBody(eventTitle: String, eventDate: String, contactName: String, seatCount: Int, totalPrice: Double) =
        "Dobrý den $contactName,\n\nVaše rezervace na akci $eventTitle ($eventDate) je potvrzena.\nPočet míst: $seatCount\nCelková cena: ${if (isFreePrice(totalPrice)) "Zdarma" else "$totalPrice Kč"}"
    override val reservationPaymentDetails = "Pokud jste ještě neplatili, platební údaje:"
    override val reservationPrice = "Cena:"
    override val reservationPaymentQrPrompt = "Pro dokončení prosím uhraďte částku pomocí QR kódu níže:"
    override val reservationQrAlt = "QR Platba"
    override fun reservationBankTransfer(bankAccount: String, variableSymbol: String?) =
        "Nebo převodem na účet: $bankAccount, VS: $variableSymbol"
    override val reservationPaymentProcessingNote = "Platba bude zpracována do 10 minut od přepsání na náš účet."
    override val reservationHtmlFallback = "Váš klient nepodporuje HTML emaily."
    override val reservationOnSiteNote = "Platbu prosím uhraďte v hotovosti na místě."
    override fun reservationViewLink(url: String) = "Zobrazit rezervaci: $url"
    override fun cancellationSubject(eventTitle: String?) = "Zrušení rezervace: $eventTitle"
    override fun cancellationBody(eventTitle: String?) = "Vaše rezervace na akci: $eventTitle byla zrušena."
    override val paymentReceivedSubject = "Potvrzení platby"
    override fun paymentReceivedBody(eventTitle: String?) = "Vaše rezervace na akci: $eventTitle byla zaplacena, děkujeme!"
    override val partialPaymentSubject = "Částečně zaplaceno"
    override fun partialPaymentBody(eventTitle: String?) = "Vaše rezervace na akci: $eventTitle byla zaplacena pouze částečně!"
    override fun partialPaymentAmount(amount: Double) = "Zaznamenali jsme platbu v hodnotě: $amount"
    override fun partialPaymentRemaining(amount: Double) = "Zbývá doplatit: $amount"
    override val partialPaymentDetails = "Platební údaje k doplacení platby:"
    override val passwordResetSubject = "Změna hesla"
    override val passwordResetHeading = "Změna hesla"
    override val passwordResetBody = "Pro změnu hesla klikněte na následující odkaz:"
    override val passwordResetLinkText = "rezervace.svitaninymburk.cz/reset"
    override val reservationClaimSubject = "Přidání rezervací k vašemu účtu"
    override val reservationClaimHeading = "Přidání rezervací k vašemu účtu"
    override fun reservationClaimBody(count: Int) = when (count) {
        1 -> "Na tuhle adresu máme jednu rezervaci, která zatím není navázaná na žádný účet. Kliknutím ji přidáte mezi svoje rezervace:"
        in 2..4 -> "Na tuhle adresu máme $count rezervace, které zatím nejsou navázané na žádný účet. Kliknutím je přidáte mezi svoje rezervace:"
        else -> "Na tuhle adresu máme $count rezervací, které zatím nejsou navázané na žádný účet. Kliknutím je přidáte mezi svoje rezervace:"
    }
    override val reservationClaimLinkText = "Přidat rezervace k účtu"
    override val reservationClaimIgnoreNote = "Pokud jste o nic nežádali, tenhle e-mail ignorujte — bez kliknutí se nic nestane."
    override fun lessonRescheduledSubject(seriesTitle: String) = "Přeplánování lekce: $seriesTitle"
    override fun lessonRescheduledBody(contactName: String, seriesTitle: String, oldDateTime: String, newDateTime: String) =
        "Dobrý den $contactName,\n\nlekce kurzu $seriesTitle byla přeplánována.\nPůvodní termín: $oldDateTime\nNový termín: $newDateTime"
    override fun lessonCancelledSubject(seriesTitle: String) = "Zrušení lekce: $seriesTitle"
    override fun lessonCancelledBody(contactName: String, seriesTitle: String, lessonDateTime: String) =
        "Dobrý den $contactName,\n\nlekce kurzu $seriesTitle dne $lessonDateTime byla zrušena."
    override fun remainingLessonsCancelledSubject(seriesTitle: String) = "Zrušení zbytku kurzu: $seriesTitle"
    override fun remainingLessonsCancelledBody(contactName: String, seriesTitle: String, lessonDateTimes: List<String>) =
        "Dobrý den $contactName,\n\nkurz $seriesTitle byl zrušen. Tyto zbývající lekce se nekonají:\n" +
            lessonDateTimes.joinToString("\n") { "– $it" } +
            "\n\nPokud kurz za lekce vrací kredit, připíšeme vám ho do peněženky — přijde o tom samostatný e-mail."
    override fun lectorReservationSubject(eventTitle: String, target: LectorTarget) = when (target) {
        is LectorTarget.Occasion -> "Nová rezervace: $eventTitle \u2014 ${target.dateTime.humanReadable}"
        is LectorTarget.Course -> "Nová přihláška do kurzu: $eventTitle"
        is LectorTarget.Slot -> "Nová rezervace: $eventTitle \u2014 ${target.label}"
    }
    override fun lectorReservationBody(contactName: String, contactEmail: String, contactPhone: String?, seatCount: Int, eventTitle: String, target: LectorTarget, occupiedSpots: Int, capacity: Int): String {
        val phone = if (contactPhone != null) "\nTelefon: $contactPhone" else ""
        val heading = when (target) {
            is LectorTarget.Occasion -> "Nová rezervace na akci: $eventTitle\nTermín: ${target.dateTime.humanReadable}"
            is LectorTarget.Course ->
                "Nová přihláška do kurzu: $eventTitle\nRozsah: ${target.startDate.humanReadable} \u2013 ${target.endDate.humanReadable}, ${target.lessonCount} lekcí"
            is LectorTarget.Slot -> "Nová rezervace: $eventTitle\nČas: ${target.label}"
        }
        val occupancyLabel = when (target) {
            is LectorTarget.Occasion -> "Obsazenost termínu"
            is LectorTarget.Course -> "Obsazenost kurzu"
            is LectorTarget.Slot -> "Nejvyšší obsazenost v tomto čase"
        }
        return "$heading\n\nZákazník: $contactName\nE-mail: $contactEmail$phone\nPočet míst: $seatCount\n\n$occupancyLabel: $occupiedSpots / $capacity míst"
    }
    override fun lectorCancellationSubject(eventTitle: String, target: LectorTarget) = when (target) {
        is LectorTarget.Occasion -> "Zrušená rezervace: $eventTitle \u2014 ${target.dateTime.humanReadable}"
        is LectorTarget.Course -> "Zrušená přihláška do kurzu: $eventTitle"
        is LectorTarget.Slot -> "Zrušená rezervace: $eventTitle \u2014 ${target.label}"
    }
    override fun lectorCancellationBody(contactName: String, eventTitle: String, target: LectorTarget, seatCount: Int, occupiedSpots: Int, capacity: Int): String {
        val heading = when (target) {
            is LectorTarget.Occasion -> "Rezervace na akci $eventTitle byla zrušena.\nTermín: ${target.dateTime.humanReadable}"
            is LectorTarget.Course ->
                "Přihláška do kurzu $eventTitle byla zrušena.\nRozsah: ${target.startDate.humanReadable} \u2013 ${target.endDate.humanReadable}, ${target.lessonCount} lekcí"
            is LectorTarget.Slot -> "Rezervace $eventTitle byla zrušena.\nČas: ${target.label}"
        }
        val occupancyLabel = when (target) {
            is LectorTarget.Occasion -> "Obsazenost termínu"
            is LectorTarget.Course -> "Obsazenost kurzu"
            is LectorTarget.Slot -> "Nejvyšší obsazenost v tomto čase"
        }
        return "$heading\n\nZákazník: $contactName\nUvolněná místa: $seatCount\n\n$occupancyLabel: $occupiedSpots / $capacity míst"
    }
    override fun lectorDetailLink(url: String) = "Detail a seznam účastníků: $url"
    override val lectorInviteNote =
        "Odkaz vám po přihlášení (nebo založení účtu) nabídne přidat si lekce k vlastnímu účtu — pak je najdete v nabídce „Moje lekce“. Odkaz platí jen omezenou dobu — kdyby už nefungoval, použijte ten z nejnovějšího e-mailu od nás."
    override fun lectorAssignedSubject(assignment: LectorAssignment) = when (assignment) {
        is LectorAssignment.Course -> "Jste lektor kurzu: ${assignment.title}"
        is LectorAssignment.Occasion -> "Jste lektor: ${assignment.title} \u2014 ${assignment.start.humanReadable}"
    }
    override fun lectorAssignedBody(assignment: LectorAssignment): String {
        val what = when (assignment) {
            is LectorAssignment.Course ->
                "kurzu ${assignment.title}.\nRozsah: ${assignment.startDate.humanReadable} \u2013 ${assignment.endDate.humanReadable}, ${lessonCountCs(assignment.lessonCount)}"
            is LectorAssignment.Occasion ->
                (if (assignment.courseTitle != null) "lekce kurzu ${assignment.courseTitle}." else "akce ${assignment.title}.") +
                    "\nTermín: ${lectorTermLabel(assignment.start, assignment.end)}"
        }
        return "Dobrý den,\n\nv rezervačním systému Svítání jste uvedeni jako lektor $what\n\n" +
            "Na stránce níže uvidíte přihlášené účastníky. O nových rezervacích, stornech a změnách termínů vám budeme psát."
    }
    override fun lectorLessonRescheduledSubject(title: String, newStart: LocalDateTime) =
        "Přesun lekce: $title \u2014 nově ${newStart.humanReadable}"
    override fun lectorLessonRescheduledBody(title: String, courseTitle: String?, oldStart: LocalDateTime, newStart: LocalDateTime, newEnd: LocalDateTime, occupiedSpots: Int, capacity: Int) =
        "${if (courseTitle != null) "Lekce kurzu $courseTitle" else "Akce $title"} byla přesunuta.\n" +
            "Původní termín: ${oldStart.humanReadable}\nNový termín: ${lectorTermLabel(newStart, newEnd)}\n\n" +
            "Obsazenost: $occupiedSpots / $capacity míst"
    override fun lectorLessonCancelledSubject(title: String, start: LocalDateTime) =
        "Zrušená lekce: $title \u2014 ${start.humanReadable}"
    override fun lectorLessonCancelledBody(title: String, courseTitle: String?, start: LocalDateTime, end: LocalDateTime) =
        "${if (courseTitle != null) "Lekce kurzu $courseTitle" else "Akce $title"} v termínu ${lectorTermLabel(start, end)} byla zrušena. " +
            "Účastníkům jsme dali vědět."
    override fun lectorCourseCancelledSubject(title: String) = "Zrušený kurz: $title"
    override fun lectorCourseCancelledBody(title: String, cancelledLessons: List<LocalDateTime>) =
        "Kurz $title byl zrušen. Tyto lekce se nekonají:\n" +
            cancelledLessons.joinToString("\n") { "– ${it.humanReadable}" } +
            "\n\nÚčastníkům jsme dali vědět."
    override fun lessonOptOutSubject(eventTitle: String) = "Odhlášení z lekce: $eventTitle"
    override fun lessonOptOutBody(eventTitle: String, lessonDate: LocalDate, isLate: Boolean): String {
        val base = "Odhlásili jste se z lekce kurzu \"$eventTitle\" dne $lessonDate."
        val lateNote = if (isLate) "\n\nUpozornění: Odhlášení proběhlo po termínu (po 18:00 předchozího dne)." else ""
        return base + lateNote
    }
    override fun lectorLessonOptOutSubject(eventTitle: String) = "Odhlášení z lekce: $eventTitle"
    override fun lectorLessonOptOutBody(contactName: String, eventTitle: String, lessonDate: LocalDate, isLate: Boolean, occupiedSpots: Int, capacity: Int): String {
        val lateNote = if (isLate) " (pozdní odhlášení)" else ""
        return "$contactName se odhlásil/a z lekce kurzu \"$eventTitle\" dne $lessonDate$lateNote.\n\nObsazenost lekce: $occupiedSpots / $capacity míst"
    }
    override fun waitlistConfirmationSubject(eventTitle: String) = "Jste náhradník: $eventTitle"
    override val waitlistConfirmationHeading = "Jste na čekací listině"
    override fun waitlistConfirmationBody(eventTitle: String, contactName: String) =
        "Dobrý den $contactName,\n\nbyl/a jste zařazen/a jako náhradník na akci $eventTitle. Jakmile se uvolní místo, automaticky vás posuneme mezi účastníky a pošleme vám platební údaje. Do té doby nic neplatíte."
    override fun waitlistPromotionSubject(eventTitle: String, eventDate: String) =
        "Uvolnilo se místo: $eventTitle – $eventDate"
    override val waitlistPromotionHeading = "Postoupil/a jste z čekací listiny!"
    override fun waitlistPromotionIntro(contactName: String, eventTitle: String) =
        "Dobrý den $contactName,\n\nuvolnilo se místo na akci $eventTitle a vy jste nyní mezi účastníky. Prosíme o úhradu platebních údajů níže."

    override fun walletCreditedSubject(amount: String) = "Kredit $amount Kč připsán do peněženky"
    override fun walletCreditedBody(walletCode: String, creditedAmount: String, newBalance: String, resetDate: String, walletLink: String) = """
        <p>Na Vaši peněženku byl připsán kredit <strong>$creditedAmount Kč</strong>.</p>
        <p style="margin:16px 0">Váš kód peněženky:</p>
        <p style="margin:8px 0;text-align:center"><span style="font-family:'Courier New',monospace;font-size:1.3em;font-weight:bold;letter-spacing:3px;background:#f3f4f6;border:1px solid #d1d5db;border-radius:6px;padding:10px 20px;display:inline-block">$walletCode</span></p>
        <p style="margin:16px 0">Aktuální zůstatek: <strong>$newBalance Kč</strong> &nbsp;·&nbsp; Platnost do <strong>$resetDate</strong></p>
        <p>Kód zadejte při příští rezervaci, nebo <a href="$walletLink">zkontrolujte zůstatek online</a>.</p>
    """.trimIndent()
    override fun walletAppliedSubject() = "Kredit z peněženky uplatněn"
    override fun walletAppliedBody(walletCode: String, deductedAmount: String, remainingBalance: String, walletLink: String) = """
        <p>Z Vaší peněženky byl odečten kredit <strong>$deductedAmount Kč</strong>.</p>
        <p>Zbývající zůstatek: <strong>$remainingBalance Kč</strong></p>
        <p style="margin:16px 0">Váš kód peněženky pro příští rezervaci:</p>
        <p style="margin:8px 0;text-align:center"><span style="font-family:'Courier New',monospace;font-size:1.3em;font-weight:bold;letter-spacing:3px;background:#f3f4f6;border:1px solid #d1d5db;border-radius:6px;padding:10px 20px;display:inline-block">$walletCode</span></p>
        <p><a href="$walletLink">Zkontrolovat zůstatek peněženky</a></p>
    """.trimIndent()
    override fun walletResetWarningSubject(resetDate: String) = "Váš kredit bude brzy vynulován ($resetDate)"
    override fun walletResetWarningBody(currentBalance: String, walletCode: String, resetDate: String, walletLink: String) = """
        <p>Připomínáme, že dne <strong>$resetDate</strong> bude vynulován kredit ve Vaší peněžence.</p>
        <p>Aktuální zůstatek: <strong>$currentBalance Kč</strong></p>
        <p style="margin:16px 0">Kód Vaší peněženky:</p>
        <p style="margin:8px 0;text-align:center"><span style="font-family:'Courier New',monospace;font-size:1.3em;font-weight:bold;letter-spacing:3px;background:#f3f4f6;border:1px solid #d1d5db;border-radius:6px;padding:10px 20px;display:inline-block">$walletCode</span></p>
        <p>Nezapomeňte kredit využít před tímto datem. <a href="$walletLink">Zkontrolovat zůstatek peněženky</a></p>
    """.trimIndent()

    override fun awaitingConfirmationSubject(title: String, term: String) = "Žádost přijata: $title \u2013 $term"
    override val awaitingConfirmationHeading = "Děkujeme, žádost jsme přijali"
    override fun awaitingConfirmationBody(contactName: String, title: String, term: String, seatCount: Int, totalPrice: Double) =
        "Dobrý den $contactName,\n\nvaši žádost ($title, $term) jsme přijali. Teď ji ještě musí potvrdit chůva. " +
            "Jakmile potvrdí, pošleme vám e-mail s potvrzením a platebními údaji. Do té doby prosím s hlídáním nepočítejte jako s jistým a nic neplaťte.\n\n" +
            "Počet dětí: $seatCount\nCena: ${if (isFreePrice(totalPrice)) "zdarma" else "${formatEmailAmount(totalPrice)} Kč"}"
    override fun paymentStateLine(state: PaymentState, unpaidAmount: Double, confirmation: ProviderConfirmation.State) = when (state) {
        PaymentState.PAID -> "Platba: zaplaceno"
        PaymentState.AWAITING_TRANSFER -> "Platba: převodem (${formatEmailAmount(unpaidAmount)} Kč). " + when (confirmation) {
            ProviderConfirmation.State.PENDING -> "Platební údaje rodič dostane, až hlídání potvrdíte."
            ProviderConfirmation.State.CONFIRMED -> "Platební údaje rodič dostal s potvrzením."
            ProviderConfirmation.State.DECLINED -> "Platební údaje rodič zatím nedostal."
        }
        PaymentState.ON_SITE -> "Platba: platí se na místě \u2014 vybrat ${formatEmailAmount(unpaidAmount)} Kč"
    }
    override fun confirmationRequestSubject(title: String, term: String) = "Prosím o potvrzení: $title \u2013 $term"
    override fun confirmationRequestIntro(title: String, term: String) =
        "Dobrý den,\n\npřišla nová žádost: $title, $term. Rodič s hlídáním počítá, až ho potvrdíte."
    override val confirmationRequestContactHeading = "Rodič"
    override fun confirmationRequestSeats(seatCount: Int) = "Počet dětí: $seatCount"
    override val confirmationRequestButton = "Potvrdit, nebo odmítnout"
    override val confirmationRequestNote =
        "Odkaz otevře stránku s podrobnostmi, kde hlídání potvrdíte (nebo dáte „Nemůžu“). Samotné otevření nic nepotvrdí. Po potvrzení dostane rodič potvrzení a platební údaje."
    override fun confirmationResultSubject(confirmed: Boolean, title: String, term: String, contactName: String) =
        if (confirmed) "Potvrzeno: $title \u2013 $term ($contactName)"
        else "Chůva nemůže: $title \u2013 $term ($contactName)"
    override fun confirmationResultIntro(confirmed: Boolean, resolvedBy: String, byAdmin: Boolean, title: String, term: String) = when {
        confirmed && byAdmin -> "Hlídání $title, $term potvrdil v administraci $resolvedBy. Rodiči odešlo potvrzení s platebními údaji."
        confirmed -> "Chůva ($resolvedBy) potvrdila hlídání $title, $term. Rodiči odešlo potvrzení s platebními údaji."
        else -> "Chůva ($resolvedBy) dala u hlídání $title, $term „Nemůžu“."
    }
    override val confirmationResultDeclinedNote =
        "Rodič zatím nic nedostal a rezervace dál drží místo. Zajistěte prosím jinou chůvu (pak ji potvrďte v administraci v denním přehledu hlídání), nebo rezervaci zrušte."
    override fun confirmationResultContact(contactName: String, contactEmail: String, contactPhone: String?, seatCount: Int) =
        "Rodič: $contactName\nE-mail: $contactEmail" + (if (contactPhone != null) "\nTelefon: $contactPhone" else "") + "\nPočet dětí: $seatCount"
    override fun confirmationResultAdminLink(url: String) = "Rezervace v administraci: $url"
    override val yes = "ano"
    override val no = "ne"
}

object EnEmailStrings : EmailStrings {
    override fun reservationConfirmationSubject(eventTitle: String, eventDate: String) =
        "Reservation confirmed: $eventTitle – $eventDate"
    override val reservationConfirmationHeading = "Thank you for your reservation!"
    override fun reservationConfirmationBody(eventTitle: String, eventDate: String, contactName: String, seatCount: Int, totalPrice: Double) =
        "Hello $contactName,\n\nYour reservation for $eventTitle ($eventDate) is confirmed.\nSeats: $seatCount\nTotal: ${if (isFreePrice(totalPrice)) "Free" else "$totalPrice CZK"}"
    override val reservationPaymentDetails = "If you haven't paid yet, here are the payment details:"
    override val reservationPrice = "Price:"
    override val reservationPaymentQrPrompt = "To complete your reservation, please pay using the QR code below:"
    override val reservationQrAlt = "QR Payment"
    override fun reservationBankTransfer(bankAccount: String, variableSymbol: String?) =
        "Or by bank transfer to: $bankAccount, VS: $variableSymbol"
    override val reservationPaymentProcessingNote = "Your payment will be processed within 10 minutes of being received in our account."
    override val reservationHtmlFallback = "Your email client does not support HTML emails."
    override val reservationOnSiteNote = "Please pay in cash on the day of the event."
    override fun reservationViewLink(url: String) = "View reservation: $url"
    override fun cancellationSubject(eventTitle: String?) = "Reservation cancelled: $eventTitle"
    override fun cancellationBody(eventTitle: String?) = "Your reservation for: $eventTitle has been cancelled."
    override val paymentReceivedSubject = "Payment confirmed"
    override fun paymentReceivedBody(eventTitle: String?) = "Your reservation for: $eventTitle has been paid, thank you!"
    override val partialPaymentSubject = "Partially paid"
    override fun partialPaymentBody(eventTitle: String?) = "Your reservation for: $eventTitle has only been partially paid!"
    override fun partialPaymentAmount(amount: Double) = "We have recorded a payment of: $amount"
    override fun partialPaymentRemaining(amount: Double) = "Remaining amount to pay: $amount"
    override val partialPaymentDetails = "Payment details for the remaining amount:"
    override val passwordResetSubject = "Password reset"
    override val passwordResetHeading = "Password reset"
    override val passwordResetBody = "To reset your password, click the following link:"
    override val passwordResetLinkText = "rezervace.svitaninymburk.cz/reset"
    override val reservationClaimSubject = "Add reservations to your account"
    override val reservationClaimHeading = "Add reservations to your account"
    override fun reservationClaimBody(count: Int) =
        if (count == 1) "We have one reservation under this address that is not linked to any account yet. Click to add it to your reservations:"
        else "We have $count reservations under this address that are not linked to any account yet. Click to add them to your reservations:"
    override val reservationClaimLinkText = "Add reservations to account"
    override val reservationClaimIgnoreNote = "If you did not ask for this, just ignore this e-mail — nothing happens without the click."
    override fun lessonRescheduledSubject(seriesTitle: String) = "Lesson rescheduled: $seriesTitle"
    override fun lessonRescheduledBody(contactName: String, seriesTitle: String, oldDateTime: String, newDateTime: String) =
        "Hello $contactName,\n\na lesson of $seriesTitle has been rescheduled.\nOriginal: $oldDateTime\nNew: $newDateTime"
    override fun lessonCancelledSubject(seriesTitle: String) = "Lesson cancelled: $seriesTitle"
    override fun lessonCancelledBody(contactName: String, seriesTitle: String, lessonDateTime: String) =
        "Hello $contactName,\n\nthe lesson of $seriesTitle on $lessonDateTime has been cancelled."
    override fun remainingLessonsCancelledSubject(seriesTitle: String) = "Rest of course cancelled: $seriesTitle"
    override fun remainingLessonsCancelledBody(contactName: String, seriesTitle: String, lessonDateTimes: List<String>) =
        "Hello $contactName,\n\nthe course $seriesTitle has been cancelled. These remaining lessons will not take place:\n" +
            lessonDateTimes.joinToString("\n") { "– $it" } +
            "\n\nIf the course refunds lessons, we will add the credit to your wallet — you will get a separate e-mail about it."
    override fun lectorReservationSubject(eventTitle: String, target: LectorTarget) = when (target) {
        is LectorTarget.Occasion -> "New booking: $eventTitle \u2014 ${target.dateTime.humanReadable}"
        is LectorTarget.Course -> "New course sign-up: $eventTitle"
        is LectorTarget.Slot -> "New booking: $eventTitle \u2014 ${target.label}"
    }
    override fun lectorReservationBody(contactName: String, contactEmail: String, contactPhone: String?, seatCount: Int, eventTitle: String, target: LectorTarget, occupiedSpots: Int, capacity: Int): String {
        val phone = if (contactPhone != null) "\nPhone: $contactPhone" else ""
        val heading = when (target) {
            is LectorTarget.Occasion -> "New booking for: $eventTitle\nWhen: ${target.dateTime.humanReadable}"
            is LectorTarget.Course ->
                "New sign-up for course: $eventTitle\nRuns: ${target.startDate.humanReadable} \u2013 ${target.endDate.humanReadable}, ${target.lessonCount} lessons"
            is LectorTarget.Slot -> "New booking for: $eventTitle\nTime: ${target.label}"
        }
        val occupancyLabel = when (target) {
            is LectorTarget.Occasion -> "Occupancy for this date"
            is LectorTarget.Course -> "Course occupancy"
            is LectorTarget.Slot -> "Peak occupancy during this time"
        }
        return "$heading\n\nCustomer: $contactName\nEmail: $contactEmail$phone\nSeats: $seatCount\n\n$occupancyLabel: $occupiedSpots / $capacity spots"
    }
    override fun lectorCancellationSubject(eventTitle: String, target: LectorTarget) = when (target) {
        is LectorTarget.Occasion -> "Cancelled booking: $eventTitle \u2014 ${target.dateTime.humanReadable}"
        is LectorTarget.Course -> "Cancelled course sign-up: $eventTitle"
        is LectorTarget.Slot -> "Cancelled booking: $eventTitle \u2014 ${target.label}"
    }
    override fun lectorCancellationBody(contactName: String, eventTitle: String, target: LectorTarget, seatCount: Int, occupiedSpots: Int, capacity: Int): String {
        val heading = when (target) {
            is LectorTarget.Occasion -> "A booking for $eventTitle has been cancelled.\nWhen: ${target.dateTime.humanReadable}"
            is LectorTarget.Course ->
                "A sign-up for course $eventTitle has been cancelled.\nRuns: ${target.startDate.humanReadable} \u2013 ${target.endDate.humanReadable}, ${target.lessonCount} lessons"
            is LectorTarget.Slot -> "A booking for $eventTitle has been cancelled.\nTime: ${target.label}"
        }
        val occupancyLabel = when (target) {
            is LectorTarget.Occasion -> "Occupancy for this date"
            is LectorTarget.Course -> "Course occupancy"
            is LectorTarget.Slot -> "Peak occupancy during this time"
        }
        return "$heading\n\nCustomer: $contactName\nFreed seats: $seatCount\n\n$occupancyLabel: $occupiedSpots / $capacity spots"
    }
    override fun lectorDetailLink(url: String) = "Details and participants: $url"
    override val lectorInviteNote =
        "After you sign in (or create an account), the link lets you add the lessons to your own account — you will then find them under \"My lessons\". The link is only valid for a limited time — if it no longer works, use the one from our most recent e-mail."
    override fun lectorAssignedSubject(assignment: LectorAssignment) = when (assignment) {
        is LectorAssignment.Course -> "You are the lecturer of: ${assignment.title}"
        is LectorAssignment.Occasion -> "You are the lecturer of: ${assignment.title} \u2014 ${assignment.start.humanReadable}"
    }
    override fun lectorAssignedBody(assignment: LectorAssignment): String {
        val what = when (assignment) {
            is LectorAssignment.Course ->
                "the course ${assignment.title}.\nRuns: ${assignment.startDate.humanReadable} \u2013 ${assignment.endDate.humanReadable}, ${assignment.lessonCount} lessons"
            is LectorAssignment.Occasion ->
                (if (assignment.courseTitle != null) "a lesson of ${assignment.courseTitle}." else "the event ${assignment.title}.") +
                    "\nWhen: ${lectorTermLabel(assignment.start, assignment.end)}"
        }
        return "Hello,\n\nyou are listed in the Svítání reservation system as the lecturer of $what\n\n" +
            "The page below shows who has signed up. We will keep writing to you about new bookings, cancellations and schedule changes."
    }
    override fun lectorLessonRescheduledSubject(title: String, newStart: LocalDateTime) =
        "Lesson moved: $title \u2014 now ${newStart.humanReadable}"
    override fun lectorLessonRescheduledBody(title: String, courseTitle: String?, oldStart: LocalDateTime, newStart: LocalDateTime, newEnd: LocalDateTime, occupiedSpots: Int, capacity: Int) =
        "${if (courseTitle != null) "A lesson of $courseTitle" else "The event $title"} has been moved.\n" +
            "Original: ${oldStart.humanReadable}\nNew: ${lectorTermLabel(newStart, newEnd)}\n\n" +
            "Occupancy: $occupiedSpots / $capacity spots"
    override fun lectorLessonCancelledSubject(title: String, start: LocalDateTime) =
        "Lesson cancelled: $title \u2014 ${start.humanReadable}"
    override fun lectorLessonCancelledBody(title: String, courseTitle: String?, start: LocalDateTime, end: LocalDateTime) =
        "${if (courseTitle != null) "The lesson of $courseTitle" else "The event $title"} on ${lectorTermLabel(start, end)} has been cancelled. " +
            "Participants have been notified."
    override fun lectorCourseCancelledSubject(title: String) = "Course cancelled: $title"
    override fun lectorCourseCancelledBody(title: String, cancelledLessons: List<LocalDateTime>) =
        "The course $title has been cancelled. These lessons will not take place:\n" +
            cancelledLessons.joinToString("\n") { "– ${it.humanReadable}" } +
            "\n\nParticipants have been notified."
    override fun lessonOptOutSubject(eventTitle: String) = "Lesson unsubscription: $eventTitle"
    override fun lessonOptOutBody(eventTitle: String, lessonDate: LocalDate, isLate: Boolean): String {
        val base = "You have unsubscribed from a lesson of \"$eventTitle\" on $lessonDate."
        val lateNote = if (isLate) "\n\nNote: This was a late cancellation (after 6:00 PM the previous day)." else ""
        return base + lateNote
    }
    override fun lectorLessonOptOutSubject(eventTitle: String) = "Lesson unsubscription: $eventTitle"
    override fun lectorLessonOptOutBody(contactName: String, eventTitle: String, lessonDate: LocalDate, isLate: Boolean, occupiedSpots: Int, capacity: Int): String {
        val lateNote = if (isLate) " (late cancellation)" else ""
        return "$contactName unsubscribed from a lesson of \"$eventTitle\" on $lessonDate$lateNote.\n\nLesson occupancy: $occupiedSpots / $capacity spots"
    }
    override fun waitlistConfirmationSubject(eventTitle: String) = "You are a substitute: $eventTitle"
    override val waitlistConfirmationHeading = "You are on the waitlist"
    override fun waitlistConfirmationBody(eventTitle: String, contactName: String) =
        "Hello $contactName,\n\nyou have been added as a substitute for $eventTitle. As soon as a spot frees up we will move you to the participants and send payment details. Until then you pay nothing."
    override fun waitlistPromotionSubject(eventTitle: String, eventDate: String) =
        "A spot opened up: $eventTitle – $eventDate"
    override val waitlistPromotionHeading = "You moved up from the waitlist!"
    override fun waitlistPromotionIntro(contactName: String, eventTitle: String) =
        "Hello $contactName,\n\na spot opened up for $eventTitle and you are now a participant. Please pay using the details below."

    override fun walletCreditedSubject(amount: String) = "Wallet credit of $amount CZK added"
    override fun walletCreditedBody(walletCode: String, creditedAmount: String, newBalance: String, resetDate: String, walletLink: String) = """
        <p>A credit of <strong>$creditedAmount CZK</strong> has been added to your wallet.</p>
        <p style="margin:16px 0">Your wallet code:</p>
        <p style="margin:8px 0;text-align:center"><span style="font-family:'Courier New',monospace;font-size:1.3em;font-weight:bold;letter-spacing:3px;background:#f3f4f6;border:1px solid #d1d5db;border-radius:6px;padding:10px 20px;display:inline-block">$walletCode</span></p>
        <p style="margin:16px 0">Current balance: <strong>$newBalance CZK</strong> &nbsp;·&nbsp; Valid until <strong>$resetDate</strong></p>
        <p>Enter this code at your next reservation, or <a href="$walletLink">check your balance online</a>.</p>
    """.trimIndent()
    override fun walletAppliedSubject() = "Wallet credit applied"
    override fun walletAppliedBody(walletCode: String, deductedAmount: String, remainingBalance: String, walletLink: String) = """
        <p>A credit of <strong>$deductedAmount CZK</strong> was deducted from your wallet.</p>
        <p>Remaining balance: <strong>$remainingBalance CZK</strong></p>
        <p style="margin:16px 0">Your wallet code for the next reservation:</p>
        <p style="margin:8px 0;text-align:center"><span style="font-family:'Courier New',monospace;font-size:1.3em;font-weight:bold;letter-spacing:3px;background:#f3f4f6;border:1px solid #d1d5db;border-radius:6px;padding:10px 20px;display:inline-block">$walletCode</span></p>
        <p><a href="$walletLink">Check wallet balance</a></p>
    """.trimIndent()
    override fun walletResetWarningSubject(resetDate: String) = "Your wallet credit will be reset on $resetDate"
    override fun walletResetWarningBody(currentBalance: String, walletCode: String, resetDate: String, walletLink: String) = """
        <p>Your wallet credit of <strong>$currentBalance CZK</strong> will be zeroed on <strong>$resetDate</strong>.</p>
        <p style="margin:16px 0">Your wallet code:</p>
        <p style="margin:8px 0;text-align:center"><span style="font-family:'Courier New',monospace;font-size:1.3em;font-weight:bold;letter-spacing:3px;background:#f3f4f6;border:1px solid #d1d5db;border-radius:6px;padding:10px 20px;display:inline-block">$walletCode</span></p>
        <p>Make sure to use your credit before this date. <a href="$walletLink">Check wallet balance</a></p>
    """.trimIndent()

    override fun awaitingConfirmationSubject(title: String, term: String) = "Request received: $title \u2013 $term"
    override val awaitingConfirmationHeading = "Thank you, we have received your request"
    override fun awaitingConfirmationBody(contactName: String, title: String, term: String, seatCount: Int, totalPrice: Double) =
        "Hello $contactName,\n\nwe have received your request ($title, $term). The babysitter still has to confirm it. " +
            "As soon as they do, we will send you a confirmation with payment details. Until then, please don't treat the booking as certain and don't pay anything yet.\n\n" +
            "Number of children: $seatCount\nPrice: ${if (isFreePrice(totalPrice)) "free" else "${formatEmailAmount(totalPrice)} CZK"}"
    override fun paymentStateLine(state: PaymentState, unpaidAmount: Double, confirmation: ProviderConfirmation.State) = when (state) {
        PaymentState.PAID -> "Payment: paid"
        PaymentState.AWAITING_TRANSFER -> "Payment: bank transfer (${formatEmailAmount(unpaidAmount)} CZK). " + when (confirmation) {
            ProviderConfirmation.State.PENDING -> "The parent gets the payment details once you confirm."
            ProviderConfirmation.State.CONFIRMED -> "The parent got the payment details with the confirmation."
            ProviderConfirmation.State.DECLINED -> "The parent hasn't got the payment details yet."
        }
        PaymentState.ON_SITE -> "Payment: on site \u2014 collect ${formatEmailAmount(unpaidAmount)} CZK"
    }
    override fun confirmationRequestSubject(title: String, term: String) = "Please confirm: $title \u2013 $term"
    override fun confirmationRequestIntro(title: String, term: String) =
        "Hello,\n\nthere is a new request: $title, $term. The parent will count on it once you confirm."
    override val confirmationRequestContactHeading = "Parent"
    override fun confirmationRequestSeats(seatCount: Int) = "Number of children: $seatCount"
    override val confirmationRequestButton = "Confirm or decline"
    override val confirmationRequestNote =
        "The link opens a page with the details where you confirm (or decline) the booking. Just opening it confirms nothing. After you confirm, the parent gets the confirmation and payment details."
    override fun confirmationResultSubject(confirmed: Boolean, title: String, term: String, contactName: String) =
        if (confirmed) "Confirmed: $title \u2013 $term ($contactName)"
        else "Babysitter can't make it: $title \u2013 $term ($contactName)"
    override fun confirmationResultIntro(confirmed: Boolean, resolvedBy: String, byAdmin: Boolean, title: String, term: String) = when {
        confirmed && byAdmin -> "$resolvedBy confirmed $title, $term in the administration. The parent has been sent the confirmation with payment details."
        confirmed -> "The babysitter ($resolvedBy) confirmed $title, $term. The parent has been sent the confirmation with payment details."
        else -> "The babysitter ($resolvedBy) can't make it to $title, $term."
    }
    override val confirmationResultDeclinedNote =
        "The parent hasn't been told anything yet and the booking still holds the place. Please find another babysitter (then confirm it in the daily overview in the administration), or cancel the booking."
    override fun confirmationResultContact(contactName: String, contactEmail: String, contactPhone: String?, seatCount: Int) =
        "Parent: $contactName\nE-mail: $contactEmail" + (if (contactPhone != null) "\nPhone: $contactPhone" else "") + "\nNumber of children: $seatCount"
    override fun confirmationResultAdminLink(url: String) = "Booking in the administration: $url"
    override val yes = "yes"
    override val no = "no"
}

/** „1 lekce“, „3 lekce“, „8 lekcí“. */
private fun lessonCountCs(count: Int): String = when (count) {
    1 -> "1 lekce"
    in 2..4 -> "$count lekce"
    else -> "$count lekcí"
}

/**
 * Částka do mailu bez zbytečné nuly: 150.0 → „150“, 337.5 → „337,50“. Hlídání se
 * počítá po čtvrthodinách, takže haléře v ceně být můžou.
 */
internal fun formatEmailAmount(amount: Double): String {
    val cents = kotlin.math.round(amount * 100).toLong()
    val whole = cents / 100
    val rest = kotlin.math.abs(cents % 100)
    return if (rest == 0L) "$whole" else "$whole,${rest.toString().padStart(2, '0')}"
}
