package cz.svitaninymburk.projects.reservations.ui.reservation.detail

import cz.svitaninymburk.projects.reservations.ui.util.formatAmount
import dev.kilua.form.InputType
import dev.kilua.form.text.text
import androidx.compose.runtime.*
import cz.svitaninymburk.projects.reservations.i18n.AppStrings
import cz.svitaninymburk.projects.reservations.i18n.strings
import cz.svitaninymburk.projects.reservations.qr.QrCodeService
import cz.svitaninymburk.projects.reservations.reservation.PaymentType
import cz.svitaninymburk.projects.reservations.reservation.Reservation
import cz.svitaninymburk.projects.reservations.reservation.ReservationTarget
import cz.svitaninymburk.projects.reservations.shareSvgAsPng
import cz.svitaninymburk.projects.reservations.ui.components.CancellationPolicyBox
import cz.svitaninymburk.projects.reservations.ui.reservation.CustomFieldsDisplay
import cz.svitaninymburk.projects.reservations.ui.util.totalPriceLabel
import dev.kilua.core.IComponent
import dev.kilua.html.*
import dev.kilua.rpc.getService
import cz.svitaninymburk.projects.reservations.util.humanReadable
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import cz.svitaninymburk.projects.reservations.ui.components.rememberCopyFlash


