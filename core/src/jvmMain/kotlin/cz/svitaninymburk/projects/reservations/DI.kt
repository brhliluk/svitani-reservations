package cz.svitaninymburk.projects.reservations

import cz.svitaninymburk.projects.reservations.auth.BCryptHashingService
import cz.svitaninymburk.projects.reservations.auth.GoogleAuthService
import cz.svitaninymburk.projects.reservations.auth.HashingService
import cz.svitaninymburk.projects.reservations.auth.JwtTokenService
import cz.svitaninymburk.projects.reservations.qr.QrCodeService
import cz.svitaninymburk.projects.reservations.repository.auth.ExposedRefreshTokenRepository
import cz.svitaninymburk.projects.reservations.repository.auth.InMemoryRefreshTokenRepository
import cz.svitaninymburk.projects.reservations.repository.auth.RefreshTokenRepository
import cz.svitaninymburk.projects.reservations.repository.audit.AuditRepository
import cz.svitaninymburk.projects.reservations.repository.audit.ExposedAuditRepository
import cz.svitaninymburk.projects.reservations.repository.payment.ExposedPaymentEventRepository
import cz.svitaninymburk.projects.reservations.repository.payment.PaymentEventRepository
import cz.svitaninymburk.projects.reservations.repository.event.EventDefinitionRepository
import cz.svitaninymburk.projects.reservations.repository.event.EventInstanceRepository
import cz.svitaninymburk.projects.reservations.repository.event.EventSeriesRepository
import cz.svitaninymburk.projects.reservations.repository.event.ExposedEventDefinitionRepository
import cz.svitaninymburk.projects.reservations.repository.event.ExposedEventInstanceRepository
import cz.svitaninymburk.projects.reservations.repository.event.ExposedEventSeriesRepository
import cz.svitaninymburk.projects.reservations.repository.event.ExposedSeriesAwareCapacityGuard
import cz.svitaninymburk.projects.reservations.repository.event.ExposedSeriesLessonLoad
import cz.svitaninymburk.projects.reservations.repository.event.InMemoryEventDefinitionRepository
import cz.svitaninymburk.projects.reservations.repository.event.InMemoryEventInstanceRepository
import cz.svitaninymburk.projects.reservations.repository.event.InMemoryEventSeriesRepository
import cz.svitaninymburk.projects.reservations.repository.event.SeriesAwareCapacityGuard
import cz.svitaninymburk.projects.reservations.repository.event.SeriesAwareEventInstanceRepository
import cz.svitaninymburk.projects.reservations.repository.event.SeriesLessonLoad
import cz.svitaninymburk.projects.reservations.repository.reservation.ExposedReservationRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.ExposedSeriesLessonOptOutRepository
import cz.svitaninymburk.projects.reservations.repository.confirmation.ExposedProviderConfirmationTokenRepository
import cz.svitaninymburk.projects.reservations.repository.confirmation.ProviderConfirmationTokenRepository
import cz.svitaninymburk.projects.reservations.repository.claim.ExposedReservationClaimTokenRepository
import cz.svitaninymburk.projects.reservations.repository.claim.ReservationClaimTokenRepository
import cz.svitaninymburk.projects.reservations.repository.lecturer.ExposedLecturerRepository
import cz.svitaninymburk.projects.reservations.repository.lecturer.LecturerRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.InMemoryReservationRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.ReservationRepository
import cz.svitaninymburk.projects.reservations.repository.reservation.SeriesLessonOptOutRepository
import cz.svitaninymburk.projects.reservations.repository.settings.AppSettingsRepository
import cz.svitaninymburk.projects.reservations.repository.settings.ExposedAppSettingsRepository
import cz.svitaninymburk.projects.reservations.repository.user.ExposedUserRepository
import cz.svitaninymburk.projects.reservations.repository.user.InMemoryUserRepository
import cz.svitaninymburk.projects.reservations.repository.user.UserRepository
import cz.svitaninymburk.projects.reservations.repository.attendance.AttendanceRepository
import cz.svitaninymburk.projects.reservations.repository.attendance.ExposedAttendanceRepository
import cz.svitaninymburk.projects.reservations.repository.wallet.ExposedWalletRepository
import cz.svitaninymburk.projects.reservations.repository.wallet.WalletRepository
import cz.svitaninymburk.projects.reservations.service.*
import cz.svitaninymburk.projects.reservations.settings.AppSettingsProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.serialization.kotlinx.json.json
import org.koin.dsl.bind
import org.koin.dsl.binds
import org.koin.dsl.module


