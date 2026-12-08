package cz.svitaninymburk.projects.reservations.ui.confirmation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cz.svitaninymburk.projects.reservations.RpcSerializersModules
import cz.svitaninymburk.projects.reservations.error.localizedMessage
import cz.svitaninymburk.projects.reservations.i18n.AppStrings
import cz.svitaninymburk.projects.reservations.reservation.ProviderConfirmation
import cz.svitaninymburk.projects.reservations.reservation.ProviderConfirmationView
import cz.svitaninymburk.projects.reservations.service.ReservationServiceInterface
import cz.svitaninymburk.projects.reservations.ui.util.ScreenModel
import dev.kilua.core.IComponent
import dev.kilua.rpc.getService
import kotlinx.coroutines.CoroutineScope

sealed interface ProviderConfirmationState {
    data object Loading : ProviderConfirmationState
    data class Loaded(val view: ProviderConfirmationView) : ProviderConfirmationState
    data class Failed(val message: String) : ProviderConfirmationState
}

/** Co stránka chůvy nabídne. Oddělené od UI, ať jde otestovat bez prohlížeče. */
data class ProviderConfirmationUi(
    /** Hláška nad tlačítky (jak to zatím je); null = ještě nikdo neodpověděl. */
    val message: String?,
    /** Zelená hláška (potvrzeno), jinak neutrální. */
    val isSuccess: Boolean,
    val canAccept: Boolean,
    val canDecline: Boolean,
)

/**
 * Potvrdit jde, dokud není potvrzeno — i po „Nemůžu“ (druhá chůva může, nebo si to
 * ta první rozmyslela). „Nemůžu“ jen, dokud nikdo neodpověděl. Stejná pravidla
 * hlídá server, tohle jen rozhoduje, co vykreslit.
 */
fun providerConfirmationUi(view: ProviderConfirmationView, strings: AppStrings): ProviderConfirmationUi {
    if (view.isCancelled) return ProviderConfirmationUi(strings.providerConfirmCancelled, isSuccess = false, canAccept = false, canDecline = false)
    val confirmation = view.confirmation
    val byYou = confirmation.resolvedBy?.equals(view.recipientEmail, ignoreCase = true) == true
    return when (confirmation.state) {
        ProviderConfirmation.State.PENDING -> ProviderConfirmationUi(null, isSuccess = false, canAccept = true, canDecline = true)
        ProviderConfirmation.State.CONFIRMED -> ProviderConfirmationUi(
            message = when {
                confirmation.resolvedByAdmin -> strings.providerConfirmAcceptedByAdmin
                byYou -> strings.providerConfirmAcceptedByYou
                else -> strings.providerConfirmAcceptedByOther(confirmation.resolvedBy.orEmpty())
            },
            isSuccess = true,
            canAccept = false,
            canDecline = false,
        )
        ProviderConfirmation.State.DECLINED -> ProviderConfirmationUi(
            message = if (byYou) strings.providerConfirmDeclinedByYou
            else strings.providerConfirmDeclinedByOther(confirmation.resolvedBy.orEmpty()),
            isSuccess = false,
            canAccept = true,
            canDecline = false,
        )
    }
}

class ProviderConfirmationModel(
    scope: CoroutineScope,
    private val token: String,
    private val service: ReservationServiceInterface,
) : ScreenModel(scope) {

    var state: ProviderConfirmationState by mutableStateOf(ProviderConfirmationState.Loading); private set
    var isSubmitting by mutableStateOf(false); private set
    /** Chůva klikla „Nemůžu“ a stránka se ptá, jestli opravdu. */
    var isAskingDecline by mutableStateOf(false); private set

    fun load() {
        run(
            errorMessage = { it.localizedMessage(currentStrings) },
            block = { service.getProviderConfirmation(token) },
            onSuccess = { state = ProviderConfirmationState.Loaded(it) },
            onError = { error ->
                state = ProviderConfirmationState.Failed(error.localizedMessage(currentStrings))
                true // chybu ukazuje obrazovka, toast by ji jen zdvojil
            },
        )
    }

    fun askDecline(asking: Boolean) {
        isAskingDecline = asking
    }

    fun respond(accept: Boolean) {
        if (isSubmitting) return
        run(
            loading = { isSubmitting = it },
            errorMessage = { it.localizedMessage(currentStrings) },
            block = { service.respondToProviderConfirmation(token, accept) },
            onSuccess = {
                isAskingDecline = false
                state = ProviderConfirmationState.Loaded(it)
            },
        )
    }
}

fun IComponent.buildProviderConfirmationModel(scope: CoroutineScope, token: String) =
    ProviderConfirmationModel(scope, token, getService<ReservationServiceInterface>(serializersModules = RpcSerializersModules))
