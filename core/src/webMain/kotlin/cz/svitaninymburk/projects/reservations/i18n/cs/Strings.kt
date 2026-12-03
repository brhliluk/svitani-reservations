package cz.svitaninymburk.projects.reservations.i18n.cs

import cz.svitaninymburk.projects.reservations.reservation.PaymentState
import cz.svitaninymburk.projects.reservations.reservation.ProviderConfirmation
import cz.svitaninymburk.projects.reservations.audit.AuditEventType
import cz.svitaninymburk.projects.reservations.i18n.AppStrings
import cz.svitaninymburk.projects.reservations.i18n.CsErrorStrings
import cz.svitaninymburk.projects.reservations.i18n.ErrorStrings
import cz.svitaninymburk.projects.reservations.util.hourMinute
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number

object CsStrings : AppStrings, ErrorStrings by CsErrorStrings {
    override val locale = "cs"
    override val logIn = "Přihlásit se"
    override val reserve = "Rezervovat"
    override val dashboard = "Přehled"
    override val contact = "Kontakt"
    override val myReservations = "Moje rezervace"
    override val wallet = "Peněženka"
    override val noUpcomingReservations = "Zatím nemáš žádné nadcházející rezervace."

    // Dashboard
    override val listView = "Seznam"
    override val calendarView = "Kalendář"
    override val backToDashboard = "Zpět na přehled"

    // Headers
    override val allEvents = "Všechny akce"
    override val openCourses = "Otevřené kroužky"
    override val upcomingEvents = "Nadcházející akce"
    override val individualEvents = "Jednotlivé termíny"

    // States
    override val noEventsFoundForFilter = "Pro tento výběr nejsou vypsané žádné termíny."

    // Filter
    override val filter = "Filtr"
    override val clearFilterTooltip = "Kliknutím zrušíte filtr"
    override val filterIsActive: (String) -> String = { "Filtr: $it" }
    override val dashboardSearchPlaceholder = "Hledat akci, kroužek nebo datum…"
    override val noEventsMatchSearch: (String) -> String = { "Hledání „$it“ nic nenašlo." }
    override val copyEventLink = "Kopírovat odkaz na událost"
    override val copySeriesLink = "Kopírovat odkaz na kurz"
    override val copyLessonLink = "Kopírovat odkaz na tuto lekci"
    override val copyInstanceLink = "Kopírovat odkaz na tento termín"

    // Cards
    override val course = "Kroužek"
    override val courseLessons = "lekcí"
    override val courseSignUp = "Přihlásit se"
    override val showCourseLessons = "Zobrazit lekce"
    override val hideCourseLessons = "Skrýt lekce"
    override val partOfCourse = "Součást kurzu"
    override val detail = "Detail"
    override val priceLabel = "Cena"
    override val maxCapacity = "Max"

    // Forms
    override val nameLabel = "Jméno"
    override val nameHint = "Jan"
    override val surnameLabel = "Příjmení"
    override val surnameHint = "Novák"
    override val emailLabel = "Email"
    override val emailHint = "jan.novak@email.cz"
    override val phoneLabel = "Telefon"
    override val phoneHint = "+420 123 456 789"
    override val phoneHintAlt = "Včetně předvolby, např. +420"
    override val seatCountLabel = "Počet míst"
    override val seatCountMaxReached: (Int) -> String = { "K dispozici je jen $it míst" }
    override val ownerEmailsLabel = "E-maily vlastníků / osob zodpovědných za akci"
    override val ownerEmailPlaceholder = "E-mail"
    override val addOwnerEmailButton = "Přidat vlastníka"

    // Reservation Detail
    override val eventNoLongerAvailable = "Událost již není dostupná"
    override val reservationSummary = "Souhrn rezervace"
    override val status = "Stav"
    override val name = "Jméno"
    override val totalPrice = "Cena celkem"
    override val cancelReservation = "Zrušit rezervaci"
    override val cancelReservationConfirmBody = "Opravdu chcete zrušit tuto rezervaci? Tato akce je nevratná."
    override val claimReservation = "Přidat do mých rezervací"
    override val claimReservationHint = "Rezervace se naváže na váš účet. Termíny kurzu a omluvenky pak uvidíte jen po přihlášení."
    override val claimReservationSuccess = "Rezervace je teď ve vašich rezervacích"

    override val claimOfferTitle = "Máme tu vaše rezervace"
    override fun claimOfferBody(count: Int) = when (count) {
        1 -> "Na váš e-mail máme jednu rezervaci, která zatím není navázaná na účet. Chcete si ji přidat mezi svoje rezervace?"
        in 2..4 -> "Na váš e-mail máme $count rezervace, které zatím nejsou navázané na účet. Chcete si je přidat mezi svoje rezervace?"
        else -> "Na váš e-mail máme $count rezervací, které zatím nejsou navázané na účet. Chcete si je přidat mezi svoje rezervace?"
    }
    override val claimOfferHint = "Pošleme vám potvrzovací odkaz na e-mail — tím ověříme, že adresa patří vám."
    override val claimOfferConfirm = "Poslat potvrzovací odkaz"
    override val claimOfferLater = "Teď ne"
    override val claimOfferEmailSent = "Odkaz jsme poslali na váš e-mail"
    override val claimConfirmTitle = "Přidání rezervací k účtu"
    override val claimConfirmLoading = "Přidáváme rezervace k vašemu účtu…"
    override fun claimConfirmSuccess(count: Int) = when (count) {
        1 -> "Přidali jsme k vašemu účtu jednu rezervaci."
        in 2..4 -> "Přidali jsme k vašemu účtu $count rezervace."
        else -> "Přidali jsme k vašemu účtu $count rezervací."
    }
    override fun claimConfirmPartial(claimed: Int, skipped: Int) =
        "Přidali jsme $claimed z ${claimed + skipped} rezervací. Zbytku mezitím skončila akce, nebo už je navázaný na jiný účet."
    override val claimConfirmNothingAdded = "Nakonec nebylo co přidat — rezervacím mezitím skončila akce, nebo už jsou navázané na účet."
    override val claimConfirmAlreadyDone = "Tenhle odkaz už byl použitý. Rezervace jsou ve vašem účtu."
    override val claimConfirmOpenMyReservations = "Moje rezervace"
    override val qrPayment = "Platba QR kódem"
    override val shareOrDownload = "Kliknutím sdílet / stáhnout"
    override val accountNumber = "Číslo účtu"
    override val variableSymbol = "VS"
    override val reservationCancelledMessage = "Tato rezervace je zrušena."
    override val reservationPaidMessage = "Vše je uhrazeno. Těšíme se na vás!"
    override val reservationFreeMessage = "Tato akce je zdarma. Těšíme se na vás!"
    override val reservationWaitlistedMessage = "Zatím nic neplatíte. Platební údaje pošleme, až se pro vás uvolní místo."

    override val reservationAwaitingProviderTitle = "Čeká na potvrzení"
    override val reservationAwaitingProviderSubtitle = "Hlídání ještě musí potvrdit chůva"
    override val reservationAwaitingProviderMessage = "Zatím nic neplaťte. Jakmile chůva potvrdí, pošleme vám e-mail s potvrzením a platebními údaji."
    override val awaitingProviderStatus = "Čeká na potvrzení"

    override val providerConfirmTitle = "Potvrzení hlídání"
    override val providerConfirmLoading = "Načítám…"
    override val providerConfirmParent = "Rodič"
    override fun providerConfirmSeats(count: Int) = "Počet dětí: $count"
    override fun providerConfirmPayment(state: PaymentState, amount: String, confirmation: ProviderConfirmation.State) = when (state) {
        PaymentState.PAID -> "Zaplaceno"
        PaymentState.AWAITING_TRANSFER -> "Převodem ($amount). " + when (confirmation) {
            ProviderConfirmation.State.PENDING -> "Platební údaje rodič dostane, až hlídání potvrdíte."
            ProviderConfirmation.State.CONFIRMED -> "Platební údaje rodič dostal s potvrzením."
            ProviderConfirmation.State.DECLINED -> "Platební údaje rodič zatím nedostal."
        }
        PaymentState.ON_SITE -> "Platí se na místě — vybrat $amount"
    }
    override val providerConfirmQuestion = "Můžete hlídat?"
    override val providerConfirmAccept = "Potvrzuji"
    override val providerConfirmDecline = "Nemůžu"
    override val providerConfirmDeclineQuestion = "Opravdu nemůžete? Dáme vědět do centra, rodič zatím nic nedostane."
    override val providerConfirmDeclineYes = "Ano, nemůžu"
    override val providerConfirmBack = "Zpět"
    override val providerConfirmAcceptedByYou = "Potvrzeno, děkujeme. Rodič teď dostane potvrzení s platebními údaji."
    override val providerConfirmDeclinedByYou = "Díky za odpověď. Dali jsme vědět do centra. Kdyby to nakonec šlo, můžete hlídání ještě potvrdit."
    override val providerConfirmAcceptedByAdmin = "Hlídání už potvrdilo centrum."
    override fun providerConfirmAcceptedByOther(email: String) = "Hlídání už je potvrzené ($email)."
    override fun providerConfirmDeclinedByOther(email: String) = "Z adresy $email přišlo „Nemůžu“. Jestli hlídat můžete, potvrďte to."
    override val providerConfirmCancelled = "Rezervace byla zrušena, není co potvrzovat."
    override val copied = "Zkopírováno"

