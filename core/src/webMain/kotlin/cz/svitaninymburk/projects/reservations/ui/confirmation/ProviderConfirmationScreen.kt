package cz.svitaninymburk.projects.reservations.ui.confirmation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import cz.svitaninymburk.projects.reservations.i18n.strings
import cz.svitaninymburk.projects.reservations.reservation.ProviderConfirmationView
import cz.svitaninymburk.projects.reservations.ui.reservation.CustomFieldsDisplay
import cz.svitaninymburk.projects.reservations.ui.util.Toast
import cz.svitaninymburk.projects.reservations.ui.util.ToastType
import cz.svitaninymburk.projects.reservations.ui.util.formatAmount
import cz.svitaninymburk.projects.reservations.util.PhoneNumber
import dev.kilua.core.IComponent
import dev.kilua.html.a
import dev.kilua.html.button
import dev.kilua.html.div
import dev.kilua.html.h2
import dev.kilua.html.p
import dev.kilua.html.span

/**
 * Cíl odkazu z mailu chůvě. Otevření jen načte podrobnosti; rozhoduje až tlačítko —
 * poštovní klienti odkazy kvůli kontrole bezpečnosti sami načítají, a kdyby potvrzovalo
 * už otevření, rodič by dostal potvrzení, i když chůva mail vůbec nečetla.
 */
@Composable
fun IComponent.ProviderConfirmationScreen(token: String) {
    val scope = rememberCoroutineScope()
    val currentStrings by strings
    val model = remember(token) { buildProviderConfirmationModel(scope, token) }

    LaunchedEffect(token) { model.load() }

    Toast(
        message = model.toast?.message,
        type = model.toast?.type ?: ToastType.Error,
        onDismiss = { model.dismissToast() },
    )

    div(className = "min-h-screen bg-base-200 flex items-start sm:items-center justify-center px-4 py-8") {
        div(className = "card w-full max-w-md shadow-2xl bg-base-100") {
            div(className = "card-body gap-4") {
                h2(className = "card-title") { +currentStrings.providerConfirmTitle }

                when (val state = model.state) {
                    is ProviderConfirmationState.Loading -> {
                        span(className = "loading loading-spinner loading-lg my-4 self-center")
                        p(className = "text-base-content/60 text-center") { +currentStrings.providerConfirmLoading }
                    }
                    is ProviderConfirmationState.Failed -> {
                        div(className = "alert alert-error") { +state.message }
                    }
                    is ProviderConfirmationState.Loaded -> ConfirmationDetail(state.view, model)
                }
            }
        }
    }
}

@Composable
private fun IComponent.ConfirmationDetail(view: ProviderConfirmationView, model: ProviderConfirmationModel) {
    val currentStrings by strings
    val ui = providerConfirmationUi(view, currentStrings)

    div(className = "flex flex-col gap-1") {
        p(className = "font-semibold text-lg") { +view.title }
        p(className = "text-base-content/80") { +currentStrings.slotInterval(view.start, view.end) }
        p { +currentStrings.providerConfirmSeats(view.seatCount) }
    }

    div(className = "flex flex-col gap-1") {
        p(className = "text-sm font-semibold text-base-content/60") { +currentStrings.providerConfirmParent }
        p(className = "font-medium") { +view.contactName }
        a(href = "mailto:${view.contactEmail}", className = "link link-hover break-all") { +view.contactEmail }
        view.contactPhone?.let { phone ->
            a(href = "tel:$phone", className = "link link-hover") { +PhoneNumber.format(phone) }
        }
    }

    CustomFieldsDisplay(view.customFields, view.customValues)

    div(className = "rounded-lg bg-base-200 px-4 py-3 flex items-center gap-2") {
        span(className = "icon-[heroicons--banknotes] size-5 text-base-content/60 shrink-0")
        span { +currentStrings.providerConfirmPayment(view.paymentState, formatAmount(view.unpaidAmount, currentStrings), view.confirmation.state) }
    }

    ui.message?.let { message ->
        div(className = if (ui.isSuccess) "alert alert-success" else "alert") {
            attribute("role", "status")
            span(className = if (ui.isSuccess) "icon-[heroicons--check-circle] size-6" else "icon-[heroicons--information-circle] size-6")
            span { +message }
        }
    }

    if (!ui.canAccept && !ui.canDecline) return

    if (model.isAskingDecline) {
        p(className = "font-medium") { +currentStrings.providerConfirmDeclineQuestion }
        div(className = "flex flex-col sm:flex-row gap-2") {
            button(className = "btn btn-error flex-1") {
                disabled(model.isSubmitting)
                onClick { model.respond(accept = false) }
                if (model.isSubmitting) span(className = "loading loading-spinner loading-sm")
                +currentStrings.providerConfirmDeclineYes
            }
            button(className = "btn btn-ghost flex-1") {
                disabled(model.isSubmitting)
                onClick { model.askDecline(false) }
                +currentStrings.providerConfirmBack
            }
        }
        return
    }

    if (ui.message == null) p(className = "font-medium") { +currentStrings.providerConfirmQuestion }
    div(className = "flex flex-col sm:flex-row gap-2") {
        if (ui.canAccept) {
            button(className = "btn btn-primary btn-lg flex-1 gap-2") {
                disabled(model.isSubmitting)
                onClick { model.respond(accept = true) }
                if (model.isSubmitting) span(className = "loading loading-spinner loading-sm")
                else span(className = "icon-[heroicons--check] size-5")
                +currentStrings.providerConfirmAccept
            }
        }
        if (ui.canDecline) {
            button(className = "btn btn-outline btn-lg flex-1") {
                disabled(model.isSubmitting)
                onClick { model.askDecline(true) }
                +currentStrings.providerConfirmDecline
            }
        }
    }
}
