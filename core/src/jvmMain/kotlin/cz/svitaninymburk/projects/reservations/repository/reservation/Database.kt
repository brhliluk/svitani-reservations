package cz.svitaninymburk.projects.reservations.repository.reservation

import org.jetbrains.exposed.v1.core.Op
import cz.svitaninymburk.projects.reservations.reservation.ReservationKind
import cz.svitaninymburk.projects.reservations.repository.event.INACTIVE_RESERVATION_STATUSES
import cz.svitaninymburk.projects.reservations.reservation.ProviderConfirmation
import cz.svitaninymburk.projects.reservations.reservation.Reservation
import cz.svitaninymburk.projects.reservations.reservation.Reference
import cz.svitaninymburk.projects.reservations.reservation.PaymentType
import cz.svitaninymburk.projects.reservations.event.CustomFieldValue
import cz.svitaninymburk.projects.reservations.repository.user.UsersTable
import cz.svitaninymburk.projects.reservations.util.dbQuery
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.v1.core.*
import org.jetbrains.exposed.v1.datetime.datetime
import org.jetbrains.exposed.v1.datetime.timestamp
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.select
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.update
import org.jetbrains.exposed.v1.json.json
import kotlinx.datetime.LocalDateTime
import kotlin.uuid.Uuid

enum class ReferenceDbDiscriminator { INSTANCE, SERIES, SLOT }

private fun ReservationKind.toDiscriminator(): ReferenceDbDiscriminator = when (this) {
    ReservationKind.INSTANCE -> ReferenceDbDiscriminator.INSTANCE
    ReservationKind.SERIES -> ReferenceDbDiscriminator.SERIES
    ReservationKind.SLOT -> ReferenceDbDiscriminator.SLOT
}

object ReservationsTable : Table("reservations") {
    val id = uuid("id").autoGenerate()

    val referenceId = uuid("reference_id")
    val referenceType = enumerationByName("reference_type", 20, ReferenceDbDiscriminator::class)

    val registeredUserId = optReference(
        name = "registered_user_id",
        refColumn = UsersTable.id,
        onDelete = ReferenceOption.CASCADE
    )
    val contactName = varchar("contact_name", 255)
    val contactEmail = varchar("contact_email", 255)
    val contactPhone = varchar("contact_phone", 50).nullable()

    val seatCount = integer("seat_count").default(1)
    val totalPrice = double("total_price")
    val paidAmount = double("paid_amount").default(0.0)

    val status = enumerationByName("status", 30, Reservation.Status::class)
    val createdAt = timestamp("created_at")

    val customValues = json<Map<String, CustomFieldValue>>("custom_values", Json)

    val paymentType = enumerationByName("payment_type", 30, PaymentType::class)
    val variableSymbol = varchar("variable_symbol", 50).nullable()
    val paymentPairingToken = varchar("payment_pairing_token", 255).nullable()
    val locale = varchar("locale", 10).default("cs")
    val walletId = uuid("wallet_id").nullable()
    val walletDeductedAmount = double("wallet_deducted_amount").default(0.0)
    val lessonShare = double("lesson_share").nullable()

    /** Rezervovaný úsek u rezervace časového úseku (hlídání); u akcí a kurzů prázdné. */
    val slotStart = datetime("slot_start").nullable()
    val slotEnd = datetime("slot_end").nullable()

    /**
     * Potvrzení poskytovatelem (hlídání), viz [ProviderConfirmation]. Prázdný stav =
     * potvrzení se nevyžaduje. [save] tyhle sloupce mění jen při vzniku — rozhodnutí
     * zapisuje úzký [ReservationRepository.resolveProviderConfirmation], aby ho starší
     * paměťová kopie (třeba ze spárování platby) nepřepsala zpátky na „čeká“.
     */
    val confirmationState = enumerationByName("confirmation_state", 20, ProviderConfirmation.State::class).nullable()
    val confirmationResolvedAt = timestamp("confirmation_resolved_at").nullable()
    val confirmationResolvedBy = varchar("confirmation_resolved_by", 255).nullable()
    val confirmationResolvedByAdmin = bool("confirmation_resolved_by_admin").nullable()

    override val primaryKey = PrimaryKey(id)
}

