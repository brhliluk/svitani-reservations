package cz.svitaninymburk.projects.reservations.repository.lecturer

import cz.svitaninymburk.projects.reservations.repository.user.UsersTable
import cz.svitaninymburk.projects.reservations.util.dbQuery
import org.jetbrains.exposed.v1.core.*
import org.jetbrains.exposed.v1.datetime.timestamp
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insertIgnore
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import kotlin.time.Instant
import kotlin.uuid.Uuid

/** Ověřené lektorské adresy účtů. Jedna adresa může patřit i víc účtům (sdílená schránka). */
object LecturerEmailsTable : Table("lecturer_emails") {
    val userId = reference("user_id", UsersTable.id, onDelete = ReferenceOption.CASCADE)

    /** Normalizovaná adresa (viz `normalizeEmail`). */
    val email = varchar("email", 255).index()
    val linkedAt = timestamp("linked_at")

    override val primaryKey = PrimaryKey(userId, email)
}

object LecturerInviteTokensTable : Table("lecturer_invite_tokens") {
    val token = varchar("token", 255)

    /** Normalizovaná adresa, na kterou pozvánka odešla. */
    val email = varchar("email", 255).index()
    val createdAt = timestamp("created_at")
    val expiresAt = timestamp("expires_at")

    override val primaryKey = PrimaryKey(token)
}

class ExposedLecturerRepository : LecturerRepository {

    override suspend fun linkedEmails(userId: Uuid): Set<String> = dbQuery {
        LecturerEmailsTable.selectAll()
            .where { LecturerEmailsTable.userId eq userId }
            .map { it[LecturerEmailsTable.email] }
            .toSet()
    }

    /** `INSERT OR IGNORE` — dvě souběžná otevření odkazu nesmí shodit druhé na primárním klíči. */
    override suspend fun link(userId: Uuid, email: String, now: Instant): Boolean = dbQuery {
        LecturerEmailsTable.insertIgnore {
            it[this.userId] = userId
            it[this.email] = email
            it[this.linkedAt] = now
        }.insertedCount > 0
    }

    override suspend fun isLinkedToAnyUser(email: String): Boolean = dbQuery {
        LecturerEmailsTable.selectAll()
            .where { LecturerEmailsTable.email eq email }
            .limit(1)
            .any()
    }

    override suspend fun saveToken(token: LecturerInviteToken): Unit = dbQuery {
        LecturerInviteTokensTable.insert {
            it[this.token] = token.token
            it[this.email] = token.email
            it[this.createdAt] = token.createdAt
            it[this.expiresAt] = token.expiresAt
        }
    }

    override suspend fun findToken(token: String): LecturerInviteToken? = dbQuery {
        LecturerInviteTokensTable.selectAll()
            .where { LecturerInviteTokensTable.token eq token }
            .map { it.toInviteToken() }
            .singleOrNull()
    }

    override suspend fun findActiveToken(email: String, now: Instant): LecturerInviteToken? = dbQuery {
        LecturerInviteTokensTable.selectAll()
            .where { (LecturerInviteTokensTable.email eq email) and (LecturerInviteTokensTable.expiresAt greater now) }
            .orderBy(LecturerInviteTokensTable.createdAt, SortOrder.DESC)
            .limit(1)
            .map { it.toInviteToken() }
            .singleOrNull()
    }

    override suspend fun deleteExpiredTokens(email: String, now: Instant): Unit = dbQuery {
        LecturerInviteTokensTable.deleteWhere {
            (LecturerInviteTokensTable.email eq email) and (LecturerInviteTokensTable.expiresAt lessEq now)
        }
    }
}

private fun ResultRow.toInviteToken(): LecturerInviteToken = LecturerInviteToken(
    token = this[LecturerInviteTokensTable.token],
    email = this[LecturerInviteTokensTable.email],
    createdAt = this[LecturerInviteTokensTable.createdAt],
    expiresAt = this[LecturerInviteTokensTable.expiresAt],
)
