package cz.svitaninymburk.projects.reservations.ui

import cz.svitaninymburk.projects.reservations.LocalWebFeatures
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import app.softwork.routingcompose.Path
import app.softwork.routingcompose.Router
import cz.svitaninymburk.projects.reservations.ui.dashboard.usecase.parseUuidOrNull
import cz.svitaninymburk.projects.reservations.ui.lecturer.LecturerCourseScreen
import cz.svitaninymburk.projects.reservations.ui.lecturer.LecturerEventsScreen
import cz.svitaninymburk.projects.reservations.ui.lecturer.LecturerLessonScreen
import cz.svitaninymburk.projects.reservations.HeaderLink
import cz.svitaninymburk.projects.reservations.PageContext
import cz.svitaninymburk.projects.reservations.WebFeature
import cz.svitaninymburk.projects.reservations.analytics.Analytics
import cz.svitaninymburk.projects.reservations.i18n.strings
import cz.svitaninymburk.projects.reservations.ui.admin.AdminDashboardScreen
import cz.svitaninymburk.projects.reservations.ui.admin.AdminLayout
import cz.svitaninymburk.projects.reservations.ui.admin.events.AdminAttendanceScreen
import cz.svitaninymburk.projects.reservations.ui.admin.events.create.AdminCreateEventScreen
import cz.svitaninymburk.projects.reservations.ui.admin.events.definition.AdminCreateEventDefinitionScreen
import cz.svitaninymburk.projects.reservations.ui.admin.events.definition.AdminEditEventDefinitionScreen
import cz.svitaninymburk.projects.reservations.ui.admin.events.instance.AdminCreateEventInstanceScreen
import cz.svitaninymburk.projects.reservations.ui.admin.events.instance.AdminEditEventInstanceScreen
import cz.svitaninymburk.projects.reservations.ui.admin.events.series.AdminCreateEventSeriesScreen
import cz.svitaninymburk.projects.reservations.ui.admin.events.series.AdminEditEventSeriesScreen
import cz.svitaninymburk.projects.reservations.ui.admin.events.AdminEventCreateChooseScreen
import cz.svitaninymburk.projects.reservations.ui.admin.events.detail.AdminEventDetailScreen
import cz.svitaninymburk.projects.reservations.ui.admin.events.EventPreviewScreen
import cz.svitaninymburk.projects.reservations.ui.admin.events.AdminEventsScreen
import cz.svitaninymburk.projects.reservations.ui.admin.schedule.AdminScheduleScreen
import cz.svitaninymburk.projects.reservations.ui.admin.payments.AdminPaymentsScreen
import cz.svitaninymburk.projects.reservations.ui.admin.reservations.AdminReservationsScreen
import cz.svitaninymburk.projects.reservations.ui.admin.settings.AdminSettingsScreen
import cz.svitaninymburk.projects.reservations.ui.admin.users.AdminUsersScreen
import cz.svitaninymburk.projects.reservations.ui.admin.wallet.AdminWalletsScreen
import cz.svitaninymburk.projects.reservations.ui.auth.ResetPasswordScreen
import cz.svitaninymburk.projects.reservations.ui.claim.ClaimOfferDialog
import cz.svitaninymburk.projects.reservations.ui.confirmation.ProviderConfirmationScreen
import cz.svitaninymburk.projects.reservations.ui.claim.ClaimReservationsScreen
import cz.svitaninymburk.projects.reservations.ui.dashboard.DashboardScreen
import cz.svitaninymburk.projects.reservations.ui.dashboard.MyReservationsScreen
import cz.svitaninymburk.projects.reservations.ui.reservation.detail.ReservationDetailScreen
import cz.svitaninymburk.projects.reservations.ui.wallet.WalletScreen
import cz.svitaninymburk.projects.reservations.ui.util.Toast
import cz.svitaninymburk.projects.reservations.ui.util.ToastType
import cz.svitaninymburk.projects.reservations.user.User
import dev.kilua.core.IComponent
import dev.kilua.html.a
import dev.kilua.html.aside
import dev.kilua.html.button
import dev.kilua.html.div
import dev.kilua.html.footer
import dev.kilua.html.main
import dev.kilua.html.p
import dev.kilua.routing.RoutingBuilder
import dev.kilua.routing.StringRoutingContext
import dev.kilua.routing.browserRouter
import kotlinx.coroutines.CancellationException
import kotlin.uuid.Uuid

