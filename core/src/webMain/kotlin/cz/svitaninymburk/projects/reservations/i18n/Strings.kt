package cz.svitaninymburk.projects.reservations.i18n

import cz.svitaninymburk.projects.reservations.reservation.PaymentState
import cz.svitaninymburk.projects.reservations.reservation.ProviderConfirmation
import cz.svitaninymburk.projects.reservations.audit.AuditEventType
import androidx.compose.runtime.mutableStateOf
import cz.svitaninymburk.projects.reservations.i18n.cs.CsStrings
import cz.svitaninymburk.projects.reservations.i18n.en.EnStrings
import js.array.toList
import kotlinx.datetime.LocalDateTime
import web.navigator.navigator
import kotlin.js.ExperimentalWasmJsInterop


private val supportedLanguages = mapOf(
    "cs" to CsStrings,
    "en" to EnStrings
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun resolveStrings(): AppStrings {
    val languages = navigator.languages.toList()
        .map { it.toString().substringBefore('-') }
    return supportedLanguages.firstNotNullOfOrNull { (key, value) -> languages.find { it == key }?.let { value } } ?: CsStrings
}

val strings = mutableStateOf(resolveStrings())

interface AppStrings : ErrorStrings {
    val locale: String
    val logIn: String
    val reserve: String
    val dashboard: String
    val contact: String
    val myReservations: String
    val wallet: String
    val noUpcomingReservations: String

    // Dashboard & Navigation
    val listView: String
    val calendarView: String
    val backToDashboard: String

    // Headers & Sections
    val allEvents: String
    val openCourses: String
    val upcomingEvents: String
    val individualEvents: String

    // Feedback & Empty states
    val noEventsFoundForFilter: String

    // Filter logic
    val filter: String
    val clearFilterTooltip: String
    val filterIsActive: (String) -> String
    val dashboardSearchPlaceholder: String
    val noEventsMatchSearch: (String) -> String
    val copyEventLink: String
    val copySeriesLink: String
    /** Odkaz na jednu konkrétní lekci kurzu (`/?event=…`). */
    val copyLessonLink: String
    /** Odkaz na jeden konkrétní termín jednorázové akce (`/?event=…`). */
    val copyInstanceLink: String

    // Card Labels (Series/Event)
    val course: String
    val courseLessons: String
    val courseSignUp: String
    /** Rozbalení termínů kurzu na kartě na rozcestníku. */
    val showCourseLessons: String
    val hideCourseLessons: String
    val partOfCourse: String
    val detail: String
    val priceLabel: String
    val maxCapacity: String

    // Form labels & hints
    val nameLabel: String
    val nameHint: String
    val surnameLabel: String
    val surnameHint: String
    val emailLabel: String
    val emailHint: String
    val phoneLabel: String
    val phoneHint: String
    val phoneHintAlt: String
    val seatCountLabel: String
    val seatCountMaxReached: (Int) -> String
    val ownerEmailsLabel: String
    val ownerEmailPlaceholder: String
    val addOwnerEmailButton: String

    // Reservation Detail
    val eventNoLongerAvailable: String
    val reservationSummary: String
    val status: String
    val name: String
    val totalPrice: String
    val cancelReservation: String
    val cancelReservationConfirmBody: String
    /** Přidání rezervace bez účtu k přihlášenému účtu — tlačítko, vysvětlivka pod ním a hláška po úspěchu. */
    val claimReservation: String
    val claimReservationHint: String
    val claimReservationSuccess: String

    // Nabídka přidání rezervací k účtu po registraci / přihlášení
    val claimOfferTitle: String
    fun claimOfferBody(count: Int): String
    val claimOfferHint: String
    val claimOfferConfirm: String
    val claimOfferLater: String
    val claimOfferEmailSent: String
    val claimConfirmTitle: String
    val claimConfirmLoading: String
    fun claimConfirmSuccess(count: Int): String
    fun claimConfirmPartial(claimed: Int, skipped: Int): String
    val claimConfirmNothingAdded: String
    val claimConfirmAlreadyDone: String
    val claimConfirmOpenMyReservations: String
    val qrPayment: String
    val shareOrDownload: String
    val accountNumber: String
    val variableSymbol: String
    val reservationCancelledMessage: String
    val reservationPaidMessage: String
    val reservationFreeMessage: String
    val reservationWaitlistedMessage: String

    // Rezervace čeká na potvrzení poskytovatelem (hlídání)
    val reservationAwaitingProviderTitle: String
    val reservationAwaitingProviderSubtitle: String
    val reservationAwaitingProviderMessage: String
    val awaitingProviderStatus: String

    // Stránka chůvy z odkazu v mailu
    val providerConfirmTitle: String
    val providerConfirmLoading: String
    val providerConfirmParent: String
    fun providerConfirmSeats(count: Int): String
    fun providerConfirmPayment(state: PaymentState, amount: String, confirmation: ProviderConfirmation.State): String
    val providerConfirmQuestion: String
    val providerConfirmAccept: String
    val providerConfirmDecline: String
    val providerConfirmDeclineQuestion: String
    val providerConfirmDeclineYes: String
    val providerConfirmBack: String
    val providerConfirmAcceptedByYou: String
    val providerConfirmDeclinedByYou: String
    val providerConfirmAcceptedByAdmin: String
    fun providerConfirmAcceptedByOther(email: String): String
    fun providerConfirmDeclinedByOther(email: String): String
    val providerConfirmCancelled: String
    val copied: String

    // Reservation Statuses
    val reservationCreated: String
    val waitingForPayment: String
    val unpaid: String
    val reservationConfirmed: String
    val everythingIsOK: String
    val paid: String
    val reservationCancelled: String
    val reservationNotValid: String
    val cancelled: String
    val reservationRejected: String
    val reservationNotApproved: String
    val rejected: String
    val copyright: String

    // Reservation closed message (shown when deadline has passed)
    val reservationClosed: String

    // Reservation errors
    val reservationFailed: (String) -> String

    // Spojení se přerušilo po odeslání — rezervace mohla vzniknout i nevzniknout.
    // Nesmí tvrdit, že selhala, jinak uživatel odešle znovu a vznikne duplicita.
    val reservationOutcomeUnknown: String

    // Varování, že na tuhle akci už rezervace na stejný e-mail existuje.
    // Nebrání odeslání — druhé dítě nebo kamarádka jsou legitimní důvod.
    val duplicateReservationTitle: String
    val duplicateReservationConfirm: String

    // Auth messages
    val registrationSuccess: String
    val forgotPasswordEmailSent: String

    // Auth dialog labels
    val loginTitle: String
    val passwordLabel: String
    val forgotPasswordLink: String
    val noAccountYet: String
    val signUpLink: String
    val registerTitle: String
    val registerSubtitle: String
    val passwordConfirmLabel: String
    val passwordMinLengthNote: String
    val passwordMismatchError: String
    val createAccountButton: String
    val alreadyHaveAccount: String
    val signInLink: String
    val forgotPasswordTitle: String
    val forgotPasswordSubtitle: String
    val sendInstructionsButton: String
    val backToLoginLink: String

    // Accessibility labels
    val ariaOpenMenu: String
    val ariaCapacityProgress: (Int, Int) -> String

    // Reservation Modal
    val reservationFor: (String) -> String
    val formTotalPrice: String
    val free: String
    val currency: String
    val persons: String
    val moreDetails: String
    val requiredFieldLegend: String
    val paymentType: String
    val bankTransfer: String
    val onSite: String
    val cancel: String
    val close: String
    val retry: String
    val timeRangeHint: (String, String) -> String
    val timeRangeError: String
    val customFieldRequiredError: String
    val resetPasswordTitle: String
    val resetPasswordNewLabel: String
    val resetPasswordConfirmLabel: String
    val resetPasswordSubmit: String
    val customFieldCheckboxRequiredError: String
    val numberRangeHint: (String, String) -> String
    val numberRangeError: (String, String) -> String

    // Calendar
    val more: (Int) -> String

    // Admin Dashboard
    val dashboardWelcome: String
    val dashboardTodayParticipants: String
    val dashboardPendingPayment: String
    val dashboardPendingPaymentsDesc: (Int) -> String
    val dashboardFreeSpots: String
    val dashboardFreeSpotsDesc: String
    val dashboardUpcomingEvents: String
    val dashboardNoUpcomingEvents: String
    val dashboardShowAllEvents: String
    val dashboardPendingReservations: String
    val dashboardAllPaid: String

    // Admin Reservations Screen
    val allReservations: String
    val reservationsSubtitle: String
    val search: String
    val searchPlaceholder: String
    val clearSearch: String
    val tableHeaderEvent: String
    val noReservationsForSearch: (String) -> String
    val noReservations: String
    val showCancelledReservations: String

    // Admin Layout / Sidebar
    val adminPanel: String
    val adminNavTitle: String
    val navSchedule: String
    val adminScheduleSubtitle: String
    val scheduleEmpty: String
    val tableHeaderType: String
    val navEvents: String
    val navReservations: String
    val navUsers: String
    val logOut: String
    val viewAsUser: String
    val adminPanelLink: String

    // Admin Payments Screen
    val navPayments: String
    val allPayments: String
    val paymentsSubtitle: String
    val tableHeaderProcessedAt: String
    val tableHeaderContactName: String
    val tableHeaderAmount: String
    val tableHeaderPaymentType: String
    val tableHeaderPaymentSource: String
    val paymentSourceAutoFio: String
    val paymentSourceManualAdmin: String
    val paymentTypeBankTransfer: String
    val paymentTypeCash: String
    val paymentTypeFree: String
    val noPayments: String

    // Historie událostí (audit log)
    val auditTitle: String
    val auditSubtitle: String
    val auditShow: String
    val auditHide: String
    val auditEmpty: String
    val auditColumnTime: String
    val auditColumnEvent: String
    val auditColumnWho: String
    val auditColumnDetail: String
    val auditFilterAll: String
    val auditCategoryReservation: String
    val auditCategoryEmail: String
    val auditCategoryPayment: String
    val auditCategoryManagement: String
    val auditOutcomeFailure: String
    val auditOpenReservation: String
    val auditOpenLesson: String
    val auditOpenWallet: String
    val auditResend: String
    val auditResendConfirmTitle: String
    fun auditResendConfirmBody(recipient: String): String
    val auditResendConfirmNote: String
    val auditResendConfirm: String
    fun auditResendSuccess(recipient: String): String
    fun auditEventLabel(type: AuditEventType): String
    val paginationPrevious: String
    val paginationNext: String
    val paginationPageOf: (Int, Int) -> String

    // Admin Events Screen
    val adminEventsSubtitle: String
    val showPastLabel: String
    val badgePast: String
    val createNew: String
    val emptyTemplates: String
    val noDates: String
    val datesCount: (Int) -> String
    val addDate: String
    val adminCourse: String
    val noInstancesMessage: String
    val badgeOneTime: String
    val capacityFull: String
    val showLess: String
    val loadingError: (String) -> String
    val tooltipEditDefinition: String
    val tooltipDeleteDefinition: String
    val tooltipEditEvent: String
    val tooltipPublish: String
    val tooltipHide: String
    val tooltipDeleteEvent: String

    // Reservation Deadline (Admin Form)
    val reservationDeadlineSection: String
    val reservationDeadlineActive: String
    val reservationDeadlineTypeLabel: String
    val reservationDeadlineTypeHours: String
    val reservationDeadlineTypeTime: String
    val reservationDeadlineHoursLabel: String
    val reservationDeadlineDaysBeforeLabel: String
    val reservationDeadlineTimeOfDayLabel: String
    val reservationDeadlineMessageLabel: String
    val reservationDeadlineMessagePlaceholder: String

    // Shared Admin Form Elements
    val descriptionLabel: String
    val basicInfoHeading: String
    val defaultPriceLabel: String
    val capacityPersonLabel: String
    val defaultDurationLabel: String
    val durationLabel: String
    val hours: String
    val minutes: String
    val allowedPaymentsLabel: String
    val paymentOnSite: String
    val templateSelectionLabel: String
    val templatePlaceholder: String
    val noTemplatesHeading: String
    val createTemplateButton: String
    val errorToast: (String) -> String
    val toastTemplatesLoadError: (String) -> String
    val showAttendeeCount: String
    val showAttendeeCountHint: String
    val allowMultipleSeats: String
    val allowMultipleSeatsHint: String
    val dropInLabel: String
    val dropInDescription: String

    // Event Definition Form
    val eventNameLabel: String
    val newTemplateTitle: String
    val newTemplateSubtitle: String
    val recurrenceTypeLabel: String
    val recurrenceNone: String
    val recurrenceDaily: String
    val recurrenceWeekly: String
    val recurrenceMonthly: String
    val recurrenceEndLabel: String
    val customFieldsHeading: String
    val addFieldButton: String
    val addTextField: String
    val addNumberField: String
    val addBooleanField: String
    val addTimeRangeField: String
    val noCustomFieldsMessage: String
    val fieldLabelLabel: String
    val fieldRequired: String
    val fieldTypeText: String
    val fieldTypeNumber: String
    val fieldTypeBoolean: String
    val fieldTypeTimeRange: String
    val fieldTimeMultiplierToggle: String
    val fieldPriceModifierEnabled: String
    val fieldFlatFeeLabel: String
    val fieldFlatFeeFormula: String
    val fieldPerUnitPriceLabel: String
    val fieldPerUnitFormula: String
    val fieldModifierNone: String
    val fieldModifierPerUnit: String
    val fieldModifierTiered: String
    val fieldTieredAddTier: String
    val fieldTieredCountLabel: String
    val fieldTieredPriceLabel: String
    val fieldTieredFallbackLabel: String
    val validationNameRequired: String
    val validationOwnerEmailRequired: String
    val templateSavedToast: String

    // Event Instance Form
    val newInstanceTitle: String
    val newInstanceSubtitle: String
    val noTemplatesInstanceMessage: String
    val dateLabelField: String
    val timeLabelField: String
    val overrideHeading: String
    val overrideDescription: String
    val instanceTitleLabel: String
    val recurrencePreviewHeading: (Int) -> String
    val recurrencePreviewError: String
    val createInstanceButton: String
    val createInstancesButton: (Int) -> String
    val validationDateTimeRequired: String
    val validationDateTimeFormat: String
    val validationNoDates: String
    val toastInstanceCreateError: (String, String) -> String
    val toastInstancesCreated: (Int) -> String
    val toastInstanceCreated: String

    // Event publishing
    val saveDraftButton: String
    val statusPublished: String
    val statusHidden: String
    val publishButton: String
    val hideButton: String
    val hideWithReservationsConfirm: String
    val toastPublished: String
    val toastHidden: String

    // Event Series Form
    val newSeriesTitle: String
    val newSeriesSubtitle: String
    val noTemplatesSeriesMessage: String
    val startDateLabel: String
    val endDateLabel: String
    val lessonCountLabel: String
    val lessonDayLabel: String
    val lessonTimeLabel: String
    val lessonDayPlaceholder: String
    /** Popis rozvrhu lekcí. [dayIndex] je 0 = pondělí, aby si každý jazyk poradil se skloňováním sám. */
    fun lessonScheduleText(dayIndex: Int, startTime: String, endTime: String): String
    val seriesOverrideHeading: String
    val seriesOverrideDescription: String
    val seriesTitleLabel: String
    val fullCoursePriceLabel: String
    val lessonPriceLabel: String
    val lessonPriceHint: String
    val lessonPriceEditHint: String
    val seriesEditPropagationHint: String
    val createSeriesButton: String
    val validationDatesRequired: String
    val validationSeriesTitleRequired: String
    val validationStartDateFormat: String
    val validationEndDateFormat: String
    val validationEndBeforeStart: String
    val validationAllLessonsExcluded: String
    val toastSeriesCreated: String

    // Unified Event Create Form (/admin/events/new)
    val newEventTitle: String
    val newEventSubtitle: String
    val eventTypeHeading: String
    val eventTypeSingle: String
    val eventTypeRecurring: String
    val eventTypeCourse: String
    val createEventButton: String
    val toastEventCreated: String
    val toastEventsCreated: (Int) -> String
    val toastCourseCreated: String
    val validationTitleRequired: String
    val validationDatesOrTimeRequired: String
    val validationCourseDatesRequired: String
    val pastStartConfirmTitle: String
    val pastStartConfirmMessage: (String) -> String
    val pastStartConfirmButton: String

    // Event Create Choose
    val chooseTypeTitle: String
    val chooseTypeSubtitle: String
    val chooseTypeSubtitleWith: (String) -> String
    val instanceCardTitle: String
    val instanceCardDescription: String
    val seriesCardTitle: String
    val seriesCardDescription: String

    // Series lesson list
    val seriesLessonsHeading: String
    val noLessonsYet: String
    val tableHeaderDate: String
    val tableHeaderTime: String
    fun lessonPreviewHeading(count: Int): String
    val lessonDateEditHint: String
    val lessonIndividualLabel: String
    val lessonIndividualOn: String
    val lessonIndividualOff: String
    val lessonIndividualTooltip: String
    val lessonIndividualBulkTooltip: String
    val lessonExcludeTooltip: String
    val lessonRestoreTooltip: String
    val lessonExcludedBadge: String
    fun lessonExcludedSummary(count: Int): String
    val lessonActiveBadge: String
    val lessonCancelledBadge: String
    val cancelLessonModalTitle: String
    fun cancelLessonModalBody(date: String): String
    val cancelRefundsHeading: String
    val cancelRefundsHint: String
    val cancelRefundCourseBadge: String
    val cancelRefundNothing: String
    val cancelRefundsTotal: String
    val toastLessonCancelled: String
    val cancelLessonButton: String
    val addLessonButton: String
    val addLessonModalTitle: String
    val addLessonDateLabel: String
    val addLessonStartLabel: String
    val addLessonEndLabel: String
    val addLessonDropInLabel: String
    val addLessonInheritedFieldsNote: String
    val addLessonInvalidDateTime: String
    val toastLessonAdded: String
    val addLessonKindQuestion: String
    val addLessonKindCourse: String
    fun addLessonKindCourseHint(seats: Int): String
    val addLessonKindOutside: String
    val addLessonKindOutsideHint: String
    val addLessonExtraPriceLabel: String
    val addLessonExtraPriceMissing: String
    val addLessonKindMissing: String
    val toastExtraLessonAdded: String
    val seriesExtraLessonsHeading: String
    val seriesExtraLessonsHint: String
    val lessonOptOut: String
    val lessonOptOutConfirmTitle: String
    val lessonOptOutConfirmBody: (date: String) -> String
    val lessonOptedOut: String
    val lessonOptOutLate: String
    val toastLessonOptOut: String
    val lessonOptOutCreditInfo: (amount: String) -> String
    val lessonOptOutDeadlineInfo: (deadline: String) -> String
    val lessonOptOutCreditAfterPayment: (amount: String) -> String
    val lessonOptOutIrreversible: String
    val errorLoadingTitle: String

    // Event Detail
    val occupancyStatTitle: String
    val capacityFilled: String
    val spotsRemaining: (Int) -> String
    val revenueStatTitle: String
    val revenueStatDesc: String
    val tableHeaderParticipant: String
    val tableHeaderSeats: String
    val tableHeaderPaymentStatus: String
    val tableHeaderActions: String
    val noParticipants: String
    val addReservation: String
    val addSubstitute: String
    val statusOnSiteBadge: String
    val statusWaiting: String
    val paymentMethodCash: String
    val paymentMethodWallet: String
    val paymentMethodBankTransferAndWallet: String
    val paymentMethodCashAndWallet: String
    val tooltipAcceptCash: String
    val tooltipMarkPaid: String
    val buttonCollect: String
    val tooltipCancelReservation: String
    val fromSeriesBadge: String
    val tooltipOpenSeries: String
    val modalConfirmPaymentTitle: String
    val modalCancelReservationTitle: String
    val modalConfirmPaymentMsgPre: String
    val modalConfirmPaymentMsgPost: String
    val modalCancelMsgPre: String
    val modalCancelMsgPost: String
    val modalBack: String
    val modalConfirmAction: String
    val modalConfirmCancelAction: String
    val toastPaymentConfirmed: (String) -> String
    val toastReservationCancelled: (String) -> String

    // Storno rezervace na rozběhnutý kurz (admin zadává vratku)
    val modalCancelStartedCourseTitle: String
    val modalCancelStartedCourseMsgPre: String
    val modalCancelStartedCourseMsgPost: String
    val startedCoursePaidLabel: String
    val startedCourseAlreadyRefundedLabel: String
    val startedCourseAttendedLabel: (lessons: Int, lessonCredit: String) -> String
    val startedCourseSuggestedLabel: String
    val refundAmountLabel: String
    val refundAmountHint: String
    val invalidEventId: String

    // On-site payment detail
    val onSitePaymentInfo: String
    val paymentProcessingNote: String

    // Admin Users Screen
    val allUsers: String
    val usersSubtitle: String
    val usersSearchPlaceholder: String
    val tableHeaderAuthType: String
    val tableHeaderReservations: String
    val noUsers: String
    val noUsersForSearch: (String) -> String
    val authTypeEmail: String
    val authTypeGoogle: String
    val tooltipChangeRole: String
    val tooltipDeleteUser: String
    val modalChangeRoleTitle: String
    val modalChangeRoleMsgPre: String
    val modalChangeRoleMsgMid: String
    val modalChangeRoleMsgPost: String
    val modalDeleteUserTitle: String
    val modalDeleteUserMsgPre: String
    val modalDeleteUserMsgPost: String
    val toastRoleChanged: (String) -> String
    val toastUserDeleted: (String) -> String
    val roleAdmin: String
    val roleUser: String

    // Password change
    val changePassword: String
    val changePasswordTitle: String
    val resetPassword: String
    val oldPassword: String
    val newPassword: String
    val confirmNewPassword: String
    val passwordChanged: String
    val tooltipResetPassword: String

    // Attendance Screen
    val attendanceButton: String
    val attendancePrintHeader: (String) -> String
    val printList: String
    val emptyRowsLabel: String
    val tableHeaderPresence: String

    // Reservation detail extras
    val createdAt: String
    val showDetails: String
    val hideDetails: String
    val expandAllDetails: String
    val collapseAllDetails: String
    val yes: String
    val no: String

    // Admin Edit & Delete
    val editEvent: String
    val editSeries: String
    val deleteTemplate: String
    val deleteEventLabel: String
    val deleteSeriesLabel: String
    val confirmDeleteTitle: String
    val deleteDefinitionImpact: (childCount: Int, reservationCount: Int) -> String
    val deleteEventImpact: (reservationCount: Int) -> String
    val propagateToChildren: String
    val propagateToChildrenNote: String
    val capacityWarningTitle: String
    val capacityWarningBody: String
    val saveChanges: String
    val toastEventUpdated: String
    val toastSeriesUpdated: String
    val toastDefinitionUpdated: String
    val toastEventDeleted: String
    val toastSeriesDeleted: String
    val toastDefinitionDeleted: String
    val cancelEventLabel: String
    val cancelEventConfirmTitle: String
    val cancelEventConfirmBody: (reservationCount: Int) -> String
    val cancelRunningCourseConfirmBody: String
    val cancelEventSuccess: String
    val refundOnCancelLabel: String
    val editTemplateTitle: String
    val editInstanceTitle: String
    val editSeriesTitle: String
    val viewAsCustomer: String
    val previewBannerUnpublished: String
    val previewBannerPublished: String
    val backToAdmin: String

    // Helper functions for Calendar
    fun monthName(index: Int): String
    fun dayName(index: Int): String
    fun shortDayName(index: Int): String

    // Admin Settings Screen
    val navSettings: String
    val settingsTitle: String
    val settingsEmailCard: String
    val settingsPaymentCard: String
    val settingsBankAccount: String
    val settingsFioToken: String
    val settingsSenderEmail: String
    val settingsGmailPassword: String
    val settingsSenderDisplayName: String
    val settingsChangeButton: String
    val settingsTestEmailButton: String
    val settingsTestFioButton: String
    val settingsSaveButton: String
    val settingsTestPassed: String
    fun settingsTestFailed(reason: String): String
    val settingsTestRequiredBeforeSave: String
    val settingsSavedSuccess: String
    val settingsGmailPasswordHint: String
    val settingsFioTokenHint: String

    // Wallet System
    val walletHasCode: String
    val walletCode: String
    val walletCodePlaceholder: String
    val walletCodeHint: String
    val walletAutoCreate: String
    val walletUseHint: String
    val walletBalance: String
    val walletEmailMismatchWarning: String
    val walletNotForWaitlist: String
    val walletEmailMismatchConfirm: String
    val walletCreditApplied: String
    val remainingToPay: String
    val walletCreditIssued: String
    val cancellationEmailNotSent: String
    val adminWallets: String
    val adminWalletsHideEmpty: String
    val adminWalletsSearchPlaceholder: String
    val noWalletsForSearch: (String) -> String
    val tooltipViewWallet: String
    val tooltipViewReservation: String
    val adminWalletDetail: String
    val adminWalletAdjust: String
    val adminWalletAdjustNote: String
    val adminWalletCreditButton: String
    val adminWalletDebitButton: String
    val lessonRefundAmount: String
    val lessonRefundAmountHint: String
    /** Placeholder prázdného pole — kolik se za lekci a místo vrátí poměrně. */
    val lessonRefundAmountPlaceholder: (Int) -> String
    val walletExpiresOn: String
    val adminWalletTransactions: String
    val adminWalletNoTransactions: String
    /** Badge v seznamu peněženek — peněženka je navázaná na registrovaný účet. */
    val adminWalletLinkedToAccount: String
    /** Badge v seznamu peněženek — peněženka bez účtu, jen na e-mail. */
    val adminWalletStandalone: String
    val tableHeaderWalletType: String
    val tableHeaderReason: String
    val tableHeaderNote: String

    // Wallet lookup page
    val walletLookupTitle: String
    val walletLookupSubtitle: String
    val walletLookupEmailLabel: String
    val walletLookupSubmit: String

    // Cancellation policy box
    val cancellationPolicyTitle: String
    val cancellationPolicyDeadline: String
    val cancellationPolicyLessonOptOut: String
    val cancellationPolicyNoRefundUnpaid: String
    val cancellationPolicyNoRefundLate: String
    val cancellationPolicyWalletExplain: String

    // Dynamic refund preview in cancellation dialog
    val cancellationRefundEligible: (paid: String, refund: String) -> String
    val cancellationNoRefund: String
    val cancellationWindowPassed: String
    val cancellationNotPaid: String

    // Privacy Policy
    val privacyTitle: String
    val privacyControllerHeading: String
    val privacyControllerBody: String
    val privacyDataHeading: String
    val privacyDataBody: String
    val privacyPurposeHeading: String
    val privacyPurposeBody: String
    val privacyRecipientsHeading: String
    val privacyRecipientsBody: String
    val privacyRetentionHeading: String
    val privacyRetentionBody: String
    val privacyRightsHeading: String
    val privacyRightsBody: String
    val privacyContactHeading: String
    val privacyContactBody: String
    val privacyPolicyLink: String
    val privacyCookiesHeading: String
    val privacyCookiesBody: String

    // Cookie consent
    val cookieBannerText: String
    val cookieBannerAccept: String
    val cookieBannerReject: String
    val cookieBannerMore: String
    val cookieSettingsLink: String
    val registrationPrivacyNote: String

    // Waitlist
    val registerAsSubstitute: String
    val substituteFormHeading: String
    val waitlistedStatus: String
    val substituteInfoNote: String
    val substitutesSectionTitle: String

    // Omluvenky z lekce (admin)
    val optedOutSectionTitle: String
    val optedOutSectionNote: String
    val revokeOptOut: String
    val tooltipRevokeOptOut: String
    val revokeOptOutConfirmTitle: String
    fun revokeOptOutConfirmText(name: String): String
    val revokeOptOutCreditNote: String
    fun toastOptOutRevoked(name: String): String

    // Zrušení účasti adminem z detailu lekce/akce (i po uzávěrce s plnou vratkou)
    val cancelParticipation: String
    val tooltipCancelParticipation: String
    val cancelParticipationTitle: String
    fun cancelParticipationLessonText(name: String): String
    fun cancelParticipationReservationText(name: String): String
    val cancelParticipationRefundLabel: String
    val cancelParticipationRefundHint: String
    fun toastParticipationCancelled(name: String): String
    fun toastParticipationCancelledWithRefund(name: String, amount: String): String
    val waitlistCapacityLabel: String
    fun waitlistPositionLabel(position: Int): String

    // Filtr typu v admin přehledu rezervací
    val reservationKindFilter: String
    val reservationKindAll: String
    val reservationKindInstance: String
    val reservationKindSeries: String
    val reservationKindSlot: String

    // Rezervace časového úseku (hlídání)
    /** „út 14. 10. 9:00–11:30“ — úsek je vždy v jednom dni. */
    fun slotInterval(start: LocalDateTime, end: LocalDateTime): String
    /** Odkaz u předem vybraného počtu míst, který formulář zavře. */
    val changeSelection: String

    // Lektorský přehled „Moje lekce“
    val lecturerMyLessons: String
    val lecturerNoEvents: String
    val lecturerKindCourse: String
    val lecturerKindLesson: String
    val lecturerKindEvent: String
    val lecturerNextLesson: String
    val lecturerLastLesson: String
    fun lecturerLessonCount(count: Int): String
    fun lecturerOccupancy(occupied: Int, capacity: Int): String
    fun lecturerWaitlistCount(count: Int): String
    val lecturerCancelled: String
    val lecturerBackToList: String
    val lecturerOpenCourse: String
    fun lecturerPartOfCourse(title: String): String
    val lecturerParticipants: String
    val lecturerNoParticipants: String
    val lecturerOptedOut: String
    val lecturerWaitlist: String
    val lecturerFromCourse: String
    val lecturerCourseLessons: String
    fun lecturerOptedOutCount(count: Int): String
    fun lecturerSeats(count: Int): String
    val lecturerInviteTitle: String
    val lecturerInviteLoginText: String
    fun lecturerInviteLinkText(accountEmail: String): String
    val lecturerInviteLinkButton: String
    fun lecturerInviteLinked(email: String): String
}