@Composable
fun IComponent.ReservationDetailLayout(
    reservation: Reservation,
    target: ReservationTarget?,
    accountNumber: String,
    waitlistPosition: Int? = null,
    onCancelReservation: () -> Unit,
    onBackToDashboard: () -> Unit,
    /** Rezervace bez účtu, jejíž kontaktní e-mail sedí na přihlášený účet. Počítá server. */
    canBeClaimed: Boolean = false,
    isClaiming: Boolean = false,
    onClaimReservation: () -> Unit = {},
    /** Jsou k dispozici termíny kurzu? U jednorázových akcí ne. */
    hasLessons: Boolean = false,
    /** Termíny kurzu; vykreslí se jen když [hasLessons]. */
    lessonsSlot: @Composable IComponent.() -> Unit = {},
) {
    val currentStrings by strings
    val uiState = remember(reservation.status, reservation.isFree, currentStrings) { getReservationUiState(reservation, target, currentStrings) }
    val qrCodeService = remember { QrCodeService() }

    val qrCodeSvg = remember(reservation, target, accountNumber, uiState.showPaymentInfo) {
        if (uiState.showPaymentInfo) qrCodeService.generateReservationPaymentSvg(reservation, target, accountNumber)
        else ""
    }

    div(className = "min-h-screen bg-base-200 flex items-center justify-center p-4 font-sans") {

        div(className = "card w-full max-w-5xl bg-base-100 shadow-xl overflow-hidden") {

            div(className = "${uiState.headerBgClass} p-8 text-center border-b border-base-200 transition-colors duration-300") {
                div(className = "flex justify-center mb-3") {
                    div(className = "rounded-full p-4 ${uiState.iconBgClass}") {
                        span(className = "size-12 ${uiState.iconClass}")
                    }
                }
                h1(className = "text-3xl font-bold text-base-content tracking-wide") { +uiState.title }
                p(className = "${uiState.textColorClass} font-bold mt-2 uppercase tracking-wider text-sm opacity-90") { +uiState.subtitle }
            }

            div(className = "card-body p-0") {
                div(className = "grid grid-cols-1 lg:grid-cols-2") {

                    // --- LEVÁ ČÁST: DETAIL ---
                    div(className = "p-8 lg:p-12 flex flex-col gap-6 border-b lg:border-b-0 lg:border-r border-base-200") {

                        // ... (Zobrazení detailů rezervace - stejné jako minule) ...
                        div {
                            h2(className = "text-xs font-bold uppercase tracking-widest text-base-content/50 mb-2") { +currentStrings.reservationSummary }
                            h3(className = "text-3xl font-bold text-primary mb-2") {
                                +(target?.title ?: currentStrings.eventNoLongerAvailable)
                            }
                            if (target != null) {
                                div(className = "flex items-center gap-2 text-base-content/70 font-medium") {
                                    span(className = "icon-[heroicons--calendar] size-5")
                                    span {
                                        +if (target is ReservationTarget.Slot) {
                                            currentStrings.slotInterval(target.startDateTime, target.endDateTime)
                                        } else {
                                            target.startDateTime.humanReadable
                                        }
                                    }
                                }
                            }
                        }

                        div(className = "flex flex-col gap-4 bg-base-200/50 p-6 rounded-xl") {
                            DetailRow(currentStrings.status, uiState.statusLabel)
                            if (waitlistPosition != null) {
                                DetailRow(currentStrings.waitlistedStatus, currentStrings.waitlistPositionLabel(waitlistPosition))
                            }
                            DetailRow(currentStrings.name, reservation.contactName)
                            DetailRow(currentStrings.seatCountLabel, "${reservation.seatCount}")
                            DetailRow(currentStrings.totalPrice, totalPriceLabel(reservation.totalPrice, currentStrings))
                            if (reservation.walletDeductedAmount > 0.0) {
                                DetailRow(currentStrings.walletCreditApplied, "− ${formatAmount(reservation.walletDeductedAmount, currentStrings)}")
                                DetailRow(currentStrings.remainingToPay, formatAmount(reservation.unpaidAmount, currentStrings))
                            }
                        }

                        if (target != null && target.customFields.isNotEmpty()) {
                            div(className = "flex flex-col gap-3 bg-base-200/50 p-6 rounded-xl") {
                                h2(className = "text-xs font-bold uppercase tracking-widest text-base-content/50") {
                                    +currentStrings.customFieldsHeading
                                }
                                CustomFieldsDisplay(target.customFields, reservation.customValues)
                            }
                        }

                        // Podmínky storna
                        div(className = "mt-2") {
                            CancellationPolicyBox()
                        }

                        // Přidání k účtu. Dole u storna, ne v hlavičce — je to doplňková
                        // akce k rezervaci, kterou už člověk má, ne hlavní cíl stránky.
                        if (canBeClaimed) {
                            div(className = "mt-auto pt-4 flex flex-col gap-1 items-start") {
                                button(className = "btn btn-primary btn-sm gap-2") {
                                    disabled(isClaiming)
                                    if (isClaiming) span(className = "loading loading-spinner loading-xs")
                                    else span(className = "icon-[heroicons--user-plus] size-4")
                                    onClick { onClaimReservation() }
                                    +currentStrings.claimReservation
                                }
                                p(className = "text-xs text-base-content/60") { +currentStrings.claimReservationHint }
                            }
                        }

                        // Tlačítko Zrušit (jen pokud to dává smysl)
                        if (uiState.canBeCancelled) {
                            div(className = "mt-auto pt-4") {
                                button(className = "btn btn-outline btn-error btn-sm gap-2") {
                                    onClick { onCancelReservation() }
                                    span(className = "icon-[heroicons--trash] size-4")
                                    +currentStrings.cancelReservation
                                }
                            }
                        }
                    }

                    // --- PRAVÁ ČÁST: PLATBA / INFO ---
                    div(className = "p-8 lg:p-12 flex flex-col items-center text-center justify-center") {

                        if (uiState.showPaymentInfo) {
                            // === ZOBRAZIT QR KÓD (Čeká se na platbu převodem) ===
                            h2(className = "text-lg font-bold mb-8 flex items-center gap-3 text-base-content") {
                                span(className = "icon-[heroicons--qr-code] size-6 text-primary")
                                +currentStrings.qrPayment
                            }

                            div(className = "relative group cursor-pointer tooltip tooltip-bottom") {
                                attribute("data-tip", currentStrings.shareOrDownload)
                                onClick { shareSvgAsPng(qrCodeSvg) }

                                div(className = "bg-white p-3 rounded-xl shadow-sm border border-base-300 mb-6 transition-transform group-hover:scale-105 duration-200") {
                                    div("w-48 h-48") {
                                        rawHtml(qrCodeSvg)
                                    }
                                }
                                // ... overlay ...
                            }

                            div(className = "w-full max-w-sm flex flex-col gap-4") {
                                CopyToClipboardButton(currentStrings.accountNumber, accountNumber)
                                CopyToClipboardButton(currentStrings.variableSymbol, reservation.variableSymbol ?: "---")
                            }

                            p(className = "text-xs text-base-content/50 mt-4") {
                                +currentStrings.paymentProcessingNote
                            }

                        } else if (uiState.showOnSiteInfo) {
                            // === PLATBA NA MÍSTĚ ===
                            div(className = "flex flex-col items-center gap-4 text-center") {
                                div(className = "rounded-full bg-info/10 p-6") {
                                    span(className = "icon-[heroicons--banknotes] size-16 text-info")
                                }
                                p(className = "text-xl font-semibold text-base-content") { +currentStrings.onSite }
                                p(className = "text-base-content/60") { +currentStrings.onSitePaymentInfo }
                            }

                        } else {
                            // === NEZOBRAZOVAT PLATBU (Zaplaceno nebo Zrušeno) ===
                            div(className = "opacity-50 flex flex-col items-center gap-4") {
                                span(className = "size-24 ${uiState.iconClass}")
                                p(className = "text-xl font-medium") {
                                    +settledPaymentMessage(reservation, currentStrings)
                                }
                            }
                        }
                    }
                }
            }

            // --- TERMÍNY KURZU ---
            if (hasLessons) {
                div(className = "p-8 lg:p-12 pt-6 border-t border-base-200 flex flex-col gap-3") {
                    h2(className = "text-xs font-bold uppercase tracking-widest text-base-content/50") {
                        +currentStrings.seriesLessonsHeading
                    }
                    lessonsSlot()
                }
            }

            // --- FOOTER ---
            div(className = "bg-base-200/50 p-6 flex justify-center border-t border-base-200") {
                button(className = "btn btn-primary w-full sm:w-auto px-12 font-bold text-lg shadow-lg") {
                    onClick { onBackToDashboard() }
                    +currentStrings.backToDashboard
                }
            }
        }
    }
}