    // Reservation Statuses
    override val reservationCreated = "Rezervace vytvořena"
    override val waitingForPayment = "Čekáme na platbu"
    override val unpaid = "Nezaplaceno"
    override val reservationConfirmed = "Rezervace potvrzena"
    override val everythingIsOK = "Vše je v pořádku"
    override val paid = "Zaplaceno"
    override val reservationCancelled = "Rezervace zrušena"
    override val reservationNotValid = "Tato rezervace není platná"
    override val cancelled = "Stornováno"
    override val reservationRejected = "Rezervace zamítnuta"
    override val reservationNotApproved = "Organizátor rezervaci neschválil"
    override val rejected = "Zamítnuto"
    override val copyright = "© 2026 Spolu v Nymburce, z.s."

    override val reservationClosed = "Rezervace jsou uzavřeny."

    // Reservation errors
    override val reservationFailed: (String) -> String = { "Rezervace se nezdařila: $it" }
    override val reservationOutcomeUnknown =
        "Spojení se serverem se přerušilo, takže nevíme, jestli rezervace prošla. " +
            "Zkontrolujte si prosím e-mail nebo Moje rezervace, než to zkusíte znovu."
    override val duplicateReservationTitle = "Rezervaci už máte"
    override val duplicateReservationConfirm = "Rezervovat i tak"

    // Auth messages
    override val registrationSuccess = "Registrace proběhla, jste přihlášení."
    override val forgotPasswordEmailSent = "Email s instrukcemi ke změně hesla byl odeslán."

    // Auth dialog labels
    override val loginTitle = "Přihlášení"
    override val passwordLabel = "Heslo"
    override val forgotPasswordLink = "Zapomněli jste heslo?"
    override val noAccountYet = "Ještě nemáte účet?"
    override val signUpLink = "Zaregistrujte se"
    override val registerTitle = "Nová registrace"
    override val registerSubtitle = "Zadejte platný email, na který vám budeme posílat potvrzení a QR kódy."
    override val passwordConfirmLabel = "Heslo znovu"
    override val passwordMinLengthNote = "min. 6 znaků"
    override val passwordMismatchError = "Hesla se neshodují"
    override val createAccountButton = "Vytvořit účet"
    override val alreadyHaveAccount = "Už máte účet?"
    override val signInLink = "Přihlaste se"
    override val forgotPasswordTitle = "Obnova hesla"
    override val forgotPasswordSubtitle = "Zadejte email, se kterým jste se registrovali. Pošleme vám odkaz pro nastavení nového hesla."
    override val sendInstructionsButton = "Odeslat instrukce"
    override val backToLoginLink = "Zpět na přihlášení"

    // Accessibility labels
    override val ariaOpenMenu = "Otevřít navigaci"
    override val ariaCapacityProgress: (Int, Int) -> String = { occupied, capacity -> "Obsazenost: $occupied z $capacity míst" }

    // Reservation Modal
    override val reservationFor: (String) -> String = { "Rezervace: $it" }
    override val formTotalPrice = "Celková cena"
    override val free = "Zdarma"
    override val currency = "Kč"
    override val persons = "osob"
    override val moreDetails = "Další údaje"
    override val requiredFieldLegend = "* Povinné pole"
    override val paymentType = "Typ platby"
    override val bankTransfer = "Převodem"
    override val onSite = "Hotově na místě"
    override val cancel = "Zrušit"
    override val close = "Zavřít"
    override val retry = "Zkusit znovu"
    override val timeRangeHint: (String, String) -> String = { from, to -> "Rozsah: $from–$to" }
    override val timeRangeError = "Čas je mimo povolený rozsah"
    override val customFieldRequiredError = "Vyplňte prosím toto pole"
    override val resetPasswordTitle = "Nové heslo"
    override val resetPasswordNewLabel = "Zadejte nové heslo"
    override val resetPasswordConfirmLabel = "Potvrzení hesla"
    override val resetPasswordSubmit = "Uložit heslo"
    override val customFieldCheckboxRequiredError = "Bez zaškrtnutí nelze rezervovat"
    override val numberRangeHint: (String, String) -> String = { min, max -> "($min–$max)" }
    override val numberRangeError: (String, String) -> String = { min, max -> "Hodnota musí být mezi $min a $max" }

    // Calendar
    override val more: (Int) -> String = { "+$it další" }

    // Admin Dashboard
    override val dashboardWelcome = "Vítejte zpět! Takhle to aktuálně vypadá s vašimi rezervacemi."
    override val dashboardTodayParticipants = "Dnešní účastníci"
    override val dashboardPendingPayment = "Čeká na platbu"
    override val dashboardPendingPaymentsDesc: (Int) -> String = { "Celkem $it rezervací" }
    override val dashboardFreeSpots = "Volná místa"
    override val dashboardFreeSpotsDesc = "Na akcích v tomto týdnu"
    override val dashboardUpcomingEvents = "Nejbližší události"
    override val dashboardNoUpcomingEvents = "Žádné nadcházející události."
    override val dashboardShowAllEvents = "Zobrazit vše"
    override val dashboardPendingReservations = "Poslední neuhrazené rezervace"
    override val dashboardAllPaid = "Všechny rezervace jsou uhrazené!"

    // Admin Reservations Screen
    override val allReservations = "Všechny rezervace"
    override val reservationsSubtitle = "Přehled a správa všech přihlášek"
    override val search = "Hledat"
    override val searchPlaceholder = "Hledat jméno, e-mail nebo VS..."
    override val clearSearch = "Zrušit vyhledávání"
    override val tableHeaderEvent = "Událost / Kurz"
    override val noReservationsForSearch: (String) -> String = { "Nebyly nalezeny žádné rezervace pro '$it'." }
    override val noReservations = "Zatím neexistují žádné rezervace."
    override val showCancelledReservations = "Zobrazit zrušené"

    // Admin Layout / Sidebar
    override val adminPanel = "Admin Panel"
    override val adminNavTitle = "Administrace"
    override val navSchedule = "Rozvrh"
    override val adminScheduleSubtitle = "Všechny akce a lekce kurzů podle času konání"
    override val scheduleEmpty = "Žádné události k zobrazení."
    override val tableHeaderType = "Typ"
    override val navEvents = "Události a Kurzy"
    override val navReservations = "Rezervace"
    override val navUsers = "Uživatelé"
    override val logOut = "Odhlásit se"
    override val viewAsUser = "Zobrazit jako uživatel"
    override val adminPanelLink = "Admin panel"

    // Admin Payments Screen
    override val navPayments = "Platby"
    override val allPayments = "Zpracované platby"
    override val paymentsSubtitle = "Přehled všech zaznamenaných plateb"
    override val tableHeaderProcessedAt = "Datum a čas"
    override val tableHeaderContactName = "Rezervace"
    override val tableHeaderAmount = "Částka"
    override val tableHeaderPaymentType = "Typ platby"
    override val tableHeaderPaymentSource = "Zdroj"
    override val paymentSourceAutoFio = "Automaticky"
    override val paymentSourceManualAdmin = "Manuálně"
    override val paymentTypeBankTransfer = "Bankovní převod"
    override val paymentTypeCash = "Hotově"
    override val paymentTypeFree = "Zdarma"
    override val noPayments = "Zatím nebyly zaznamenány žádné platby."

