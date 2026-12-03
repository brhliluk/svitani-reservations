package cz.svitaninymburk.projects.reservations.i18n

interface ErrorStrings {
    // Auth errors
    val errorInvalidCredentials: String
    val errorUserAlreadyExists: String
    val errorInvalidGoogleToken: String
    val errorInvalidToken: String
    val errorTokenExpired: String
    val errorPasswordResetEmailNotSent: String
    val errorUserNotFound: String
    val errorProcessingRequest: String
    val errorNotLoggedIn: String
    fun errorLoggedInWithAnotherProvider(providerName: String?): String

    // Reservation errors
    val errorReservationNotFound: String
    val errorEventInstanceNotFound: String
    val errorEventSeriesNotFound: String
    val errorCapacityExceeded: String
    val errorMultipleSeatsNotAllowed: String
    val errorInvalidSeatCount: String
    val errorPaymentTypeNotAllowed: String
    fun errorRequiredFieldMissing(label: String): String
    val errorInvalidContactEmail: String
    val errorEventAlreadyFinished: String
    val errorEventAlreadyStarted: String
    val errorSeriesAlreadyStarted: String
    val errorRefundAmountRequired: String
    val errorInvalidRefundAmount: String
    val errorEventCancelled: String
    val errorFailedToGetReservations: String
    val errorNotASeriesReservation: String
    val errorInstanceNotInSeries: String
    val errorAlreadyOptedOut: String
    val errorAlreadyCancelled: String
    val errorAdminRevokeOptOutNotFound: String
    val errorAdminRevokeOptOutLessonFull: String
    val errorAdminRevokeOptOutFailed: String
    val errorAdminResendAuditEventNotFound: String
    val errorAdminResendNotResendable: String
    val errorAdminResendTargetNotFound: String
    fun errorAdminResendSendFailed(cause: String): String
    val errorWalletNotFound: String
    val errorWalletEmpty: String
    val errorWalletEmailMismatch: String
    val errorReservationDeadlinePassed: String
    val errorEventNotFull: String
    val errorWaitlistNotAvailable: String
    val errorWaitlistFull: String
    val errorAlreadyReservedSameEvent: String
    val errorAlreadyReservedParentSeries: String
    val errorAlreadyReservedSeriesLesson: String
    val errorAlreadyReservedSlotOverlap: String
    val errorSlotNotAligned: String
    val errorSlotDurationOutOfRange: String
    val errorSlotOutsideOpeningHours: String
    val errorSlotBeyondBookingHorizon: String
    val errorSlotCapacityExceeded: String
    val errorReservationAlreadyClaimed: String
    val errorReservationEmailDoesNotMatch: String
    val errorReservationNotClaimable: String
    val errorNothingToClaim: String
    val errorClaimLinkInvalid: String
    val errorConfirmationLinkInvalid: String
    val errorClaimLinkExpired: String
    fun errorClaimEmailSendFailed(cause: String): String

    // Lecturer errors
    val errorLecturerNotLoggedIn: String
    val errorLecturerEventNotFound: String
    val errorLecturerLinkInvalid: String
    val errorLecturerLinkExpired: String

    // Event errors
    fun errorEventInstanceNotFoundId(id: String): String
    fun errorEventDefinitionNotFoundId(id: String): String
    val errorFailedToGetDefinitions: String
    val errorFailedToGetInstances: String
    val errorFailedToGetSeries: String

    // Admin errors
    val errorAdminReservationNotFound: String
    fun errorWrongReservationState(stateName: String): String
    val errorAdminEventNotFound: String
    val errorAdminCourseNotFound: String
    val errorAdminUserNotFound: String
    val errorAdminDefinitionNotFound: String
    val errorAdminGetInstancesFailed: String
    val errorAdminCancelLessonInstanceNotFound: String
    val errorAdminCancelLessonFailed: String
    val errorAdminCancelLessonAlreadyStarted: String
    val errorAdminEventAlreadyPassed: String
    val errorAdminWalletOperationFailed: String

    // Settings errors
    val errorSettingsLoadFailed: String
    val errorSettingsSaveFailed: String
    fun errorSettingsEmailTestFailed(reason: String): String
    fun errorSettingsFioTestFailed(reason: String): String
    val errorSettingsEncryptionKeyMissing: String

    // Password change errors
    val errorWrongOldPassword: String
    val errorNotEmailUser: String
    val errorPasswordTooWeak: String
}
