package cz.svitaninymburk.projects.reservations.repository.confirmation

import kotlin.time.Instant
import kotlin.uuid.Uuid

/**
 * Odkaz z mailu, kterým poskytovatel (chůva) potvrdí nebo odmítne rezervaci. Každá
 * adresa dostane vlastní, ať je z rozhodnutí poznat, kdo to byl. Platí, dokud rezervace
 * čeká; pak už stránka jen ukazuje, jak to dopadlo.
 */
data class ProviderConfirmationToken(
    val token: String,
    val reservationId: Uuid,
    val email: String,
    val createdAt: Instant,
)

interface ProviderConfirmationTokenRepository {
    suspend fun saveAll(tokens: List<ProviderConfirmationToken>)
    suspend fun findByToken(token: String): ProviderConfirmationToken?
}