    // Historie událostí (audit log)
    override val auditTitle = "Historie"
    override val auditSubtitle = "Přihlášky, odhlášky, platby, odeslané e-maily a úpravy akce"
    override val auditShow = "Zobrazit historii"
    override val auditHide = "Skrýt historii"
    override val auditEmpty = "Zatím tu není žádný záznam."
    override val auditColumnTime = "Kdy"
    override val auditColumnEvent = "Co se stalo"
    override val auditColumnWho = "Koho se týká"
    override val auditColumnDetail = "Podrobnosti"
    override val auditFilterAll = "Vše"
    override val auditCategoryReservation = "Rezervace"
    override val auditCategoryEmail = "E-maily"
    override val auditCategoryPayment = "Platby"
    override val auditCategoryManagement = "Správa akce"
    override val auditOutcomeFailure = "Neodesláno"
    override val auditOpenReservation = "Otevřít rezervaci"
    override val auditOpenLesson = "Otevřít lekci"
    override val auditOpenWallet = "Otevřít peněženku"
    override val auditResend = "Poslat e-mail znovu"
    override val auditResendConfirmTitle = "Poslat e-mail znovu?"
    override fun auditResendConfirmBody(recipient: String) = "E-mail se znovu odešle na $recipient."
    override val auditResendConfirmNote =
        "Obsah se sestaví z aktuálního stavu rezervace, takže QR kód nese dnešní nedoplatek."
    override val auditResendConfirm = "Poslat znovu"
    override fun auditResendSuccess(recipient: String) = "E-mail odeslán na $recipient."
    override fun auditEventLabel(type: AuditEventType): String = when (type) {
        AuditEventType.RESERVATION_CREATED -> "Nová rezervace"
        AuditEventType.RESERVATION_WAITLIST_JOINED -> "Zápis do pořadníku"
        AuditEventType.RESERVATION_WAITLIST_PROMOTED -> "Posun z pořadníku"
        AuditEventType.RESERVATION_CANCELLED -> "Storno rezervace"
        AuditEventType.RESERVATION_CANCEL_REJECTED -> "Odmítnuté storno"
        AuditEventType.RESERVATION_CLAIMED -> "Přidání rezervace k účtu"
        AuditEventType.LECTURER_LINKED -> "Lektor připojil adresu k účtu"
        AuditEventType.RESERVATION_LESSON_OPT_OUT -> "Omluvenka z lekce"
        AuditEventType.RESERVATION_LESSON_OPT_OUT_REVOKED -> "Omluvenka vzata zpět"
        AuditEventType.RESERVATION_PROVIDER_CONFIRMED -> "Potvrzeno chůvou"
        AuditEventType.RESERVATION_PROVIDER_DECLINED -> "Chůva nemůže"
        AuditEventType.LESSON_RESCHEDULED -> "Lekce přesunuta"
        AuditEventType.LESSON_CANCELLED -> "Lekce zrušena"
        AuditEventType.EVENT_CANCELLED -> "Akce zrušena"
        AuditEventType.DEFINITION_CREATED -> "Šablona vytvořena"
        AuditEventType.DEFINITION_UPDATED -> "Šablona upravena"
        AuditEventType.DEFINITION_DELETED -> "Šablona smazána"
        AuditEventType.EVENT_CREATED -> "Akce vytvořena"
        AuditEventType.EVENT_UPDATED -> "Akce upravena"
        AuditEventType.EVENT_PUBLISHED -> "Akce zveřejněna"
        AuditEventType.EVENT_UNPUBLISHED -> "Akce skryta"
        AuditEventType.EVENT_DELETED -> "Akce smazána"
        AuditEventType.SERIES_CREATED -> "Kurz vytvořen"
        AuditEventType.SERIES_UPDATED -> "Kurz upraven"
        AuditEventType.SERIES_PUBLISHED -> "Kurz zveřejněn"
        AuditEventType.SERIES_UNPUBLISHED -> "Kurz skryt"
        AuditEventType.SERIES_DELETED -> "Kurz smazán"
        AuditEventType.LESSON_CREATED -> "Lekce přidána"
        AuditEventType.LESSON_UPDATED -> "Lekce upravena"
        AuditEventType.LESSON_PUBLISHED -> "Lekce zveřejněna"
        AuditEventType.LESSON_UNPUBLISHED -> "Lekce skryta"
        AuditEventType.LESSON_DELETED -> "Lekce smazána"
        AuditEventType.PAYMENT_PAIRED_AUTO -> "Platba spárována z banky"
        AuditEventType.PAYMENT_PAIRED_MANUAL -> "Platba potvrzena ručně"
        AuditEventType.PAYMENT_PARTIAL -> "Nedoplatek"
        AuditEventType.PAYMENT_UNMATCHED -> "Nespárovaná platba"
        AuditEventType.PAYMENT_REFUNDED -> "Vrácení kreditu"
        AuditEventType.EMAIL_RESERVATION_CONFIRMATION -> "E-mail: potvrzení rezervace"
        AuditEventType.EMAIL_CANCELLATION_NOTICE -> "E-mail: storno"
        AuditEventType.EMAIL_PAYMENT_RECEIVED -> "E-mail: platba přijata"
        AuditEventType.EMAIL_PAYMENT_NOT_PAID_IN_FULL -> "E-mail: nedoplatek"
        AuditEventType.EMAIL_PASSWORD_RESET -> "E-mail: reset hesla"
        AuditEventType.EMAIL_LESSON_RESCHEDULED -> "E-mail: lekce přesunuta"
        AuditEventType.EMAIL_LESSON_CANCELLED -> "E-mail: lekce zrušena"
        AuditEventType.EMAIL_REMAINING_LESSONS_CANCELLED -> "E-mail: zbytek kurzu zrušen"
        AuditEventType.EMAIL_LESSON_OPT_OUT -> "E-mail: omluvenka"
        AuditEventType.EMAIL_WAITLIST_CONFIRMATION -> "E-mail: zápis do pořadníku"
        AuditEventType.EMAIL_WAITLIST_PROMOTION -> "E-mail: posun z pořadníku"
        AuditEventType.EMAIL_RESERVATION_CLAIM -> "E-mail: odkaz na přidání rezervací k účtu"
        AuditEventType.EMAIL_AWAITING_PROVIDER_CONFIRMATION -> "E-mail: čeká na potvrzení chůvou"
        AuditEventType.EMAIL_PROVIDER_CONFIRMATION_REQUEST -> "E-mail chůvě: prosba o potvrzení"
        AuditEventType.EMAIL_PROVIDER_CONFIRMATION_RESULT -> "E-mail centru: odpověď chůvy"
        AuditEventType.EMAIL_LECTOR_RESERVATION -> "E-mail lektorovi: nová rezervace"
        AuditEventType.EMAIL_LECTOR_CANCELLATION -> "E-mail lektorovi: storno"
        AuditEventType.EMAIL_LECTOR_LESSON_OPT_OUT -> "E-mail lektorovi: omluvenka"
        AuditEventType.EMAIL_LECTOR_ASSIGNED -> "E-mail lektorovi: přiřazení"
        AuditEventType.EMAIL_LECTOR_LESSON_RESCHEDULED -> "E-mail lektorovi: přesun lekce"
        AuditEventType.EMAIL_LECTOR_LESSON_CANCELLED -> "E-mail lektorovi: zrušení lekce"
        AuditEventType.EMAIL_LECTOR_COURSE_CANCELLED -> "E-mail lektorovi: zrušení kurzu"
        AuditEventType.EMAIL_WALLET_CREDITED -> "E-mail: připsán kredit"
        AuditEventType.EMAIL_WALLET_APPLIED -> "E-mail: uplatněn kredit"
        AuditEventType.EMAIL_WALLET_RESET_WARNING -> "E-mail: kredit brzy propadne"
    }
    override val paginationPrevious = "Předchozí"
    override val paginationNext = "Další"
    override val paginationPageOf: (Int, Int) -> String = { current, total -> "Strana $current z $total" }

    // Admin Events Screen
    override val adminEventsSubtitle = "Správa katalogu a otevírání nových termínů"
    override val showPastLabel = "Zobrazit proběhlé"
    override val badgePast = "Proběhlo"
    override val createNew = "Vytvořit novou"
    override val emptyTemplates = "Zatím tu nic není. Vytvořte první šablonu!"
    override val noDates = "Bez termínů"
    override val datesCount: (Int) -> String = { "$it termínů" }
    override val addDate = "Termín"
    override val adminCourse = "Kurz"
    override val noInstancesMessage = "Žádné termíny. Vytvořte první kliknutím na + Termín nebo + Kurz."
    override val badgeOneTime = "Jednorázovka"
    override val capacityFull = "PLNO"
    override val showLess = "Zobrazit méně"
    override val loadingError: (String) -> String = { "Chyba načítání: $it" }
    override val tooltipEditDefinition = "Upravit šablonu"
    override val tooltipDeleteDefinition = "Smazat šablonu"
    override val tooltipEditEvent = "Upravit"
    override val tooltipPublish = "Zveřejnit"
    override val tooltipHide = "Skrýt"
    override val tooltipDeleteEvent = "Smazat"