// --- LOGIKA STAVŮ (Configuration) ---

/**
 * Hláška místo platebních údajů. Náhradník zatím nic neplatí — platební údaje
 * dostane až při posunu z pořadníku, takže „vše je uhrazeno“ by ho mátlo.
 */
internal fun settledPaymentMessage(reservation: Reservation, strings: AppStrings): String = when {
    reservation.status == Reservation.Status.CANCELLED -> strings.reservationCancelledMessage
    reservation.awaitsProviderConfirmation -> strings.reservationAwaitingProviderMessage
    reservation.isFree -> strings.reservationFreeMessage
    reservation.status == Reservation.Status.WAITLISTED -> strings.reservationWaitlistedMessage
    else -> strings.reservationPaidMessage
}

internal data class ReservationUiState(
    val title: String,
    val subtitle: String,
    val statusLabel: String,
    val headerBgClass: String, // Pozadí hlavičky
    val iconBgClass: String,   // Pozadí kolečka pod ikonou
    val iconClass: String,     // Samotná ikona (CSS třída)
    val textColorClass: String,// Barva textu v hlavičce
    val showPaymentInfo: Boolean,
    val showOnSiteInfo: Boolean = false,
    val canBeCancelled: Boolean
)

internal fun getReservationUiState(reservation: Reservation, reservationTarget: ReservationTarget?, strings: AppStrings): ReservationUiState {
    val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
    val canCancel = reservationTarget != null && now < reservationTarget.startDateTime

    // Hlídání, které chůva ještě nepotvrdila: rodič s ním nemá počítat a nemá platit,
    // platební údaje dostane mailem až po potvrzení. Platí i po „Nemůžu“ — to řeší centrum.
    val isActive = reservation.status == Reservation.Status.PENDING_PAYMENT ||
        reservation.status == Reservation.Status.CONFIRMED
    if (isActive && reservation.awaitsProviderConfirmation) {
        return ReservationUiState(
            title = strings.reservationAwaitingProviderTitle,
            subtitle = strings.reservationAwaitingProviderSubtitle,
            statusLabel = strings.awaitingProviderStatus,
            headerBgClass = "bg-info/10",
            iconBgClass = "bg-info/20 text-info",
            iconClass = "icon-[heroicons--clock] text-info",
            textColorClass = "text-info",
            showPaymentInfo = false,
            canBeCancelled = canCancel,
        )
    }

    // Za akci zdarma se nikde neplatí, takže tu nemá co dělat QR kód ani
    // "Nezaplaceno" — a to i u historických rezervací, které v DB zůstaly ve stavu
    // PENDING_PAYMENT (viz confirmFreeReservations v plugins/FreeReservationsBackfill.kt).
    // Pořadník a zrušené rezervace si dál řeší vlastní větve níž.
    val isFreeAndActive = reservation.isFree && (
        reservation.status == Reservation.Status.PENDING_PAYMENT ||
            reservation.status == Reservation.Status.CONFIRMED
        )
    if (isFreeAndActive) {
        return ReservationUiState(
            title = strings.reservationConfirmed,
            subtitle = strings.everythingIsOK,
            statusLabel = strings.free,
            headerBgClass = "bg-success/10",
            iconBgClass = "bg-success/20 text-success",
            iconClass = "icon-[heroicons--check-circle] text-success",
            textColorClass = "text-success",
            showPaymentInfo = false,
            canBeCancelled = canCancel,
        )
    }

    return when (reservation.status) {
        // 1. NOVÁ / ČEKÁ NA PLATBU
        Reservation.Status.PENDING_PAYMENT -> {
            val isOnSite = reservation.paymentType == PaymentType.ON_SITE
            ReservationUiState(
                title = strings.reservationCreated,
                subtitle = if (isOnSite) strings.onSite else strings.waitingForPayment,
                statusLabel = strings.unpaid,
                headerBgClass = if (isOnSite) "bg-info/10" else "bg-warning/10",
                iconBgClass = if (isOnSite) "bg-info/20 text-info" else "bg-warning/20 text-warning",
                iconClass = if (isOnSite) "icon-[heroicons--banknotes] text-info" else "icon-[heroicons--clock] text-warning",
                textColorClass = if (isOnSite) "text-info" else "text-warning",
                showPaymentInfo = !isOnSite,
                showOnSiteInfo = isOnSite,
                canBeCancelled = canCancel
            )
        }
        // 2. POTVRZENÁ / ZAPLACENÁ
        Reservation.Status.CONFIRMED -> ReservationUiState(
            title = strings.reservationConfirmed,
            subtitle = strings.everythingIsOK,
            statusLabel = strings.paid,
            headerBgClass = "bg-success/10", // Zelená
            iconBgClass = "bg-success/20 text-success",
            iconClass = "icon-[heroicons--check-circle] text-success",
            textColorClass = "text-success",
            showPaymentInfo = false, // Už neukazujeme QR kód (nebo ho můžeme ukázat jako "daňový doklad")
            canBeCancelled = canCancel
        )
        // 3. ZRUŠENÁ
        Reservation.Status.CANCELLED -> ReservationUiState(
            title = strings.reservationCancelled,
            subtitle = strings.reservationNotValid,
            statusLabel = strings.cancelled,
            headerBgClass = "bg-error/10", // Červená
            iconBgClass = "bg-error/20 text-error",
            iconClass = "icon-[heroicons--x-circle] text-error",
            textColorClass = "text-error",
            showPaymentInfo = false, // Skryjeme platbu
            canBeCancelled = false // Už nejde zrušit znovu
        )
        Reservation.Status.REJECTED -> ReservationUiState(
            title = strings.reservationRejected,
            subtitle = strings.reservationNotApproved,
            statusLabel = strings.rejected,
            headerBgClass = "bg-error/10", // Také červená, je to "chyba/konec"
            iconBgClass = "bg-error/20 text-error",
            iconClass = "icon-[heroicons--x-circle] text-error", // Ikona křížku/zákazu
            textColorClass = "text-error",
            showPaymentInfo = false, // Rozhodně neukazovat QR kód
            canBeCancelled = false
        )
        Reservation.Status.WAITLISTED -> ReservationUiState(
            title = strings.waitlistedStatus,
            subtitle = strings.substituteInfoNote,
            statusLabel = strings.waitlistedStatus,
            headerBgClass = "bg-secondary/10",
            iconBgClass = "bg-secondary/20 text-secondary",
            iconClass = "icon-[heroicons--clock] text-secondary",
            textColorClass = "text-secondary",
            showPaymentInfo = false,
            canBeCancelled = canCancel
        )
    }
}

