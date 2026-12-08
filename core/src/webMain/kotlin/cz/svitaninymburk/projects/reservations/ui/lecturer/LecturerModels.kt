package cz.svitaninymburk.projects.reservations.ui.lecturer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import arrow.core.Either
import cz.svitaninymburk.projects.reservations.RpcSerializersModules
import cz.svitaninymburk.projects.reservations.error.LecturerError
import cz.svitaninymburk.projects.reservations.error.localizedMessage
import cz.svitaninymburk.projects.reservations.lecturer.LecturerLinkResult
import cz.svitaninymburk.projects.reservations.service.LecturerServiceInterface
import cz.svitaninymburk.projects.reservations.ui.lecturer.usecase.LecturerMutations
import cz.svitaninymburk.projects.reservations.ui.lecturer.usecase.LecturerQueries
import cz.svitaninymburk.projects.reservations.ui.util.ScreenModel
import dev.kilua.core.IComponent
import dev.kilua.rpc.getService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

sealed interface LecturerLoadState<out T> {
    data object Loading : LecturerLoadState<Nothing>
    data class Loaded<T>(val data: T) : LecturerLoadState<T>
    /** [error] je null u výjimky (výpadek spojení) — tam se zobrazuje jen zpráva. */
    data class Failed(val message: String, val error: LecturerError? = null) : LecturerLoadState<Nothing>
}

/**
 * Načítá jednu věc z lektorského RPC — přehled, detail lekce nebo kurzu. Obrazovky
 * se liší jen tím, co načítají, proto jeden model s [loader].
 */
class LecturerLoadModel<T>(
    scope: CoroutineScope,
    private val loader: suspend () -> Either<LecturerError, T>,
) : ScreenModel(scope) {

    var state: LecturerLoadState<T> by mutableStateOf(LecturerLoadState.Loading); private set

    fun load() {
        state = LecturerLoadState.Loading
        scope.launch {
            try {
                loader()
                    .onRight { state = LecturerLoadState.Loaded(it) }
                    .onLeft { state = LecturerLoadState.Failed(it.localizedMessage(currentStrings), it) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state = LecturerLoadState.Failed(currentStrings.loadingError(e.message ?: "unknown"))
            }
        }
    }
}

/** Přehled „Moje lekce“ s přepínačem proběhlých. */
class LecturerEventsModel(scope: CoroutineScope, private val queries: LecturerQueries) : ScreenModel(scope) {
    var includePast by mutableStateOf(false); private set

    val list = LecturerLoadModel(scope) { queries.events(includePast) }

    fun load() = list.load()

    fun setIncludePast(value: Boolean) {
        if (value == includePast) return
        includePast = value
        list.load()
    }
}

sealed interface LecturerInviteState {
    data object Idle : LecturerInviteState
    data object Linking : LecturerInviteState
    data class Failed(val message: String) : LecturerInviteState
}

/**
 * Připojení lektorské adresy z odkazu v mailu. Spouští ho až tlačítko, ne otevření
 * adresy: člověk může být přihlášený jiným účtem (třeba partnerovým) a má vidět,
 * ke kterému účtu lekce přidává.
 */
class LecturerInviteModel(
    scope: CoroutineScope,
    private val token: String,
    private val mutations: LecturerMutations,
    private val onLinked: (LecturerLinkResult) -> Unit,
) : ScreenModel(scope) {

    var state: LecturerInviteState by mutableStateOf(LecturerInviteState.Idle); private set

    fun link() {
        if (state == LecturerInviteState.Linking) return
        state = LecturerInviteState.Linking
        scope.launch {
            try {
                mutations.linkEmail(token)
                    .onRight {
                        state = LecturerInviteState.Idle
                        onLinked(it)
                    }
                    .onLeft { state = LecturerInviteState.Failed(it.localizedMessage(currentStrings)) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state = LecturerInviteState.Failed(currentStrings.loadingError(e.message ?: "unknown"))
            }
        }
    }
}

fun IComponent.lecturerQueries() = LecturerQueries(getService<LecturerServiceInterface>(serializersModules = RpcSerializersModules))

fun IComponent.buildLecturerEventsModel(scope: CoroutineScope) = LecturerEventsModel(scope, lecturerQueries())

fun IComponent.buildLecturerInviteModel(
    scope: CoroutineScope,
    token: String,
    onLinked: (LecturerLinkResult) -> Unit,
) = LecturerInviteModel(scope, token, LecturerMutations(getService<LecturerServiceInterface>(serializersModules = RpcSerializersModules)), onLinked)