    // Reservation Deadline (Admin Form)
    override val reservationDeadlineSection = "Uzávěrka rezervací"
    override val reservationDeadlineActive = "Aktivní uzávěrka"
    override val reservationDeadlineTypeLabel = "Typ uzávěrky"
    override val reservationDeadlineTypeHours = "Počet hodin před začátkem"
    override val reservationDeadlineTypeTime = "Konkrétní čas (den + hodina)"
    override val reservationDeadlineHoursLabel = "Hodin před začátkem"
    override val reservationDeadlineDaysBeforeLabel = "Dní předem (0 = stejný den)"
    override val reservationDeadlineTimeOfDayLabel = "Čas uzávěrky"
    override val reservationDeadlineMessageLabel = "Zpráva po uzávěrce (volitelná)"
    override val reservationDeadlineMessagePlaceholder = "Rezervace jsou uzavřeny, kontaktujte nás telefonicky."

    // Shared Admin Form Elements
    override val descriptionLabel = "Popis"
    override val basicInfoHeading = "Základní údaje"
    override val defaultPriceLabel = "Výchozí cena"
    override val capacityPersonLabel = "Kapacita osob"
    override val defaultDurationLabel = "Výchozí délka"
    override val durationLabel = "Délka"
    override val hours = "h"
    override val minutes = "min"
    override val allowedPaymentsLabel = "Povolené platby"
    override val paymentOnSite = "Na místě"
    override val templateSelectionLabel = "Ze které šablony vycházíme?"
    override val templatePlaceholder = "-- Vyberte šablonu --"
    override val noTemplatesHeading = "Žádné šablony"
    override val createTemplateButton = "Vytvořit šablonu"
    override val errorToast: (String) -> String = { "Chyba: $it" }
    override val toastTemplatesLoadError: (String) -> String = { "Chyba při načítání šablon: $it" }
    override val showAttendeeCount = "Zobrazovat počet účastníků veřejnosti"
    override val showAttendeeCountHint = "Pokud je vypnuto, počet přihlášených účastníků nebude veřejně zobrazen."
    override val allowMultipleSeats = "Umožnit rezervaci více míst"
    override val allowMultipleSeatsHint = "Pokud je vypnuto, rezervační formulář pole Počet míst skryje a rezervuje se vždy 1 místo."
    override val dropInLabel = "Zobrazit jako drop-in lekci v přehledu"
    override val dropInDescription = "Lekce se zobrazí v přehledu akcí jako samostatně rezervovatelná s přiřazenou cenou."

    // Event Definition Form
    override val eventNameLabel = "Název (např. Jóga pro začátečníky)"
    override val newTemplateTitle = "Nová šablona události"
    override val newTemplateSubtitle = "Vytvořte základní definici, ze které pak budete vypisovat termíny."
    override val recurrenceTypeLabel = "Typ opakování"
    override val recurrenceNone = "Žádné"
    override val recurrenceDaily = "Denně"
    override val recurrenceWeekly = "Týdně"
    override val recurrenceMonthly = "Měsíčně"
    override val recurrenceEndLabel = "Opakovat do"
    override val customFieldsHeading = "Vlastní pole rezervačního formuláře"
    override val addFieldButton = "Přidat pole"
    override val addTextField = "Textové pole"
    override val addNumberField = "Číselné pole"
    override val addBooleanField = "Zaškrtávátko (Ano/Ne)"
    override val addTimeRangeField = "Časový úsek"
    override val noCustomFieldsMessage = "Zatím žádná vlastní pole. Lidé vyplní jen Jméno, E-mail a Telefon."
    override val fieldLabelLabel = "Zobrazený text (Label)"
    override val fieldRequired = "Povinné pole"
    override val fieldTypeText = "Typ: Text"
    override val fieldTypeNumber = "Typ: Číslo"
    override val fieldTypeBoolean = "Typ: Ano/Ne"
    override val fieldTypeTimeRange = "Typ: Časový úsek"
    override val fieldTimeMultiplierToggle = "Použít jako cenový multiplikátor (cena × počet osob × hodiny)"
    override val fieldPriceModifierEnabled = "Upravuje cenu"
    override val fieldFlatFeeLabel = "Připočtená cena, pokud zaškrtnuto (Kč)"
    override val fieldFlatFeeFormula = "Vzorec: základní cena + příplatek (když zaškrtnuto)"
    override val fieldPerUnitPriceLabel = "Cena za jednotku (Kč)"
    override val fieldPerUnitFormula = "Vzorec: základní cena + hodnota pole × cena za jednotku"
    override val fieldModifierNone = "Žádný"
    override val fieldModifierPerUnit = "Za jednotku"
    override val fieldModifierTiered = "Stupňovaná cena"
    override val fieldTieredAddTier = "+ Přidat stupeň"
    override val fieldTieredCountLabel = "Počet"
    override val fieldTieredPriceLabel = "Cena (Kč)"
    override val fieldTieredFallbackLabel = "Cena za jednotku nad poslední stupeň (Kč)"
    override val validationNameRequired = "Název je povinný"
    override val validationOwnerEmailRequired = "Je potřeba zadat alespoň jeden e-mail vlastníka"
    override val templateSavedToast = "Šablona úspěšně uložena!"

    // Event Instance Form
    override val newInstanceTitle = "Vypsat nový termín"
    override val newInstanceSubtitle = "Vyberte šablonu, nastavte datum a čas. Údaje můžete pro tento termín libovolně upravit."
    override val noTemplatesInstanceMessage = "Než vypíšete termín, musíte vytvořit alespoň jednu šablonu události."
    override val dateLabelField = "Datum konání"
    override val timeLabelField = "Čas začátku"
    override val overrideHeading = "Úpravy pro tento konkrétní termín"
    override val overrideDescription = "Tato pole jsou předvyplněná podle šablony. Pokud je změníte, změna se projeví pouze u tohoto jednoho termínu."
    override val instanceTitleLabel = "Název termínu"
    override val recurrencePreviewHeading: (Int) -> String = { "Náhled termínů ($it)" }
    override val recurrencePreviewError = "Datum konce je před datem začátku. Žádné termíny nevzniknou."
    override val createInstanceButton = "Vypsat termín"
    override val createInstancesButton: (Int) -> String = { "Vypsat $it termínů" }
    override val validationDateTimeRequired = "Musíte vybrat datum a čas konání."
    override val validationDateTimeFormat = "Neplatný formát data nebo času."
    override val validationNoDates = "Žádné termíny ke vytvoření."
    override val toastInstanceCreateError: (String, String) -> String = { dt, err -> "Chyba při vytváření termínu $dt: $err" }
    override val toastInstancesCreated: (Int) -> String = { "Vytvořeno $it termínů!" }
    override val toastInstanceCreated = "Termín byl úspěšně vypsán!"

    // Event publishing
    override val saveDraftButton = "Uložit koncept"
    override val statusPublished = "Zveřejněno"
    override val statusHidden = "Skryté"
    override val publishButton = "Zveřejnit"
    override val hideButton = "Skrýt"
    override val hideWithReservationsConfirm = "Termín zmizí z veřejnosti, existující rezervace zůstanou zachovány. Pokračovat?"
    override val toastPublished = "Termín byl zveřejněn"
    override val toastHidden = "Termín byl skryt"

