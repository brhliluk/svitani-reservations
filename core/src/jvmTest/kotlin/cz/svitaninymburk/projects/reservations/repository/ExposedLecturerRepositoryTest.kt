package cz.svitaninymburk.projects.reservations.repository

import cz.svitaninymburk.projects.reservations.event.EventDefinition
import cz.svitaninymburk.projects.reservations.event.EventInstance
import cz.svitaninymburk.projects.reservations.repository.event.EventDefinitionsTable
import cz.svitaninymburk.projects.reservations.repository.event.EventInstancesTable
import cz.svitaninymburk.projects.reservations.repository.event.EventOwnerEmailsTable
import cz.svitaninymburk.projects.reservations.repository.event.EventSeriesTable
import cz.svitaninymburk.projects.reservations.repository.event.ExposedEventDefinitionRepository
import cz.svitaninymburk.projects.reservations.repository.event.ExposedEventInstanceRepository
import cz.svitaninymburk.projects.reservations.repository.lecturer.ExposedLecturerRepository
import cz.svitaninymburk.projects.reservations.repository.lecturer.LecturerEmailsTable
import cz.svitaninymburk.projects.reservations.repository.lecturer.LecturerInviteToken
import cz.svitaninymburk.projects.reservations.repository.lecturer.LecturerInviteTokensTable
import cz.svitaninymburk.projects.reservations.repository.user.UsersTable
import cz.svitaninymburk.projects.reservations.user.User
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.uuid.Uuid

/**
 * Lektorské dotazy proti skutečné SQLite. In-memory varianty porovnávají v Kotlinu,
 * takže by prošly i SQL bez `LOWER`/`TRIM` — a adresy v `event_owner_emails` jsou
 * uložené tak, jak je admin napsal.
 */
class ExposedLecturerRepositoryTest {

    companion object {
        private val dbFile: File = File.createTempFile("lecturer-test", ".db").also { it.deleteOnExit() }

        val db: Database = Database.connect(url = "jdbc:sqlite:${dbFile.absolutePath}", driver = "org.sqlite.JDBC")

        init {
            transaction(db) {
                SchemaUtils.create(
                    UsersTable, EventDefinitionsTable, EventSeriesTable, EventInstancesTable, EventOwnerEmailsTable,
                    LecturerEmailsTable, LecturerInviteTokensTable,
                )
            }
        }
    }

    private val definitions = ExposedEventDefinitionRepository()
    private val instances = ExposedEventInstanceRepository()
    private val lecturers = ExposedLecturerRepository()
    private val now = Clock.System.now()

    private fun insertUser(): Uuid {
        val id = Uuid.random()
        transaction(db) {
            UsersTable.insert { row ->
                row[UsersTable.id] = id
                row[UsersTable.email] = "ucet-$id@test.cz"
                row[UsersTable.name] = "Jana"
                row[UsersTable.surname] = "Lektorka"
                row[UsersTable.role] = User.Role.USER
                row[UsersTable.passwordHash] = "x"
            }
        }
        return id
    }

    private suspend fun definition(ownerEmails: List<String>) = definitions.create(
        EventDefinition(
            id = Uuid.random(), title = "Cvičení", description = "", defaultPrice = 0.0, defaultCapacity = 5,
            defaultDuration = 1.hours, ownerEmails = ownerEmails,
        )
    )

    @Test
    fun findByOwnerEmailsMatchesStoredSpellingRegardlessOfCaseAndSpaces() = runBlocking {
        val unique = Uuid.random().toString().take(8)
        val stored = " Jana.$unique@Lektori.CZ"
        val def = definition(listOf(stored))
        val instance = instances.create(
            EventInstance(
                id = Uuid.random(), definitionId = def.id, title = "Akce", description = "",
                startDateTime = LocalDateTime(2026, 12, 1, 10, 0), endDateTime = LocalDateTime(2026, 12, 1, 11, 0),
                price = 0.0, capacity = 5, ownerEmails = listOf(stored),
            )
        )
        definition(listOf("nekdo-$unique@jiny.cz"))

        val wanted = setOf("jana.$unique@lektori.cz")

        assertEquals(listOf(def.id), definitions.findByOwnerEmails(wanted).map { it.id })
        assertEquals(listOf(instance.id), instances.findByOwnerEmails(wanted).map { it.id })
        assertEquals(emptyList(), definitions.findByOwnerEmails(emptySet()))
    }

    @Test
    fun linkIsIdempotentAndVisibleAcrossAccounts() = runBlocking {
        val user = insertUser()
        val email = "jana-${Uuid.random()}@lektori.cz"

        assertTrue(lecturers.link(user, email, now))
        assertFalse(lecturers.link(user, email, now), "druhé připojení nesmí spadnout na primárním klíči")
        assertEquals(setOf(email), lecturers.linkedEmails(user))
        assertTrue(lecturers.isLinkedToAnyUser(email))
        assertFalse(lecturers.isLinkedToAnyUser("nikdo-${Uuid.random()}@lektori.cz"))
    }

    @Test
    fun activeTokenLookupIgnoresExpiredAndCleanupRemovesThem() = runBlocking {
        val email = "jana-${Uuid.random()}@lektori.cz"
        val expired = LecturerInviteToken("t-old-$email", email, now - 40.days, now - 10.days)
        val active = LecturerInviteToken("t-new-$email", email, now - 1.days, now + 29.days)
        lecturers.saveToken(expired)
        lecturers.saveToken(active)

        // Porovnává se token, ne celý záznam — SQLite drží čas jen na milisekundy.
        assertEquals(active.token, lecturers.findActiveToken(email, now)?.token)
        lecturers.deleteExpiredTokens(email, now)
        assertNull(lecturers.findToken(expired.token))
        assertEquals(active.token, lecturers.findToken(active.token)?.token)
    }
}