class ExposedReservationRepository : ReservationRepository {
    override suspend fun save(reservation: Reservation): Reservation = dbQuery {
        val updatedRows = ReservationsTable.update({ ReservationsTable.id eq reservation.id }) { row ->
            row[registeredUserId] = reservation.registeredUserId
            row[contactName] = reservation.contactName
            row[contactEmail] = reservation.contactEmail
            row[contactPhone] = reservation.contactPhone
            row[seatCount] = reservation.seatCount
            row[totalPrice] = reservation.totalPrice
            row[paidAmount] = reservation.paidAmount
            row[status] = reservation.status
            row[paymentType] = reservation.paymentType
            row[variableSymbol] = reservation.variableSymbol
            row[paymentPairingToken] = reservation.paymentPairingToken
            row[walletId] = reservation.walletId
            row[walletDeductedAmount] = reservation.walletDeductedAmount

            row[customValues] = reservation.customValues
        }

        if (updatedRows == 0) {
            ReservationsTable.insert { row ->
                row[id] = reservation.id

                when (val reference = reservation.reference) {
                    is Reference.Instance -> {
                        row[referenceId] = reservation.reference.id
                        row[referenceType] = ReferenceDbDiscriminator.INSTANCE
                    }
                    is Reference.Series -> {
                        row[referenceId] = reservation.reference.id
                        row[referenceType] = ReferenceDbDiscriminator.SERIES
                    }
                    is Reference.Slot -> {
                        row[referenceId] = reservation.reference.id
                        row[referenceType] = ReferenceDbDiscriminator.SLOT
                        row[slotStart] = reference.start
                        row[slotEnd] = reference.end
                    }
                }

                row[registeredUserId] = reservation.registeredUserId
                row[contactName] = reservation.contactName
                row[contactEmail] = reservation.contactEmail
                row[contactPhone] = reservation.contactPhone
                row[seatCount] = reservation.seatCount
                row[totalPrice] = reservation.totalPrice
                row[paidAmount] = reservation.paidAmount
                row[status] = reservation.status
                row[createdAt] = reservation.createdAt
                row[customValues] = reservation.customValues
                row[paymentType] = reservation.paymentType
                row[variableSymbol] = reservation.variableSymbol
                row[paymentPairingToken] = reservation.paymentPairingToken
                row[locale] = reservation.locale
                row[walletId] = reservation.walletId
                row[walletDeductedAmount] = reservation.walletDeductedAmount
                // Jen při vzniku: je to snímek a kopie rezervace poskládaná bez něj
                // by ho při save() přepsala na null.
                row[lessonShare] = reservation.lessonShare
                reservation.providerConfirmation?.let { confirmation ->
                    row[confirmationState] = confirmation.state
                    row[confirmationResolvedAt] = confirmation.resolvedAt
                    row[confirmationResolvedBy] = confirmation.resolvedBy
                    row[confirmationResolvedByAdmin] = confirmation.resolvedByAdmin
                }
            }
        }
        reservation
    }

    override suspend fun resolveProviderConfirmation(
        id: Uuid,
        resolution: ProviderConfirmation,
        allowedFrom: Set<ProviderConfirmation.State>,
    ): Boolean = dbQuery {
        ReservationsTable.update({
            (ReservationsTable.id eq id) and (ReservationsTable.confirmationState inList allowedFrom)
        }) { row ->
            row[confirmationState] = resolution.state
            row[confirmationResolvedAt] = resolution.resolvedAt
            row[confirmationResolvedBy] = resolution.resolvedBy
            row[confirmationResolvedByAdmin] = resolution.resolvedByAdmin
        } > 0
    }

    override suspend fun findById(id: Uuid): Reservation? = dbQuery {
        ReservationsTable.selectAll()
            .where { ReservationsTable.id eq id }
            .map { it.toReservation() }
            .singleOrNull()
    }

    override suspend fun findByIds(ids: Collection<Uuid>): List<Reservation> =
        if (ids.isEmpty()) emptyList()
        else dbQuery {
            ReservationsTable.selectAll()
                .where { ReservationsTable.id inList ids }
                .map { it.toReservation() }
        }

    override suspend fun findByReference(reference: Reference): List<Reservation> = dbQuery {
        val sameTarget = when (reference) {
            is Reference.Instance -> ReservationsTable.referenceType eq ReferenceDbDiscriminator.INSTANCE
            is Reference.Series -> ReservationsTable.referenceType eq ReferenceDbDiscriminator.SERIES
            // Úsek je jedna konkrétní rezervovaná doba, ne celá služba — stejně jako v InMemory.
            is Reference.Slot -> (ReservationsTable.referenceType eq ReferenceDbDiscriminator.SLOT) and
                (ReservationsTable.slotStart eq reference.start) and (ReservationsTable.slotEnd eq reference.end)
        }
        ReservationsTable.selectAll()
            .where { (ReservationsTable.referenceId eq reference.id) and sameTarget }
            .map { it.toReservation() }
    }