    // Event Series Form
    override val newSeriesTitle = "Vytvořit kurz"
    override val newSeriesSubtitle = "Nastavte období a počet lekcí. Detaily jsou předvyplněné ze šablony."
    override val noTemplatesSeriesMessage = "Než vytvoříte kurz, musíte nejprve vytvořit šablonu události."
    override val startDateLabel = "Datum začátku"
    override val endDateLabel = "Datum konce"
    override val lessonCountLabel = "Počet lekcí"
    override val lessonDayLabel = "Den lekce (volitelné)"
    override val lessonTimeLabel = "Čas začátku lekce"
    override val lessonDayPlaceholder = "— Nevybráno —"
    override fun lessonScheduleText(dayIndex: Int, startTime: String, endTime: String) =
        "${everyDay.getOrElse(dayIndex) { "" }} $startTime–$endTime".trim()
    override val seriesOverrideHeading = "Úpravy pro tento kurz"
    override val seriesOverrideDescription = "Předvyplněno ze šablony. Změny se projeví pouze u tohoto kurzu."
    override val seriesTitleLabel = "Název kurzu"
    override val fullCoursePriceLabel = "Cena (celý kurz)"
    override val lessonPriceLabel = "Cena za lekci"
    override val lessonPriceHint = "Platí pro jednotlivé lekce. Prázdné = lekce se prodávají za cenu celého kurzu."
    override val seriesEditPropagationHint = "Změny se propíšou i do lekcí kurzu. Lekce, u kterých jste pole upravili samostatně, si svou hodnotu nechají."
    override val lessonPriceEditHint = "Změna přepíše cenu u všech lekcí kurzu. Prázdné = lekce se prodávají za cenu celého kurzu."
    override val createSeriesButton = "Vytvořit kurz"
    override val validationDatesRequired = "Musíte vyplnit datum začátku a konce."
    override val validationSeriesTitleRequired = "Název kurzu je povinný."
    override val validationStartDateFormat = "Neplatný formát data začátku."
    override val validationEndDateFormat = "Neplatný formát data konce."
    override val validationEndBeforeStart = "Datum konce musí být po datu začátku."
    override val validationAllLessonsExcluded = "Vyřadili jste všechny termíny — alespoň jeden musí zůstat."
    override val toastSeriesCreated = "Kurz byl úspěšně vytvořen!"

    // Unified Event Create Form
    override val newEventTitle = "Nová událost"
    override val newEventSubtitle = "Vytvořte jednorázovou, opakovanou událost nebo kurz"
    override val eventTypeHeading = "Typ události"
    override val eventTypeSingle = "Jednorázová"
    override val eventTypeRecurring = "Opakovaná"
    override val eventTypeCourse = "Kurz"
    override val createEventButton = "Vytvořit"
    override val toastEventCreated = "Událost byla úspěšně vytvořena!"
    override val pastStartConfirmTitle = "Termín je v minulosti"
    override val pastStartConfirmMessage: (String) -> String = { start ->
        "První termín ($start) už proběhl. Nezapomněli jste změnit datum? Proběhlé akce se v přehledu ve výchozím stavu nezobrazují."
    }
    override val pastStartConfirmButton = "Přesto vytvořit"
    override val toastEventsCreated: (Int) -> String = { "Vytvořeno $it termínů!" }
    override val toastCourseCreated = "Kurz byl úspěšně vytvořen!"
    override val validationTitleRequired = "Název události je povinný."
    override val validationDatesOrTimeRequired = "Musíte vyplnit datum a čas."
    override val validationCourseDatesRequired = "Musíte vyplnit datum začátku, konce a počet lekcí."

    // Event Create Choose
    override val chooseTypeTitle = "Jak chcete vypsat šablonu?"
    override val chooseTypeSubtitle = "Vyberte typ termínu"
    override val chooseTypeSubtitleWith: (String) -> String = { "Šablona: $it" }
    override val instanceCardTitle = "Jednorázový termín"
    override val instanceCardDescription = "Jednorázová akce s konkrétním datem a časem."
    override val seriesCardTitle = "Kurz / více lekcí"
    override val seriesCardDescription = "Opakující se kurz s více lekcemi v daném období."

    // Series lesson list
    override val seriesLessonsHeading = "Termíny kurzu"
    override val noLessonsYet = "Žádné termíny nebyly vygenerovány."
    override val tableHeaderDate = "Datum"
    override val tableHeaderTime = "Čas"
    override fun lessonPreviewHeading(count: Int) = "Termíny ($count)"
    override val lessonDateEditHint = "Datum lze upravit kliknutím"
    override val lessonIndividualLabel = "Lze individuálně"
    override val lessonIndividualOn = "Ano"
    override val lessonIndividualOff = "Ne"
    override val lessonIndividualTooltip = "Lekce bude dostupná k individuální rezervaci i bez přihlášení do celého kurzu"
    override val lessonIndividualBulkTooltip = "Zaškrtnutím všech povolíte individuální rezervaci každé lekce"
    override val lessonExcludeTooltip = "Vyřadit termín — lekce se nevytvoří"
    override val lessonRestoreTooltip = "Vrátit termín zpět"
    override val lessonExcludedBadge = "Vyřazeno"
    override fun lessonExcludedSummary(count: Int) = when (count) {
        1 -> "1 termín vyřazen"
        in 2..4 -> "$count termíny vyřazeny"
        else -> "$count termínů vyřazeno"
    }
    override val lessonActiveBadge = "Aktivní"
    override val lessonCancelledBadge = "Zrušeno"
    override val cancelLessonModalTitle = "Zrušit lekci?"
    override fun cancelLessonModalBody(date: String) = "Zrušit lekci dne $date? Přihlášení uživatelé dostanou email."
    override val cancelRefundsHeading = "Komu vrátit kredit"
    override val cancelRefundsHint = "Odškrtněte, komu kredit nevracet — třeba když mu peníze vrátíte převodem na účet."
    override val cancelRefundCourseBadge = "kurz"
    override val cancelRefundNothing = "nic k vrácení"
    override val cancelRefundsTotal = "Do peněženek celkem"
    override val toastLessonCancelled = "Lekce zrušena."
    override val cancelLessonButton = "Zrušit lekci"
    override val addLessonButton = "Přidat lekci"
    override val addLessonModalTitle = "Přidat lekci"
    override val addLessonDateLabel = "Datum"
    override val addLessonStartLabel = "Čas od"
    override val addLessonEndLabel = "Čas do"
    override val addLessonDropInLabel = "Lze rezervovat i jednotlivě (bez přihlášky na celý kurz)"
    override val addLessonInheritedFieldsNote = "Tato lekce převezme vlastní pole rezervačního formuláře nastavená u kurzu:"
    override val addLessonInvalidDateTime = "Vyplňte platné datum a časy (konec po začátku)."
    override val toastLessonAdded = "Lekce byla přidána."
    override val addLessonKindQuestion = "Pro koho je lekce?"
    override val addLessonKindCourse = "Součást kurzu"
    override fun addLessonKindCourseHint(seats: Int) =
        "Přihlášení na kurz ji mají v ceně (teď obsazeno míst: $seats). Když ji zrušíte, dostanou za ni kredit."
    override val addLessonKindOutside = "Mimo kurz"
    override val addLessonKindOutsideHint =
        "Přihlášení na kurz na ni nárok nemají. Rezervuje se a platí zvlášť — vznikne jako samostatná akce."
    override val addLessonExtraPriceLabel = "Cena lekce"
    override val addLessonExtraPriceMissing = "Zadejte cenu lekce mimo kurz."
    override val addLessonKindMissing = "Vyberte, jestli je lekce součástí kurzu, nebo mimo kurz."
    override val toastExtraLessonAdded = "Lekce mimo kurz byla přidána jako samostatná akce."
    override val seriesExtraLessonsHeading = "Lekce mimo kurz"
    override val seriesExtraLessonsHint = "Samostatné akce k tomuto kurzu. Přihlášení na kurz je v ceně nemají."
    override val lessonOptOut = "Odhlásit se z lekce"
    override val lessonOptOutConfirmTitle = "Odhlásit se z lekce?"
    override val lessonOptOutConfirmBody: (String) -> String = { date ->
        "Odhlásit se z lekce dne $date? Místo bude uvolněno pro ostatní."
    }
    override val lessonOptedOut = "Odhlášeno"
    override val lessonOptOutLate = "Pozdní odhlášení"
    override val toastLessonOptOut = "Odhlášení z lekce bylo zaznamenáno."
    override val lessonOptOutCreditInfo: (String) -> String = { amount ->
        "Do peněženky se vrátí $amount Kč."
    }
    override val lessonOptOutDeadlineInfo: (String) -> String = { deadline ->
        "Nárok na kredit platí do $deadline."
    }
    override val lessonOptOutCreditAfterPayment: (String) -> String = { amount ->
        "Kurz zatím není zaplacený. Kredit $amount Kč za tuhle lekci připíšeme do peněženky, jakmile platba dorazí."
    }
    override val lessonOptOutIrreversible = "Odhlášení nelze vzít zpět — místo se hned nabídne dalším zájemcům."
    override val errorLoadingTitle = "Chyba načítání"