/** [features] jsou volitelné moduly, které do aplikace přidal kořenový projekt. */
@Composable
fun IComponent.MainLayout(features: List<WebFeature> = emptyList()) {
    val scope = rememberCoroutineScope()
    val session = remember { buildSessionModel(scope) }
    val headerLinks = visibleHeaderLinks(features, session)

    LaunchedEffect(Unit) { session.refresh() }
    // Admin se neměří. SideEffect proběhne dřív, než se rozběhne LaunchedEffect s page_view.
    SideEffect { Analytics.isSuppressed = session.isAdmin }

    // Admin menu je hluboko v layoutu; moduly se k němu dostanou přes CompositionLocal.
    CompositionLocalProvider(LocalWebFeatures provides features) {
        MainRoutes(session, features, headerLinks)
    }
}

@Composable
private fun IComponent.MainRoutes(session: SessionModel, features: List<WebFeature>, headerLinks: List<HeaderLink>) {
    if (!session.isLoaded) {
        div {}
    } else if (session.isAdmin) {
        // ADMIN VIDÍ ADMIN LAYOUT
        Toast(
            message = session.toast?.message,
            type = session.toast?.type ?: ToastType.Success,
            onDismiss = { session.dismissToast() },
        )

        ClaimOfferDialog(session)
        browserRouter {
            route("/admin") {
                view {
                    AdminRoute(session) {
                        AdminDashboardScreen()
                    }
                }
                route("/schedule") {
                    view {
                        AdminRoute(session) {
                            AdminScheduleScreen()
                        }
                    }
                }
                route("/events") {
                    view {
                        AdminRoute(session) {
                            AdminEventsScreen()
                        }
                    }
                    route("/instance") { string { eventId ->
                        view { id ->
                            AdminRoute(session) {
                                key(id) { AdminEventDetailScreen(eventId = id, isSeries = false) }
                            }
                        }
                        route("/attendance") {
                            view {
                                AdminRoute(session) {
                                    val id = eventId.observedValue()
                                    key(id) { AdminAttendanceScreen(eventId = id, isSeries = false) }
                                }
                            }
                        }
                        route("/edit") {
                            view {
                                AdminRoute(session) {
                                    val id = eventId.observedValue()
                                    key(id) { AdminEditEventInstanceScreen(id = id) }
                                }
                            }
                        }
                        route("/preview") {
                            view {
                                AdminRoute(session) {
                                    val id = eventId.observedValue()
                                    key(id) { EventPreviewScreen(eventId = id, isSeries = false, currentUser = session.currentUser!!) }
                                }
                            }
                        }
                    } }
                    route("/series") { string { seriesId ->
                        view { id ->
                            AdminRoute(session) {
                                key(id) { AdminEventDetailScreen(eventId = id, isSeries = true) }
                            }
                        }
                        route("/attendance") {
                            view {
                                AdminRoute(session) {
                                    val id = seriesId.observedValue()
                                    key(id) { AdminAttendanceScreen(eventId = id, isSeries = true) }
                                }
                            }
                        }
                        route("/edit") {
                            view {
                                AdminRoute(session) {
                                    val id = seriesId.observedValue()
                                    key(id) { AdminEditEventSeriesScreen(id = id) }
                                }
                            }
                        }
                        route("/preview") {
                            view {
                                AdminRoute(session) {
                                    val id = seriesId.observedValue()
                                    key(id) { EventPreviewScreen(eventId = id, isSeries = true, currentUser = session.currentUser!!) }
                                }
                            }
                        }
                    } }
                    route("/new") {
                        view {
                            AdminRoute(session) {
                                AdminCreateEventScreen(currentUser = session.currentUser!!)
                            }
                        }
                    }
                    route("/create") {
                        route("/definition") {
                            view {
                                AdminRoute(session) {
                                    AdminCreateEventDefinitionScreen(currentUser = session.currentUser!!)
                                }
                            }
                        }
                        route("/choose") {
                            string {
                                view { definitionId ->
                                    AdminRoute(session) {
                                        key(definitionId) { AdminEventCreateChooseScreen(definitionId = definitionId) }
                                    }
                                }
                            }
                        }
                        route("/instance") {
                            view {
                                AdminRoute(session) {
                                    AdminCreateEventInstanceScreen(currentUser = session.currentUser!!)
                                }
                            }
                            string {
                                view { definitionId ->
                                    AdminRoute(session) {
                                        key(definitionId) {
                                            AdminCreateEventInstanceScreen(currentUser = session.currentUser!!, preselectedDefinitionId = definitionId)
                                        }
                                    }
                                }
                            }
                        }
                        route("/series") {
                            view {
                                AdminRoute(session) {
                                    AdminCreateEventSeriesScreen(currentUser = session.currentUser!!)
                                }
                            }
                            string {
                                view { definitionId ->
                                    AdminRoute(session) {
                                        key(definitionId) {
                                            AdminCreateEventSeriesScreen(currentUser = session.currentUser!!, preselectedDefinitionId = definitionId)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    route("/definition") {
                        string { definitionId ->
                            route("/edit") {
                                view {
                                    AdminRoute(session) {
                                        val id = definitionId.observedValue()
                                        key(id) { AdminEditEventDefinitionScreen(id = id) }
                                    }
                                }
                            }
                        }
                    }
                }
                route("/reservations") { context ->
                    view {
                        AdminRoute(session) {
                            AdminReservationsScreen(initialSearch = context.parameters?.map?.get("search")?.firstOrNull())
                        }
                    }
                }
                route("/users") {
                    view {
                        AdminRoute(session) {
                            AdminUsersScreen(currentUserId = session.currentUser!!.id)
                        }
                    }
                }
                route("/settings") {
                    view {
                        AdminRoute(session) {
                            AdminSettingsScreen()
                        }
                    }
                }
                route("/payments") {
                    view {
                        AdminRoute(session) {
                            AdminPaymentsScreen()
                        }
                    }
                }
                features.flatMap { it.adminPages }.forEach { page ->
                    route(page.path) {
                        page.detail?.let { detail ->
                            string {
                                // Hodnotu brát z parametru view, ne z kontextu (`it.value`): kontext je obyčejné
                                // pole mimo Compose, takže při přechodu /x/new → /x/<id> by se view přeskočil
                                // a zůstala by stará obrazovka. key(id) dá každé adrese čerstvý stav obrazovky.
                                view { id ->
                                    AdminRoute(session) {
                                        key(id) {
                                            detail(this, PageContext(session.currentUser, session.walletCode), id)
                                        }
                                    }
                                }
                            }
                        }
                        view {
                            AdminRoute(session) {
                                page.content(this, PageContext(session.currentUser, session.walletCode))
                            }
                        }
                    }
                }
                route("/wallets") {
                    // Proklik z historie: /admin/wallets/{kód} otevře rovnou detail peněženky.
                    string {
                        view { walletCode ->
                            AdminRoute(session) {
                                key(walletCode) { AdminWalletsScreen(preselectCode = walletCode) }
                            }
                        }
                    }
                    view {
                        AdminRoute(session) {
                            AdminWalletsScreen()
                        }
                    }
                }
            }
            publicRoutes(session, features, headerLinks)
        }

    } else {
        Toast(
            message = session.toast?.message,
            type = session.toast?.type ?: ToastType.Success,
            onDismiss = { session.dismissToast() },
        )

        ClaimOfferDialog(session)

        browserRouter {
            route("/admin") {
                view {
                    val router = Router.current
                    LaunchedEffect(Unit) { router.navigate("/") }
                }
            }
            publicRoutes(session, features, headerLinks)
        }
    }
}

/**
 * Veřejné stránky — stejné pro admina i ostatní, liší se jen tím, co je před
 * nimi v routeru. Poslední `view` přesměruje neznámou adresu na přehled.
 */
private fun RoutingBuilder.publicRoutes(
    session: SessionModel,
    features: List<WebFeature>,
    headerLinks: List<HeaderLink>,
) {
    route("/") { context ->
        view {
            UserRoute(session, headerLinks) {
                DashboardScreen(
                    user = session.currentUser,
                    walletCode = session.walletCode,
                    initialFilterId = context.parameters?.map?.get("filter")?.firstOrNull(),
                    initialSeriesId = context.parameters?.map?.get("series")?.firstOrNull(),
                    initialInstanceId = context.parameters?.map?.get("event")?.firstOrNull(),
                )
            }
        }
    }

    route("/reservation") {
        string {
            view { reservationId ->
                val reservationUuid =
                    try { Uuid.parse(reservationId) }
                    catch (_: IllegalArgumentException) { null }
                val router = Router.current
                UserRoute(session, headerLinks) {
                    key(reservationId) {
                        if (reservationUuid == null) LaunchedEffect(Unit) { router.navigate("/") }
                        else ReservationDetailScreen(reservationId = reservationUuid, onBackClick = { router.navigate("/") })
                    }
                }
            }
        }
    }

    route("/my-reservations") {
        view {
            val router = Router.current
            val user = session.currentUser
            UserRoute(session, headerLinks) {
                if (user == null) LaunchedEffect(Unit) { router.navigate("/") }
                else MyReservationsScreen(userId = user.id, onBackClick = { router.navigate("/") })
            }
        }
    }

    lecturerRoutes(session, headerLinks)

    route("/wallet") {
        string {
            view { code ->
                UserRoute(session, headerLinks) {
                    key(code) { WalletScreen(initialCode = code, initialEmail = session.currentUser?.email ?: "") }
                }
            }
        }
        view {
            UserRoute(session, headerLinks) {
                WalletScreen()
            }
        }
    }

    route("/reset-password") {
        string {
            view { token ->
                val router = Router.current
                UserRoute(session, headerLinks) {
                    key(token) { ResetPasswordScreen(token = token, onSuccess = { router.navigate("/") }) }
                }
            }
        }
    }
    route("/claim-reservations") {
        string {
            view { token ->
                val router = Router.current
                UserRoute(session, headerLinks) {
                    key(token) {
                        ClaimReservationsScreen(
                            token = token,
                            onOpenMyReservations = { router.navigate("/my-reservations") },
                        )
                    }
                }
            }
        }
    }
    // Odkaz z mailu chůvě: potvrzení hlídání. Bez přihlášení, průkazem je odkaz.
    route("/confirm") {
        string {
            view { token ->
                UserRoute(session, headerLinks) {
                    key(token) { ProviderConfirmationScreen(token = token) }
                }
            }
        }
    }
    route("/privacy") {
        view {
            UserRoute(session, headerLinks) {
                PrivacyScreen()
            }
        }
    }
    features.flatMap { it.publicPages }.forEach { page ->
        route(page.path) {
            view {
                UserRoute(session, headerLinks) {
                    page.content(this, PageContext(user = session.currentUser, walletCode = session.walletCode))
                }
            }
        }
    }
    view {
        val router = Router.current
        LaunchedEffect(Unit) { router.navigate("/") }
    }
}

/**
 * Lektorský přehled. Odkazy z mailů nesou `?pozvanka=<token>`, kterým si lektor
 * připojí adresu k účtu; query se čte z routeru (Compose stav), ne z kontextu routy.
 */
private fun RoutingBuilder.lecturerRoutes(session: SessionModel, headerLinks: List<HeaderLink>) {
    route("/lektor") {
        view {
            val router = Router.current
            val invite = router.currentPath().inviteToken()
            UserRoute(session, headerLinks) {
                key(invite) {
                    LecturerEventsScreen(
                        session = session,
                        inviteToken = invite,
                        onOpen = { router.navigate(it) },
                        onInviteDone = { router.navigate("/lektor") },
                    )
                }
            }
        }
        route("/lekce") {
            string {
                view { id ->
                    val router = Router.current
                    val invite = router.currentPath().inviteToken()
                    UserRoute(session, headerLinks) {
                        key(id, invite) {
                            val uuid = parseUuidOrNull(id)
                            if (uuid == null) LaunchedEffect(Unit) { router.navigate("/lektor") }
                            else LecturerLessonScreen(
                                session = session,
                                lessonId = uuid,
                                inviteToken = invite,
                                onNavigate = { router.navigate(it) },
                                onInviteDone = { router.navigate("/lektor/lekce/$id") },
                            )
                        }
                    }
                }
            }
        }
        route("/kurz") {
            string {
                view { id ->
                    val router = Router.current
                    val invite = router.currentPath().inviteToken()
                    UserRoute(session, headerLinks) {
                        key(id, invite) {
                            val uuid = parseUuidOrNull(id)
                            if (uuid == null) LaunchedEffect(Unit) { router.navigate("/lektor") }
                            else LecturerCourseScreen(
                                session = session,
                                courseId = uuid,
                                inviteToken = invite,
                                onNavigate = { router.navigate(it) },
                                onInviteDone = { router.navigate("/lektor/kurz/$id") },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun Path.inviteToken(): String? =
    parameters?.map?.get("pozvanka")?.firstOrNull()?.takeIf { it.isNotBlank() }

/**
 * Odkazy modulů do hlavičky, které se mají ukázat. Ptá se až po načtení session
 * a znovu po každém přihlášení nebo odhlášení — co modul nabízí, může záviset na roli.
 */
@Composable
private fun visibleHeaderLinks(features: List<WebFeature>, session: SessionModel): List<HeaderLink> {
    var visible by remember { mutableStateOf(emptyList<HeaderLink>()) }
    LaunchedEffect(features, session.isLoaded, session.currentUser?.id) {
        if (!session.isLoaded) return@LaunchedEffect
        visible = features.flatMap { it.headerLinks }.filter { link ->
            try {
                link.isVisible()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }
    }
    return visible
}

/**
 * Hodnota segmentu `{id}` pro view vnořené routy (`/x/{id}/edit`). Taková view parametr
 * nedostává a kontext je obyčejné pole mimo Compose — při přechodu `/x/A/edit` → `/x/B/edit`
 * by se view přeskočilo a zůstala by stará obrazovka. Čtení aktuální adresy z routeru (je to
 * Compose stav) view při změně adresy překreslí. Přímá view berou hodnotu z parametru
 * `view { id -> }`, jako u `adminPages`.
 */
@Composable
private fun StringRoutingContext.observedValue(): String {
    Router.current.currentPath()
    return value
}

/**
 * Administrační obrazovka v postranním menu. Do admin větve se routuje jen
 * s přihlášeným adminem, proto je `currentUser` na tomhle místě jistota.
 */
@Composable
private fun IComponent.AdminRoute(session: SessionModel, content: @Composable IComponent.() -> Unit) {
    AdminLayout(user = session.currentUser!!, onLogout = { session.logout() }, content = content)
}

/**
 * Veřejná obrazovka s hlavičkou. Odkaz do administrace se v hlavičce ukáže sám
 * podle role — dřív o tom rozhodovalo to, ze které větve routeru se `UserShell` volal.
 */
@Composable
private fun IComponent.UserRoute(
    session: SessionModel,
    headerLinks: List<HeaderLink>,
    content: @Composable IComponent.() -> Unit,
) {
    val router = Router.current
    UserShell(
        user = session.currentUser,
        headerLinks = headerLinks,
        currentPath = router.currentPath().path,
        onNavigate = { router.navigate(it) },
        walletCode = session.walletCode,
        onShowMessage = session::showMessage,
        onLogin = { session.refresh(); session.checkClaimable() },
        onLogout = { session.logout() },
        onOpenMyReservations = { router.navigate("/my-reservations") },
        onOpenMyWallet = { session.walletCode?.let { router.navigate("/wallet/$it") } },
        onNavigateToDashboard = { router.navigate("/") },
        onNavigateToAdmin = if (session.isAdmin) ({ router.navigate("/admin") }) else null,
        isLecturer = session.isLecturer,
        onOpenMyLessons = { router.navigate("/lektor") },
        loginRequested = session.loginRequested,
        onLoginRequestHandled = session::loginRequestHandled,
        content = content,
    )
}

@Composable
private fun IComponent.UserShell(
    user: User?,
    headerLinks: List<HeaderLink>,
    currentPath: String,
    onNavigate: (String) -> Unit,
    walletCode: String?,
    onShowMessage: (String, ToastType) -> Unit,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onOpenMyReservations: () -> Unit,
    onOpenMyWallet: () -> Unit,
    onNavigateToDashboard: () -> Unit,
    onNavigateToAdmin: (() -> Unit)? = null,
    isLecturer: Boolean = false,
    onOpenMyLessons: () -> Unit = {},
    loginRequested: Boolean = false,
    onLoginRequestHandled: () -> Unit = {},
    content: @Composable IComponent.() -> Unit,
) {
    val currentStrings by strings
    // Obal patří k shellu, ne k větvi routeru: bez flex sloupce nemá main co
    // roztáhnout a patička by u krátké stránky visela uprostřed.
    // Jedna page_view na adresu; query parametry (filtr přehledu) novou stránku nedělají.
    LaunchedEffect(currentPath) { Analytics.pageView(currentPath) }

    div(className = "min-h-screen flex flex-col bg-base-100 text-base-content") {
        AppHeader(
            user = user,
            headerLinks = headerLinks,
            currentPath = currentPath,
            onNavigate = onNavigate,
            walletCode = walletCode,
            onShowMessage = onShowMessage,
            onLogin = onLogin,
            onLogout = onLogout,
            onOpenMyReservations = onOpenMyReservations,
            onOpenMyWallet = onOpenMyWallet,
            onNavigateToDashboard = onNavigateToDashboard,
            onNavigateToAdmin = onNavigateToAdmin,
            isLecturer = isLecturer,
            onOpenMyLessons = onOpenMyLessons,
            loginRequested = loginRequested,
            onLoginRequestHandled = onLoginRequestHandled,
        )
        main(className = "flex-grow") { content() }
        ConsentBanner()
        footer(className = "footer footer-center p-8 text-base-content/50") {
            aside {
                a(href = "#", className = "link link-hover") { +currentStrings.contact }
                a(href = "/privacy", className = "link link-hover") { +currentStrings.privacyPolicyLink }
                if (Analytics.isAvailable && !Analytics.isSuppressed) {
                    button(className = "link link-hover") {
                        +currentStrings.cookieSettingsLink
                        onClick { Analytics.reopenConsent() }
                    }
                }
                p { +currentStrings.copyright }
            }
        }
    }
}