    override suspend fun findActiveSlotReservations(serviceId: Uuid, from: LocalDateTime, to: LocalDateTime): List<Reservation> = dbQuery {
        ReservationsTable.selectAll()
            .where {
                (ReservationsTable.referenceId eq serviceId) and
                    (ReservationsTable.referenceType eq ReferenceDbDiscriminator.SLOT) and
                    (ReservationsTable.status notInList INACTIVE_RESERVATION_STATUSES) and
                    (ReservationsTable.slotStart less to) and (ReservationsTable.slotEnd greater from)
            }
            .map { it.toReservation() }
    }

    override suspend fun findSlotReservationIds(serviceId: Uuid): List<Uuid> = dbQuery {
        ReservationsTable.select(ReservationsTable.id)
            .where {
                (ReservationsTable.referenceId eq serviceId) and
                    (ReservationsTable.referenceType eq ReferenceDbDiscriminator.SLOT)
            }
            .map { it[ReservationsTable.id] }
    }

    override suspend fun findActiveByReferenceIdsAndEmail(
        referenceIds: List<Uuid>,
        email: String,
    ): List<Reservation> = dbQuery {
        if (referenceIds.isEmpty()) return@dbQuery emptyList()
        ReservationsTable.selectAll()
            .where {
                (ReservationsTable.referenceId inList referenceIds) and
                    // TRIM stejně jako ve findUnclaimedByEmail — adresa se ukládá, jak ji člověk napsal.
                    (ReservationsTable.contactEmail.trim().lowerCase() eq email) and
                    (ReservationsTable.status inList ACTIVE_SIGNUP_STATUSES)
            }
            .map { it.toReservation() }
    }

    override suspend fun findUnclaimedByEmail(email: String): List<Reservation> = dbQuery {
        ReservationsTable.selectAll()
            .where {
                // TRIM i v SQL, ne jen v Kotlinu: adresy se ukládají tak, jak je člověk
                // napsal, a řádek s mezerou na kraji by jinak dotaz minul úplně —
                // filtr v paměti už ho nemá z čeho zachránit.
                (ReservationsTable.contactEmail.trim().lowerCase() eq email) and
                    ReservationsTable.registeredUserId.isNull() and
                    (ReservationsTable.status inList ACTIVE_SIGNUP_STATUSES)
            }
            .map { it.toReservation() }
    }

    override suspend fun findAwaitingPayment(vs: String): Reservation? = dbQuery {
        ReservationsTable.selectAll()
            .where {
                (ReservationsTable.variableSymbol eq vs) and (ReservationsTable.status eq Reservation.Status.PENDING_PAYMENT)
            }
            .map { it.toReservation() }
            .singleOrNull()
    }

    override suspend fun hasPendingReservations(): Boolean = dbQuery {
        !ReservationsTable.selectAll()
            .where { ReservationsTable.status eq Reservation.Status.PENDING_PAYMENT }
            .empty()
    }

    override suspend fun countSeats(id: Uuid): Int = dbQuery {
        val sumColumn = ReservationsTable.seatCount.sum()

        val result = ReservationsTable.select(sumColumn)
            .where {
                (ReservationsTable.referenceId eq id) and
                        (ReservationsTable.status notInList INACTIVE_RESERVATION_STATUSES)
            }
            .firstOrNull()

        result?.getOrNull(sumColumn) ?: 0
    }

    override suspend fun getAll(userId: Uuid): List<Reservation> = dbQuery {
        ReservationsTable.selectAll()
            .where { ReservationsTable.registeredUserId eq userId }
            .map { it.toReservation() }
    }

    override suspend fun findAll(): List<Reservation> = dbQuery {
        ReservationsTable.selectAll().map { it.toReservation() }
    }

