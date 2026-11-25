package cz.svitaninymburk.projects.reservations.repository.lecturer

import kotlin.time.Instant
import kotlin.uuid.Uuid

/**
 * Pozvánka z mailu lektorovi. Vázaná na adresu, ne na lekci — prokazuje jen to,
 * že ten, kdo odkaz otevřel, čte schránku [email]. K jakým akcím pak lektor vidí,
 * určují vždy aktuální `ownerEmails`.
 *
 * Jde použít opakovaně (i z druhého účtu téhož lektora), dokud nevyprší.
 */
data class LecturerInviteToken(
    val token: String,
    /** Normalizovaná adresa (viz `normalizeEmail`). */
    val email: String,
    val createdAt: Instant,
    val expiresAt: Instant,
)

interface LecturerRepository {
    /** Ověřené lektorské adresy účtu, normalizované. */
    suspend fun linkedEmails(userId: Uuid): Set<String>

    /** Připojí adresu k účtu. Vrací false, když už připojená byla. */
    suspend fun link(userId: Uuid, email: String, now: Instant): Boolean

    /** Má adresu připojenou už nějaký účet? Pak odkazy v mailech pozvánku nenesou. */
    suspend fun isLinkedToAnyUser(email: String): Boolean

    suspend fun saveToken(token: LecturerInviteToken)
    suspend fun findToken(token: String): LecturerInviteToken?

    /** Nejnovější dosud platná pozvánka pro adresu — další mail ji jen připomene. */
    suspend fun findActiveToken(email: String, now: Instant): LecturerInviteToken?

    /** Úklid prošlých pozvánek adresy, ať v tabulce nehnijí. */
    suspend fun deleteExpiredTokens(email: String, now: Instant)
}