    // Event Detail
    override val occupancyStatTitle = "Obsazenost"
    override val capacityFilled = "Kapacita naplněna"
    override val spotsRemaining: (Int) -> String = { "Zbývá $it míst" }
    override val revenueStatTitle = "Vybráno (Potvrzené)"
    override val revenueStatDesc = "Celkem od zaplacených"
    override val tableHeaderParticipant = "Účastník"
    override val tableHeaderSeats = "Místa"
    override val tableHeaderPaymentStatus = "Stav platby"
    override val tableHeaderActions = "Akce"
    override val noParticipants = "Zatím žádní přihlášení účastníci."
    override val addReservation = "Přidat rezervaci"
    override val addSubstitute = "Přidat náhradníka"
    override val statusOnSiteBadge = "Na místě"
    override val statusWaiting = "Nezaplaceno"
    override val paymentMethodCash = "Hotově"
    override val paymentMethodWallet = "Kreditem"
    override val paymentMethodBankTransferAndWallet = "Převodem + kreditem"
    override val paymentMethodCashAndWallet = "Hotově + kreditem"
    override val tooltipAcceptCash = "Přijmout hotovost"
    override val tooltipMarkPaid = "Označit jako zaplacené"
    override val buttonCollect = "Vybrat"
    override val tooltipCancelReservation = "Zrušit rezervaci"
    override val fromSeriesBadge = "z kurzu"
    override val tooltipOpenSeries = "Otevřít kurz"
    override val modalConfirmPaymentTitle = "Potvrdit platbu"
    override val modalCancelReservationTitle = "Zrušit rezervaci"
    override val modalConfirmPaymentMsgPre = "Opravdu chcete označit rezervaci pro účastníka "
    override val modalConfirmPaymentMsgPost = " jako zaplacenou?"
    override val modalCancelMsgPre = "Opravdu chcete zrušit rezervaci pro účastníka "
    override val modalCancelMsgPost = "? Tato akce je nevratná."
    override val modalBack = "Zpět"
    override val modalConfirmAction = "Ano, potvrdit"
    override val modalConfirmCancelAction = "Ano, zrušit"
    override val toastPaymentConfirmed: (String) -> String = { "Platba od $it potvrzena!" }
    override val toastReservationCancelled: (String) -> String = { "Rezervace od $it byla zrušena!" }

    override val modalCancelStartedCourseTitle = "Zrušit rezervaci na běžící kurz"
    override val modalCancelStartedCourseMsgPre = "Kurz už běží. Rezervace účastníka "
    override val modalCancelStartedCourseMsgPost = " se zruší celá a do peněženky se mu vrátí částka níže."
    override val startedCoursePaidLabel = "Zaplaceno"
    override val startedCourseAlreadyRefundedLabel = "Už vráceno za omluvenky"
    override val startedCourseAttendedLabel: (Int, String) -> String = { lessons, credit -> "Absolvované lekce ($lessons × $credit)" }
    override val startedCourseSuggestedLabel = "Navrženo k vrácení"
    override val refundAmountLabel = "Vrátit do peněženky"
    override val refundAmountHint = "Navrženou částku můžete přepsat. 0 = nevracet nic."
    override val invalidEventId = "Neplatné ID události."

    // On-site payment detail
    override val onSitePaymentInfo = "Platbu prosím uhraďte hotově na místě."
    override val paymentProcessingNote = "Platba bude zpracována do 10 minut od přepsání na náš účet."

    // Admin Users Screen
    override val allUsers = "Uživatelé"
    override val usersSubtitle = "Přehled a správa uživatelských účtů"
    override val usersSearchPlaceholder = "Hledat jméno nebo e-mail..."
    override val tableHeaderAuthType = "Přihlášení"
    override val tableHeaderReservations = "Rezervace"
    override val noUsers = "Zatím žádní uživatelé."
    override val noUsersForSearch: (String) -> String = { "Nebyli nalezeni žádní uživatelé pro '$it'." }
    override val authTypeEmail = "E-mail"
    override val authTypeGoogle = "Google"
    override val tooltipChangeRole = "Změnit roli"
    override val tooltipDeleteUser = "Smazat uživatele"
    override val modalChangeRoleTitle = "Změnit roli"
    override val modalChangeRoleMsgPre = "Opravdu chcete změnit roli uživatele "
    override val modalChangeRoleMsgMid = " na "
    override val modalChangeRoleMsgPost = "?"
    override val modalDeleteUserTitle = "Smazat uživatele"
    override val modalDeleteUserMsgPre = "Opravdu chcete smazat účet uživatele "
    override val modalDeleteUserMsgPost = "? Tato akce je nevratná."
    override val toastRoleChanged: (String) -> String = { "Role uživatele $it byla změněna." }
    override val toastUserDeleted: (String) -> String = { "Účet uživatele $it byl smazán." }
    override val roleAdmin = "Administrátor"
    override val roleUser = "Uživatel"

    // Password change
    override val changePassword = "Změnit heslo"
    override val changePasswordTitle = "Změnit heslo"
    override val resetPassword = "Resetovat heslo"
    override val oldPassword = "Staré heslo"
    override val newPassword = "Nové heslo"
    override val confirmNewPassword = "Potvrzení nového hesla"
    override val passwordChanged = "Heslo bylo úspěšně změněno"
    override val tooltipResetPassword = "Odeslat e-mail pro reset hesla"

    // Attendance Screen
    override val attendanceButton = "Prezenční listina"
    override val attendancePrintHeader: (String) -> String = { "Prezence: $it" }
    override val printList = "Tisknout"
    override val emptyRowsLabel = "Prázdné řádky pro dopsání:"
    override val tableHeaderPresence = "Přítomnost / Podpis"

    private val months = listOf(
        "Leden", "Únor", "Březen", "Duben", "Květen", "Červen",
        "Červenec", "Srpen", "Září", "Říjen", "Listopad", "Prosinec"
    )
    private val days = listOf(
        "Pondělí", "Úterý", "Středa", "Čtvrtek", "Pátek", "Sobota", "Neděle"
    )
    private val shortDays = listOf(
        "Po", "Út", "St", "Čt", "Pá", "So", "Ne"
    )
    /** Akuzativ se shodou v rodě — "každou středu", ne "každou středa". */
    private val everyDay = listOf(
        "každé pondělí", "každé úterý", "každou středu", "každý čtvrtek",
        "každý pátek", "každou sobotu", "každou neděli"
    )

    override fun monthName(index: Int) = months.getOrElse(index) { "" }
    override fun dayName(index: Int) = days.getOrElse(index) { "" }
    override fun shortDayName(index: Int) = shortDays.getOrElse(index) { "" }

    // Reservation detail extras
    override val createdAt = "Vytvořeno"
    override val showDetails = "Zobrazit detaily"
    override val hideDetails = "Skrýt detaily"
    override val expandAllDetails = "Rozbalit vše"
    override val collapseAllDetails = "Sbalit vše"
    override val yes = "Ano"
    override val no = "Ne"

