package cz.svitaninymburk.projects.reservations.repository.lecturer

import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Instant
import kotlin.uuid.Uuid

class InMemoryLecturerRepository : LecturerRepository {
    private val links = ConcurrentHashMap.newKeySet<Pair<Uuid, String>>()
    private val tokens = ConcurrentHashMap<String, LecturerInviteToken>()

    override suspend fun linkedEmails(userId: Uuid): Set<String> =
        links.filter { it.first == userId }.map { it.second }.toSet()

    override suspend fun link(userId: Uuid, email: String, now: Instant): Boolean =
        links.add(userId to email)

    override suspend fun isLinkedToAnyUser(email: String): Boolean =
        links.any { it.second == email }

    override suspend fun saveToken(token: LecturerInviteToken) {
        tokens[token.token] = token
    }

    override suspend fun findToken(token: String): LecturerInviteToken? = tokens[token]

    override suspend fun findActiveToken(email: String, now: Instant): LecturerInviteToken? =
        tokens.values
            .filter { it.email == email && it.expiresAt > now }
            .maxByOrNull { it.createdAt }

    override suspend fun deleteExpiredTokens(email: String, now: Instant) {
        tokens.values.removeIf { it.email == email && it.expiresAt <= now }
    }
}
