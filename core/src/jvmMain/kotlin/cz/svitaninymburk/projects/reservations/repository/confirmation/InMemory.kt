package cz.svitaninymburk.projects.reservations.repository.confirmation

import java.util.concurrent.ConcurrentHashMap

class InMemoryProviderConfirmationTokenRepository : ProviderConfirmationTokenRepository {
    private val tokens = ConcurrentHashMap<String, ProviderConfirmationToken>()

    override suspend fun saveAll(tokens: List<ProviderConfirmationToken>) {
        tokens.forEach { this.tokens[it.token] = it }
    }

    override suspend fun findByToken(token: String): ProviderConfirmationToken? = tokens[token]

    /** Pro testy: odkazy, které odešly k rezervaci. */
    fun forReservation(reservationId: kotlin.uuid.Uuid): List<ProviderConfirmationToken> =
        tokens.values.filter { it.reservationId == reservationId }
}