    // Wallet System
    override val walletHasCode = "Mám slevový kód (peněženku)"
    override val walletCode = "Kód peněženky"
    override val walletCodePlaceholder = "SVIT-XXXX-XXXX"
    override val walletCodeHint = "Nepovinné — zadejte kód pro uplatnění kreditu"
    override val walletAutoCreate = "Nepovinné — pokud peněženku nemáte, automaticky se vám vytvoří"
    override val walletUseHint = "Zadejte tento kód do rezervačního formuláře — kredit se automaticky odečte od ceny."
    override val walletBalance = "Zůstatek peněženky"
    override val walletEmailMismatchWarning = "Tato peněženka je přiřazena k jinému emailu. Chcete ji přesto použít?"
    override val walletNotForWaitlist = "Kredit z peněženky se u přihlášky náhradníka neuplatňuje. Když se místo uvolní, zaplatíte podle platebních údajů z e-mailu."
    override val walletEmailMismatchConfirm = "Ano, použít tuto peněženku"
    override val walletCreditApplied = "Kredit z peněženky"
    override val remainingToPay = "Zbývá zaplatit"
    override val walletCreditIssued = "Kredit byl připsán do peněženky"
    override val cancellationEmailNotSent = "Rezervace je zrušená. Potvrzení e-mailem se nám teď nepodařilo odeslat, ale nic dalšího dělat nemusíte."
    override val adminWallets = "Peněženky"
    override val adminWalletsHideEmpty = "Skrýt prázdné"
    override val adminWalletsSearchPlaceholder = "Hledat e-mail nebo kód peněženky..."
    override val noWalletsForSearch: (String) -> String = { "Pro '$it' nebyla nalezena žádná peněženka." }
    override val tooltipViewWallet = "Zobrazit detail peněženky"
    override val tooltipViewReservation = "Zobrazit detail rezervace"
    override val adminWalletDetail = "Detail peněženky"
    override val adminWalletAdjust = "Ruční úprava kreditu"
    override val adminWalletAdjustNote = "Poznámka (povinná)"
    override val adminWalletCreditButton = "Přidat kredit"
    override val adminWalletDebitButton = "Odebrat kredit"
    override val lessonRefundAmount = "Kredit za odhlášení z lekce (Kč)"
    override val lessonRefundAmountHint = "Za jedno místo. Prázdné = poměrná část ceny rezervace (cena ÷ počet lekcí, i s příplatky z vlastních polí). 0 = nevracet nic."
    override val lessonRefundAmountPlaceholder: (Int) -> String = { amount -> "Poměrně ≈ $amount za místo" }
    override val walletExpiresOn = "Platnost kreditu do"
    override val adminWalletTransactions = "Transakce"
    override val adminWalletNoTransactions = "Žádné transakce"
    override val adminWalletLinkedToAccount = "Účet"
    override val adminWalletStandalone = "Samostatná"
    override val tableHeaderWalletType = "Typ"
    override val tableHeaderReason = "Důvod"
    override val tableHeaderNote = "Poznámka"
    override val walletLookupTitle = "Zkontrolovat peněženku"
    override val walletLookupSubtitle = "Zadejte kód peněženky a svůj e-mail pro ověření zůstatku."
    override val walletLookupEmailLabel = "Váš e-mail"
    override val walletLookupSubmit = "Zkontrolovat"

    // Admin Edit & Delete
    override val editEvent = "Upravit termín"
    override val editSeries = "Upravit kurz"
    override val deleteTemplate = "Smazat šablonu"
    override val deleteEventLabel = "Smazat termín"
    override val deleteSeriesLabel = "Smazat kurz"
    override val confirmDeleteTitle = "Opravdu smazat?"
    override val deleteDefinitionImpact: (Int, Int) -> String = { children, reservations ->
        "Tím smažete $children termínů/kurzů a zrušíte $reservations aktivních rezervací. Tuto akci nelze vrátit."
    }
    override val deleteEventImpact: (Int) -> String = { reservations ->
        if (reservations > 0) "Tím zrušíte $reservations aktivních rezervací. Tuto akci nelze vrátit."
        else "Tuto akci nelze vrátit."
    }
    override val propagateToChildren = "Aplikovat změny na všechny termíny a kurzy"
    override val propagateToChildrenNote = "Kapacita bude aplikována na všechny termíny a kurzy. Pokud mají více rezervací než nová kapacita, může dojít k přeplnění."
    override val capacityWarningTitle = "Upozornění na kapacitu"
    override val capacityWarningBody = "Nová kapacita je nižší než počet stávajících rezervací. Chcete přesto uložit?"
    override val saveChanges = "Uložit změny"
    override val toastEventUpdated = "Termín byl úspěšně aktualizován."
    override val toastSeriesUpdated = "Kurz byl úspěšně aktualizován."
    override val toastDefinitionUpdated = "Šablona byla úspěšně aktualizována."
    override val toastEventDeleted = "Termín byl smazán."
    override val toastSeriesDeleted = "Kurz byl smazán."
    override val toastDefinitionDeleted = "Šablona a všechny její termíny byly smazány."
    override val cancelEventLabel = "Zrušit událost"
    override val cancelEventConfirmTitle = "Zrušit událost?"
    override val cancelEventConfirmBody: (Int) -> String = { count ->
        if (count > 0) "Událost zůstane viditelná jako zrušená. $count rezervací bude zrušeno a peníze vráceny."
        else "Událost zůstane viditelná jako zrušená. Tuto akci nelze vrátit."
    }
    override val cancelRunningCourseConfirmBody = "Kurz už běží. Proběhlé lekce zůstanou, zruší se jen ty, které ještě nezačaly. Zapsaní si rezervaci nechají a za každou zrušenou lekci dostanou kredit podle sazby kurzu. Zápisy, za které zatím nic nepřišlo, se zruší."
    override val cancelEventSuccess = "Událost byla zrušena"
    override val refundOnCancelLabel = "Vrátit peníze zákazníkům jako kredit"
    override val editTemplateTitle = "Upravit šablonu"
    override val editInstanceTitle = "Upravit termín"
    override val editSeriesTitle = "Upravit kurz"
    override val viewAsCustomer = "Zobrazit jako zákazník"
    override val previewBannerUnpublished = "Náhled — tato událost není zveřejněna"
    override val previewBannerPublished = "Náhled — tato událost je zveřejněna"
    override val backToAdmin = "Zpět do administrace"

    // Privacy Policy
    override val privacyTitle = "Zásady ochrany osobních údajů"
    override val privacyControllerHeading = "Správce osobních údajů"
    override val privacyControllerBody = "Správcem vašich osobních údajů je spolek Spolu v Nymburce, z.s., IČO: 70877122, se sídlem Komenského 1254/21, 28802 Nymburk. Kontaktní e-mail: info@svitaninymburk.cz."
    override val privacyDataHeading = "Jaké údaje zpracováváme"
    override val privacyDataBody = "Zpracováváme tyto osobní údaje: jméno, příjmení, e-mailová adresa, telefonní číslo, údaje o rezervacích (termín, počet míst, typ platby) a údaje o platbách (výše platby, variabilní symbol)."
    override val privacyPurposeHeading = "Účel a právní základ zpracování"
    override val privacyPurposeBody = "Vaše osobní údaje zpracováváme za účelem vytvoření a správy uživatelského účtu, zpracování rezervací a zasílání potvrzovacích e-mailů. Právní základ je plnění smlouvy dle čl. 6 odst. 1 písm. b) GDPR. Účetní záznamy uchováváme na základě zákonné povinnosti dle čl. 6 odst. 1 písm. c) GDPR."
    override val privacyRecipientsHeading = "Příjemci osobních údajů"
    override val privacyRecipientsBody = "Vaše údaje mohou být předány: Google LLC (Gmail/Google Workspace) – doručování e-mailů; Google Ireland Ltd. a Google LLC (Google Analytics, Google Ads) – měření návštěvnosti a účinnosti reklam, jen s vaším souhlasem; FIO banka, a.s. – párování příchozích plateb s rezervacemi."
    override val privacyRetentionHeading = "Doba uchování osobních údajů"
    override val privacyRetentionBody = "Údaje uživatelského účtu uchováváme po dobu trvání účtu nebo 3 roky od poslední aktivity. Záznamy o rezervacích a platbách uchováváme 5 let dle zákona č. 563/1991 Sb., o účetnictví."
    override val privacyRightsHeading = "Vaše práva"
    override val privacyRightsBody = "Máte právo na přístup ke svým osobním údajům (čl. 15), opravu (čl. 16), výmaz (čl. 17), omezení zpracování (čl. 18), přenositelnost (čl. 20) a právo vznést námitku (čl. 21). Stížnost můžete podat u Úřadu pro ochranu osobních údajů (ÚOOÚ), Pplk. Sochora 27, 170 00 Praha 7, www.uoou.cz."
    override val privacyContactHeading = "Kontakt"
    override val privacyContactBody = "Pro uplatnění svých práv nebo dotazy k ochraně osobních údajů nás kontaktujte na: info@svitaninymburk.cz."
    override val privacyPolicyLink = "Zásady ochrany osobních údajů"
    override val privacyCookiesHeading = "Cookies, měření návštěvnosti a reklam"
    override val privacyCookiesBody = "Pro přihlášení používáme nezbytnou cookie, která souhlas nevyžaduje. Jen s vaším souhlasem používáme také cookies služeb Google Analytics a Google Ads, abychom věděli, jak se rezervační systém používá, mohli ho zlepšovat a zjistili, které naše reklamy vedou k rezervaci. Reklamy vám na jejich základě nepersonalizujeme. Zpracovává se pseudonymní identifikátor prohlížeče, navštívené stránky (bez identifikátorů rezervací a odkazů z e-mailů), údaje o zařízení a přibližná poloha. Údaje mohou být předány společnosti Google LLC v USA, která je zapojena do rámce EU-US Data Privacy Framework. Právní základ je souhlas dle čl. 6 odst. 1 písm. a) GDPR; můžete ho kdykoli odvolat odkazem „Nastavení cookies“ v patičce stránky. Cookies _ga se uchovávají nejvýše 2 roky, cookies _gcl nejvýše 90 dní. Bez souhlasu se služby Googlu vůbec nenačtou."
    override val cookieBannerText = "Používáme cookies k měření návštěvnosti a reklam."
    override val cookieBannerAccept = "Povolit"
    override val cookieBannerReject = "Odmítnout"
    override val cookieBannerMore = "Více"
    override val cookieSettingsLink = "Nastavení cookies"
    override val registrationPrivacyNote = "Registrací berete na vědomí naše"