val appModule = module {
    single {
        JwtTokenService.Companion.JwtConfig(
            secret = System.getenv("JWT_CONFIG_SECRET") ?: error("JWT_CONFIG_SECRET required"),
            issuer = System.getenv("JWT_CONFIG_ISSUER") ?: error("JWT_CONFIG_ISSUER required"),
            audience = System.getenv("JWT_CONFIG_AUDIENCE") ?: error("JWT_CONFIG_AUDIENCE required"),
            realm = "Access to Reservation System"
        )
    }

    single {
        HttpClient(CIO) {
            install(ContentNegotiation) {
                json(AppJson)
            }
            install(Logging) {
                level = LogLevel.INFO
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 30_000
                connectTimeoutMillis = 10_000
                socketTimeoutMillis = 30_000
            }
        }
    }

    single { PaymentTrigger() }

    single { GoogleAuthService(clientId = System.getenv("GOOGLE_CLIENT_ID") ?: "not-configured") }

    single { JwtTokenService(get()) }
    single<HashingService> { BCryptHashingService() }

    // Auth & Users
    single<RefreshTokenRepository> { ExposedRefreshTokenRepository() }
    single<UserRepository> { ExposedUserRepository() }

    // Events
    single<EventDefinitionRepository> { ExposedEventDefinitionRepository() }
    single<EventSeriesRepository> { ExposedEventSeriesRepository() }
    single<SeriesLessonLoad> { ExposedSeriesLessonLoad() }
    single<SeriesAwareCapacityGuard> { ExposedSeriesAwareCapacityGuard() }
    single<EventInstanceRepository> {
        SeriesAwareEventInstanceRepository(
            delegate = ExposedEventInstanceRepository(),
            load = get(),
            guard = get(),
        )
    }

    // Reservations
    single<ReservationRepository> { ExposedReservationRepository() }
    // Poskytovatele úseků registruje volitelný modul (hlídání); bez něj je null.
    single { ReservationTargetResolver(get(), get(), getOrNull<SlotBookingProvider>()) }
    single<PaymentEventRepository> { ExposedPaymentEventRepository() }

    // Audit log
    single<AuditRepository> { ExposedAuditRepository() }
    single { AuditService(get()) }
    single<SeriesLessonOptOutRepository> { ExposedSeriesLessonOptOutRepository() }

    // Wallets
    single<WalletRepository> { ExposedWalletRepository() }
    single { WalletService(get()) }
    single { RefundService(get(), get(), get(), audit = get(), emailDispatcher = get()) }

    // Attendance
    single<AttendanceRepository> { ExposedAttendanceRepository() }
    single { AttendanceService(get(), get(), get(), get()) }

    // Settings
    single { ExposedAppSettingsRepository() } bind AppSettingsRepository::class
    single { AppSettingsProvider(get()) }
    single { AppSettingsService(get(), get(), get()) } bind AppSettingsServiceInterface::class

    single { AuthService(get(), get(), get(), get(), get(), get(), get(), lecturerAccess = get()) } bind AuthServiceInterface::class
    single { AuthRefreshTokenService(get(), get(), get()) } bind RefreshTokenServiceInterface::class
    single { RefreshTokenService(get(), get()) }
    single { EventService(get(), get(), get()) } bind EventServiceInterface::class
    single { AuthenticatedEventService(get(), get(), get(), lecturerNotifier = get()) } bind AuthenticatedEventServiceInterface::class
    // Obalené auditem, ať se každý pokus o odeslání zapíše do historie na jednom místě
    single {
        val gmail = GmailEmailService(
            settings = get(),
            appBaseUrl = System.getenv("APP_BASE_URL") ?: error("APP_BASE_URL env var is required"),
            eventRepository = get(),
            eventSeriesRepository = get(),
            targetResolver = get(),
        )
        AuditingEmailService(gmail, gmail, gmail, audit = get(), confirmationDelegate = gmail)
    } binds arrayOf(EmailService::class, LectorEmailService::class, WalletEmailService::class, ProviderConfirmationEmailService::class)
    single { QrCodeService() }
    single { BackendQrCodeGenerator(get(), get()) } bind QrCodeGeneratorService::class
    single { WaitlistPromoter(get(), get(), get(), get(), get(), appBaseUrl = System.getenv("APP_BASE_URL") ?: "https://rezervace.svitaninymburk.cz", audit = get(), emailDispatcher = get(), targetResolver = get()) }
    single<ReservationClaimTokenRepository> { ExposedReservationClaimTokenRepository() }
    single {
        ReservationClaimService(
            reservationRepository = get(),
            eventInstanceRepository = get(),
            eventSeriesRepository = get(),
            userRepository = get(),
            claimTokenRepository = get(),
            emailService = get(),
            appBaseUrl = System.getenv("APP_BASE_URL") ?: "https://rezervace.svitaninymburk.cz",
            audit = get(),
            targetResolver = get(),
        )
    }
    single { ReservationService(get(), get(), get(), get(), get(), get(), get(), get(), appBaseUrl = System.getenv("APP_BASE_URL") ?: "https://rezervace.svitaninymburk.cz", seriesLessonOptOutRepository = get(), walletService = get(), walletEmailService = get(), appSettingsProvider = get(), userRepository = get(), emailDispatcher = get(), audit = get(), refundService = get(), waitlistPromoter = get(), claimService = get(), targetResolver = get(), lecturerNotifier = get(), providerConfirmations = get()) } bind ReservationServiceInterface::class
    single<ProviderConfirmationTokenRepository> { ExposedProviderConfirmationTokenRepository() }
    single {
        ProviderConfirmationService(
            reservationRepository = get(),
            tokenRepository = get(),
            targetResolver = get(),
            emailService = get(),
            confirmationEmails = get(),
            qrCodeService = get(),
            appBaseUrl = System.getenv("APP_BASE_URL") ?: "https://rezervace.svitaninymburk.cz",
            slotBookingProvider = getOrNull<SlotBookingProvider>(),
            emailDispatcher = get(),
            audit = get(),
        )
    }
    single { AuthenticatedReservationService(get(), get(), get(), get(), get(), claimService = get(), targetResolver = get()) } bind AuthenticatedReservationServiceInterface::class
    single { LessonOptOutRefunds(get(), get(), get(), get()) }
    single { PaymentPairingService(get(), get(), get(), get(), get(), get(), get(), get(), get(), lessonOptOutRefunds = get(), targetResolver = get()) }
    single { SeriesScheduleRefresher(get(), get()) }
    single { AdminService(get()) }
    single<EmailDispatcher> { BackgroundEmailDispatcher(scope = get(), audit = get()) }
    single {
        EmailResendService(
            auditRepository = get(),
            reservationRepository = get(),
            eventInstanceRepository = get(),
            eventSeriesRepository = get(),
            emailService = get(),
            qrCodeService = get(),
            appBaseUrl = System.getenv("APP_BASE_URL") ?: "https://rezervace.svitaninymburk.cz",
            targetResolver = get(),
        )
    }
    single { AdminDashboardService(get(), get(), get(), get(), get(), get(), get(), walletService = get(), refundService = get(), seriesLessonOptOutRepository = get(), seriesScheduleRefresher = get(), waitlistPromoter = get(), audit = get(), auditRepository = get(), emailResender = get(), emailDispatcher = get(), lessonOptOutRefunds = get(), targetResolver = get(), lecturerNotifier = get()) } bind AdminServiceInterface::class
    single { UserService(get(), get()) }

    // Lektoři
    single<LecturerRepository> { ExposedLecturerRepository() }
    single {
        LecturerAccess(
            eventDefinitionRepository = get(),
            eventSeriesRepository = get(),
            eventInstanceRepository = get(),
            reservationRepository = get(),
            seriesLessonOptOutRepository = get(),
            lecturerRepository = get(),
            userRepository = get(),
            audit = get(),
        )
    }
    single { LecturerService(get()) } bind LecturerServiceInterface::class
    single {
        LecturerNotifier(
            eventDefinitionRepository = get(),
            eventSeriesRepository = get(),
            eventInstanceRepository = get(),
            lecturerAccess = get(),
            lecturerRepository = get(),
            lectorEmailService = get(),
            appBaseUrl = System.getenv("APP_BASE_URL") ?: "https://rezervace.svitaninymburk.cz",
            emailDispatcher = get(),
        )
    }
}