    /** Filtr admin přehledu: hledání, stornované a typ rezervace. null = bez omezení. */
    private fun adminListFilter(searchQuery: String?, includeCancelled: Boolean, kind: ReservationKind?): Op<Boolean>? {
        val activeFilter = if (includeCancelled) null else
            (ReservationsTable.status neq Reservation.Status.CANCELLED) and
            (ReservationsTable.status neq Reservation.Status.REJECTED)
        val searchFilter = searchQuery?.takeIf { it.isNotBlank() }?.let { query ->
            val q = "%${query.lowercase()}%"
            (ReservationsTable.contactName.lowerCase() like q) or
                (ReservationsTable.contactEmail.lowerCase() like q) or
                (ReservationsTable.variableSymbol.lowerCase() like q)
        }
        val kindFilter = kind?.let { ReservationsTable.referenceType eq it.toDiscriminator() }
        return listOfNotNull(activeFilter, searchFilter, kindFilter).reduceOrNull { a, b -> a and b }
    }

    override suspend fun findAllPaged(searchQuery: String?, page: Int, pageSize: Int, includeCancelled: Boolean, kind: ReservationKind?): List<Reservation> = dbQuery {
        val query = ReservationsTable.selectAll()
        adminListFilter(searchQuery, includeCancelled, kind)?.let { filter -> query.where { filter } }
        query.orderBy(ReservationsTable.createdAt, SortOrder.DESC)
             .limit(pageSize)
             .offset(page.toLong() * pageSize)
             .map { it.toReservation() }
    }

    override suspend fun countAll(searchQuery: String?, includeCancelled: Boolean, kind: ReservationKind?): Long = dbQuery {
        val query = ReservationsTable.selectAll()
        adminListFilter(searchQuery, includeCancelled, kind)?.let { filter -> query.where { filter } }
        query.count()
    }

    override suspend fun existsByVariableSymbol(variableSymbol: String): Boolean = dbQuery {
        !ReservationsTable.selectAll()
            .where { ReservationsTable.variableSymbol eq variableSymbol }
            .empty()
    }

    override suspend fun updateStatus(id: Uuid, status: Reservation.Status): Boolean = dbQuery {
        ReservationsTable.update({ ReservationsTable.id eq id }) {
            it[ReservationsTable.status] = status
        } > 0
    }

    override suspend fun linkToUser(id: Uuid, userId: Uuid): Boolean = dbQuery {
        ReservationsTable.update({
            (ReservationsTable.id eq id) and ReservationsTable.registeredUserId.isNull()
        }) {
            it[registeredUserId] = userId
        } > 0
    }
}

fun ResultRow.toReservation(): Reservation {
    val refId = this[ReservationsTable.referenceId]
    val reference = when (this[ReservationsTable.referenceType]) {
        ReferenceDbDiscriminator.INSTANCE -> Reference.Instance(refId)
        ReferenceDbDiscriminator.SERIES -> Reference.Series(refId)
        ReferenceDbDiscriminator.SLOT -> Reference.Slot(
            id = refId,
            start = checkNotNull(this[ReservationsTable.slotStart]) { "Rezervace úseku bez začátku" },
            end = checkNotNull(this[ReservationsTable.slotEnd]) { "Rezervace úseku bez konce" },
        )
    }

    return Reservation(
        id = this[ReservationsTable.id],
        reference = reference,
        registeredUserId = this[ReservationsTable.registeredUserId],
        contactName = this[ReservationsTable.contactName],
        contactEmail = this[ReservationsTable.contactEmail],
        contactPhone = this[ReservationsTable.contactPhone],
        seatCount = this[ReservationsTable.seatCount],
        totalPrice = this[ReservationsTable.totalPrice],
        paidAmount = this[ReservationsTable.paidAmount],
        status = this[ReservationsTable.status],
        createdAt = this[ReservationsTable.createdAt],

        customValues = this[ReservationsTable.customValues],

        paymentType = this[ReservationsTable.paymentType],
        variableSymbol = this[ReservationsTable.variableSymbol],
        paymentPairingToken = this[ReservationsTable.paymentPairingToken],
        locale = this[ReservationsTable.locale],
        walletId = this[ReservationsTable.walletId],
        walletDeductedAmount = this[ReservationsTable.walletDeductedAmount],
        lessonShare = this[ReservationsTable.lessonShare],
        providerConfirmation = this[ReservationsTable.confirmationState]?.let { state ->
            ProviderConfirmation(
                state = state,
                resolvedAt = this[ReservationsTable.confirmationResolvedAt],
                resolvedBy = this[ReservationsTable.confirmationResolvedBy],
                resolvedByAdmin = this[ReservationsTable.confirmationResolvedByAdmin] ?: false,
            )
        },
    )
}