    // Cancellation policy box
    override val cancellationPolicyTitle = "Podmínky storna"
    override val cancellationPolicyDeadline = "Storno do 18:00 předchozího dne → kredit v hodnotě zaplacené částky"
    override val cancellationPolicyLessonOptOut = "Odhlášení z lekce seriálu do 18:00 → kredit dle nastavení kurzu"
    override val cancellationPolicyNoRefundUnpaid = "Nezaplacená rezervace → kredit nevznikne"
    override val cancellationPolicyNoRefundLate = "Pozdní storno (po 18:00) → kredit nevznikne"
    override val cancellationPolicyWalletExplain = "Kredit = kód peněženky použitelný na příští rezervaci, platný do konce sezóny"
    override val cancellationRefundEligible: (String, String) -> String = { paid, refund ->
        if (paid == refund) "Zaplaceno $paid Kč — při stornu do 18:00 předchozího dne dostanete kredit $refund Kč do peněženky"
        else "Zaplaceno $paid Kč, část už se vrátila za lekce — při stornu do 18:00 předchozího dne dostanete kredit $refund Kč do peněženky"
    }
    override val cancellationNoRefund = "Při zrušení rezervace se žádný kredit nevrátí"
    override val cancellationWindowPassed = "Lhůta pro kredit uplynula (po 18:00 předchozího dne) — kredit nevznikne"
    override val cancellationNotPaid = "Rezervace nebyla zaplacena — žádný kredit nevznikne"

    // Admin Settings Screen
    override val navSettings = "Nastavení"
    override val settingsTitle = "Nastavení aplikace"
    override val settingsEmailCard = "E-mail"
    override val settingsPaymentCard = "Platby"
    override val settingsBankAccount = "Číslo bankovního účtu"
    override val settingsFioToken = "FIO API token"
    override val settingsSenderEmail = "Odesílací e-mailová adresa"
    override val settingsGmailPassword = "Heslo aplikace Gmail"
    override val settingsSenderDisplayName = "Zobrazované jméno odesílatele"
    override val settingsChangeButton = "Změnit"
    override val settingsTestEmailButton = "Odeslat testovací e-mail"
    override val settingsTestFioButton = "Otestovat FIO spojení"
    override val settingsSaveButton = "Uložit"
    override val settingsTestPassed = "Test proběhl úspěšně — lze uložit"
    override fun settingsTestFailed(reason: String) = "Test selhal: $reason"
    override val settingsTestRequiredBeforeSave = "Před uložením je nutné provést úspěšný test"
    override val settingsSavedSuccess = "Nastavení bylo uloženo"
    override val settingsGmailPasswordHint = "Google účet → Zabezpečení → Hesla aplikací"
    override val settingsFioTokenHint = "FIO internetové bankovnictví → Nastavení → API"

    // Waitlist
    override val registerAsSubstitute = "Přihlásit se jako náhradník"
    override val substituteFormHeading = "Přihlášení jako náhradník"
    override val waitlistedStatus = "Náhradník"
    override val substituteInfoNote = "Budete zařazeni do pořadníku. Pokud se uvolní místo, dostanete e-mail s platebními informacemi."
    override val substitutesSectionTitle = "Náhradníci"

    override val optedOutSectionTitle = "Omluvení z lekce"
    override val optedOutSectionNote = "Nedrží místo a nejsou na prezenčce. Omluvenku za ně může vzít zpět jen admin."
    override val revokeOptOut = "Vrátit do lekce"
    override val tooltipRevokeOptOut = "Vzít omluvenku zpět"
    override val revokeOptOutConfirmTitle = "Vrátit do lekce?"
    override fun revokeOptOutConfirmText(name: String) = "$name se vrátí mezi účastníky téhle lekce."
    override val revokeOptOutCreditNote = "Kredit, který za omluvenku dostal, se mu z peněženky strhne."
    override fun toastOptOutRevoked(name: String) = "$name se vrátil(a) do lekce."

    override val cancelParticipation = "Zrušit účast"
    override val tooltipCancelParticipation = "Omluvit z téhle lekce"
    override val cancelParticipationTitle = "Zrušit účast"
    override fun cancelParticipationLessonText(name: String) =
        "Omluvit $name z téhle lekce? Z kurzu zůstává zapsaný(á), uvolní se jen místo na této lekci."
    override fun cancelParticipationReservationText(name: String) =
        "Zrušit rezervaci od $name? Místo se uvolní pro další zájemce."
    override val cancelParticipationRefundLabel = "Vrátit plný kredit i po uzávěrce"
    override val cancelParticipationRefundHint =
        "Před uzávěrkou (18:00 předchozího dne) se kredit vrací vždy. Po ní jen se zaškrtnutím — " +
            "třeba když se stalo něco, za co zákazník nemůže."
    override fun toastParticipationCancelled(name: String) = "Účast $name je zrušená."
    override fun toastParticipationCancelledWithRefund(name: String, amount: String) =
        "Účast $name je zrušená, do peněženky se vrátilo $amount."
    override val waitlistCapacityLabel = "Max. náhradníků"
    override fun waitlistPositionLabel(position: Int) = "Jste na $position. místě v pořadníku"

    override fun slotInterval(start: LocalDateTime, end: LocalDateTime) =
        "${shortDayName(start.date.dayOfWeek.isoDayNumber - 1).lowercase()} ${start.date.day}. ${start.date.month.number}. " +
            "${start.time.hourMinute}\u2013${end.time.hourMinute}"
    override val changeSelection = "změnit"

    override val reservationKindFilter = "Typ rezervace"
    override val reservationKindAll = "Všechny typy"
    override val reservationKindInstance = "Akce"
    override val reservationKindSeries = "Kurzy"
    override val reservationKindSlot = "Časové úseky"

    override val lecturerMyLessons = "Moje lekce"
    override val lecturerNoEvents = "Zatím tu nemáte žádné lekce ani kurzy."
    override val lecturerKindCourse = "Kurz"
    override val lecturerKindLesson = "Lekce kurzu"
    override val lecturerKindEvent = "Akce"
    override val lecturerNextLesson = "Nejbližší lekce"
    override val lecturerLastLesson = "Poslední lekce"
    override fun lecturerLessonCount(count: Int) = "$count " + if (count in 1..4) "lekce" else "lekcí"
    override fun lecturerOccupancy(occupied: Int, capacity: Int) = "Obsazeno $occupied z $capacity"
    override fun lecturerWaitlistCount(count: Int) = "Náhradníci: $count"
    override val lecturerCancelled = "Zrušeno"
    override val lecturerBackToList = "Zpět na moje lekce"
    override val lecturerOpenCourse = "Otevřít celý kurz"
    override fun lecturerPartOfCourse(title: String) = "Lekce kurzu $title"
    override val lecturerParticipants = "Účastníci"
    override val lecturerNoParticipants = "Zatím nikdo přihlášený."
    override val lecturerOptedOut = "Omluvení z této lekce"
    override val lecturerWaitlist = "Náhradníci"
    override val lecturerFromCourse = "z kurzu"
    override val lecturerCourseLessons = "Lekce kurzu"
    override fun lecturerOptedOutCount(count: Int) = "omluveno $count"
    override fun lecturerSeats(count: Int) = "$count " + when {
        count == 1 -> "místo"
        count in 2..4 -> "místa"
        else -> "míst"
    }
    override val lecturerInviteTitle = "Přístup k vašim lekcím"
    override val lecturerInviteLoginText =
        "Přihlaste se, nebo si založte účet. Potom lekce připojíte ke svému účtu a uvidíte, kdo je přihlášený."
    override fun lecturerInviteLinkText(accountEmail: String) =
        "Připojit lekce k účtu $accountEmail? Účet může mít jinou adresu než tu, na kterou přišel e-mail."
    override val lecturerInviteLinkButton = "Přidat lekce k mému účtu"
    override fun lecturerInviteLinked(email: String) = "Hotovo — lekce pro adresu $email teď uvidíte ve svém účtu."
}
