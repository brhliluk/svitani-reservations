package cz.svitaninymburk.projects.reservations.repository.confirmation

import cz.svitaninymburk.projects.reservations.util.dbQuery
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.datetime.timestamp
import org.jetbrains.exposed.v1.jdbc.batchInsert
import org.jetbrains.exposed.v1.jdbc.selectAll

object ProviderConfirmationTokensTable : Table("provider_confirmation_tokens") {
    val token = varchar("token", 255)
    /** Bez cizího klíče, stejně jako audit: rezervace se nemažou a SQLite je stejně nevynucuje. */
    val reservationId = uuid("reservation_id").index()
    val email = varchar("email", 255)
    val createdAt = timestamp("created_at")

    override val primaryKey = PrimaryKey(token)
}

class ExposedProviderConfirmationTokenRepository : ProviderConfirmationTokenRepository {
    override suspend fun saveAll(tokens: List<ProviderConfirmationToken>): Unit = dbQuery {
        ProviderConfirmationTokensTable.batchInsert(tokens) { token ->
            this[ProviderConfirmationTokensTable.token] = token.token
            this[ProviderConfirmationTokensTable.reservationId] = token.reservationId
            this[ProviderConfirmationTokensTable.email] = token.email
            this[ProviderConfirmationTokensTable.createdAt] = token.createdAt
        }
    }

    override suspend fun findByToken(token: String): ProviderConfirmationToken? = dbQuery {
        ProviderConfirmationTokensTable.selectAll()
            .where { ProviderConfirmationTokensTable.token eq token }
            .map { it.toToken() }
            .singleOrNull()
    }
}

private fun ResultRow.toToken() = ProviderConfirmationToken(
    token = this[ProviderConfirmationTokensTable.token],
    reservationId = this[ProviderConfirmationTokensTable.reservationId],
    email = this[ProviderConfirmationTokensTable.email],
    createdAt = this[ProviderConfirmationTokensTable.createdAt],
)