// --- POMOCNÉ KOMPONENTY ---

@Composable
fun IComponent.DetailRow(label: String, value: String) {
    div(className = "flex justify-between text-sm") {
        span(className = "text-base-content/60") { +label }
        span(className = "font-medium text-base-content") { +value }
    }
}

@Composable
fun IComponent.CopyToClipboardButton(label: String, value: String) {
    val currentStrings by strings
    val copyFlash = rememberCopyFlash()

    div(className = "form-control w-full") {
        label(className = "label pb-1") {
            span(className = "label-text text-xs uppercase font-bold text-base-content/50") { +label }
        }
        div(className = "join w-full shadow-sm") {
            // Hodnota (Readonly input)
            text(type = InputType.Text, value = value, className = "input input-bordered join-item w-full bg-base-100 text-sm font-mono focus:outline-none") {
                readonly(true)
            }

            // Tlačítko Kopírovat
            button(className = "btn btn-neutral join-item") {
                onClick { copyFlash.copy(value) }

                if (copyFlash.isCopied) {
                    span(className = "icon-[heroicons--check] size-5 text-success")
                    span(className = "hidden sm:inline text-success") { +currentStrings.copied }
                } else {
                    span(className = "icon-[heroicons--document-duplicate] size-5")
                }
            }
        }
    }
}
