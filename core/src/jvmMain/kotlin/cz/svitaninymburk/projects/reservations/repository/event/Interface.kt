package cz.svitaninymburk.projects.reservations.repository.event

import cz.svitaninymburk.projects.reservations.event.EventDefinition
import cz.svitaninymburk.projects.reservations.event.EventInstance
import cz.svitaninymburk.projects.reservations.event.EventSeries
import kotlinx.datetime.LocalDateTime
import kotlin.uuid.Uuid


interface EventDefinitionRepository {
    suspend fun get(id: Uuid): EventDefinition?
    suspend fun getAll(definitionIds: List<Uuid>?): List<EventDefinition>
    suspend fun create(event: EventDefinition): EventDefinition
    suspend fun update(event: EventDefinition): EventDefinition
    suspend fun delete(id: Uuid): Boolean
    suspend fun findAllPaged(page: Int, pageSize: Int, excludeIds: Set<Uuid> = emptySet()): List<EventDefinition>
    suspend fun countAll(excludeIds: Set<Uuid> = emptySet()): Long

    /**
     * Záznamy, v jejichž vlastních `ownerEmails` je některá z [emails] (normalizované,
     * porovnává se bez ohledu na velikost písmen). Bez dědění z kurzu či definice —
     * to skládá volající.
     */
    suspend fun findByOwnerEmails(emails: Set<String>): List<EventDefinition>
}

interface EventInstanceRepository {
    suspend fun get(id: Uuid): EventInstance?
    suspend fun getAll(eventIds: List<Uuid>?): List<EventInstance>
    suspend fun getAllPublished(): List<EventInstance>

    suspend fun create(instance: EventInstance): EventInstance
    suspend fun update(instance: EventInstance): EventInstance
    suspend fun delete(id: Uuid): Boolean
    suspend fun deleteAllByDefinitionId(definitionId: Uuid)

    suspend fun findByDateRange(from: LocalDateTime, to: LocalDateTime): List<EventInstance>

    /**
     * Chronologický výpis zveřejněných nezrušených termínů, ASC podle `startDateTime`.
     *
     * `from`/`until` se porovnávají proti `endDateTime`, aby právě probíhající akce
     * ještě patřila mezi nadcházející.
     */
    suspend fun findScheduledPaged(from: LocalDateTime?, page: Int, pageSize: Int): List<EventInstance>
    suspend fun countScheduled(from: LocalDateTime? = null, until: LocalDateTime? = null): Long

    suspend fun incrementOccupiedSpots(instanceId: Uuid, amount: Int): Int?
    suspend fun decrementOccupiedSpots(instanceId: Uuid, amount: Int): Int?

    suspend fun attemptToReserveSpots(instanceId: Uuid, amount: Int): Boolean
    suspend fun attemptToReserveWaitlistSpot(instanceId: Uuid): Boolean
    suspend fun decrementOccupiedWaitlist(instanceId: Uuid, amount: Int): Int?
    suspend fun getAllByDefinitionIds(definitionIds: List<Uuid>): List<EventInstance>
    suspend fun findBySeriesPaged(seriesId: Uuid, page: Int, pageSize: Int): List<EventInstance>
    suspend fun findBySeries(seriesId: Uuid): List<EventInstance>
    suspend fun countBySeries(seriesId: Uuid): Long

    /** Počet lekcí kurzu bez zrušených — to, co uživatel vnímá jako „počet lekcí“. */
    suspend fun countActiveBySeries(seriesId: Uuid): Long
    suspend fun setCancelled(id: Uuid)

    /**
     * Záznamy, v jejichž vlastních `ownerEmails` je některá z [emails] (normalizované,
     * porovnává se bez ohledu na velikost písmen). Bez dědění z kurzu či definice —
     * to skládá volající.
     */
    suspend fun findByOwnerEmails(emails: Set<String>): List<EventInstance>
}

interface EventSeriesRepository {
    suspend fun get(id: Uuid): EventSeries?
    suspend fun getAll(seriesIds: List<Uuid>?): List<EventSeries>
    suspend fun getAllPublished(): List<EventSeries>

    suspend fun create(series: EventSeries): EventSeries
    suspend fun update(series: EventSeries): EventSeries
    suspend fun delete(id: Uuid): Boolean
    suspend fun attemptToReserveSpots(seriesId: Uuid, amount: Int): Boolean
    suspend fun attemptToReserveWaitlistSpot(seriesId: Uuid): Boolean
    suspend fun decrementOccupiedWaitlist(seriesId: Uuid, amount: Int): Int?
    suspend fun incrementOccupiedSpots(seriesId: Uuid, amount: Int): Int?
    suspend fun decrementOccupiedSpots(seriesId: Uuid, amount: Int): Int?
    suspend fun getAllByDefinitionIds(definitionIds: List<Uuid>): List<EventSeries>
    suspend fun setCancelled(id: Uuid)

    /**
     * Záznamy, v jejichž vlastních `ownerEmails` je některá z [emails] (normalizované,
     * porovnává se bez ohledu na velikost písmen). Bez dědění z kurzu či definice —
     * to skládá volající.
     */
    suspend fun findByOwnerEmails(emails: Set<String>): List<EventSeries>
}
