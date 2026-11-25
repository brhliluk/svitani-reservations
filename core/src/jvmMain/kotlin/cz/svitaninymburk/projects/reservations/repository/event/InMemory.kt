package cz.svitaninymburk.projects.reservations.repository.event

import arrow.core.getOrNone
import cz.svitaninymburk.projects.reservations.event.EventDefinition
import cz.svitaninymburk.projects.reservations.event.EventInstance
import cz.svitaninymburk.projects.reservations.event.EventSeries
import cz.svitaninymburk.projects.reservations.event.normalizeEmail
import kotlinx.datetime.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import kotlin.uuid.Uuid


class InMemoryEventDefinitionRepository : EventDefinitionRepository {
    private val events = ConcurrentHashMap<Uuid, EventDefinition>()

    override suspend fun findByOwnerEmails(emails: Set<String>): List<EventDefinition> =
        events.values.filter { item -> item.ownerEmails.any { normalizeEmail(it) in emails } }

    override suspend fun get(id: Uuid): EventDefinition? = events[id]
    override suspend fun getAll(definitionIds: List<Uuid>?): List<EventDefinition> {
        return if (definitionIds == null) events.values.toList()
        else events.filterKeys { it in definitionIds }.values.toList()
    }

    override suspend fun findAllPaged(page: Int, pageSize: Int, excludeIds: Set<Uuid>): List<EventDefinition> =
        events.values.asSequence()
                     .filter { it.id !in excludeIds }
                     .sortedBy { it.title }
                     .drop(page * pageSize)
                     .take(pageSize)
                     .toList()

    override suspend fun countAll(excludeIds: Set<Uuid>): Long =
        events.values.count { it.id !in excludeIds }.toLong()

    override suspend fun create(event: EventDefinition): EventDefinition {
        val id = event.id
        val newEvent = event.copy(id = id)
        events[id] = newEvent
        return newEvent
    }

    override suspend fun update(event: EventDefinition): EventDefinition {
        events[event.id] = event
        return event
    }

    override suspend fun delete(id: Uuid): Boolean {
        if (events.containsKey(id)) {
            events.remove(id)
            return true
        }
        else return false
    }
}

class InMemoryEventInstanceRepository : EventInstanceRepository {

    private val instances = ConcurrentHashMap<Uuid, EventInstance>()

    override suspend fun findByOwnerEmails(emails: Set<String>): List<EventInstance> =
        instances.values.filter { item -> item.ownerEmails.any { normalizeEmail(it) in emails } }

    override suspend fun get(id: Uuid): EventInstance? {
        return instances[id]
    }

    override suspend fun getAll(eventIds: List<Uuid>?): List<EventInstance> {
        return if (eventIds == null) instances.values.toList()
        else instances.filterKeys { it in eventIds }.values.toList()
    }

    override suspend fun getAllPublished(): List<EventInstance> =
        instances.values.filter { it.isPublished }.toList()

    override suspend fun getAllByDefinitionIds(definitionIds: List<Uuid>): List<EventInstance> =
        instances.values.filter { it.definitionId in definitionIds }.toList()

    override suspend fun findBySeriesPaged(seriesId: Uuid, page: Int, pageSize: Int): List<EventInstance> =
        instances.values
            .filter { it.seriesId == seriesId }
            .sortedBy { it.startDateTime }
            .drop(page * pageSize)
            .take(pageSize)

    override suspend fun findBySeries(seriesId: Uuid): List<EventInstance> =
        instances.values
            .filter { it.seriesId == seriesId }
            .sortedBy { it.startDateTime }

    override suspend fun countBySeries(seriesId: Uuid): Long =
        instances.values.count { it.seriesId == seriesId }.toLong()

    override suspend fun countActiveBySeries(seriesId: Uuid): Long =
        instances.values.count { it.seriesId == seriesId && !it.isCancelled }.toLong()

    override suspend fun create(instance: EventInstance): EventInstance {
        val id = instance.id
        val newInstance = instance.copy(id = instance.id)
        instances[id] = newInstance
        return newInstance
    }

    /** Čítače obsazenosti nechává uložené — viz [ExposedEventInstanceRepository.update]. */
    override suspend fun update(instance: EventInstance): EventInstance =
        instances.compute(instance.id) { _, current ->
            current?.let { instance.copy(occupiedSpots = it.occupiedSpots, occupiedWaitlist = it.occupiedWaitlist) }
                ?: instance
        }!!

    override suspend fun delete(id: Uuid): Boolean {
        if (instances.containsKey(id)) {
            instances.remove(id)
            return true
        }
        return false
    }

    override suspend fun deleteAllByDefinitionId(definitionId: Uuid) {
        instances.values.removeAll { it.definitionId == definitionId }
    }


    override suspend fun findByDateRange(from: LocalDateTime, to: LocalDateTime): List<EventInstance> {
        return instances.values.filter { instance -> instance.startDateTime in from..to }.toList()
    }

    private fun scheduled(from: LocalDateTime?, until: LocalDateTime?): List<EventInstance> =
        instances.values
            .filter { it.isPublished && !it.isCancelled }
            .filter { from == null || it.endDateTime >= from }
            .filter { until == null || it.endDateTime < until }
            .sortedBy { it.startDateTime }

    override suspend fun findScheduledPaged(from: LocalDateTime?, page: Int, pageSize: Int): List<EventInstance> =
        scheduled(from, null).drop(page * pageSize).take(pageSize)

    override suspend fun countScheduled(from: LocalDateTime?, until: LocalDateTime?): Long =
        scheduled(from, until).size.toLong()

    override suspend fun incrementOccupiedSpots(instanceId: Uuid, amount: Int): Int? {
        return instances.computeIfPresent(instanceId) { _, currentInstance ->
            currentInstance.copy(occupiedSpots = currentInstance.occupiedSpots + amount)
        }?.occupiedSpots
    }

    override suspend fun decrementOccupiedSpots(instanceId: Uuid, amount: Int): Int? {
        return instances.computeIfPresent(instanceId) { _, currentInstance ->
            currentInstance.copy(occupiedSpots = currentInstance.occupiedSpots - amount)
        }?.occupiedSpots
    }

    override suspend fun attemptToReserveSpots(instanceId: Uuid, amount: Int): Boolean {
        var reservationSuccess = false

        instances.computeIfPresent(instanceId) { _, currentInstance ->
            if (currentInstance.occupiedSpots + amount <= currentInstance.capacity) {
                reservationSuccess = true
                currentInstance.copy(occupiedSpots = currentInstance.occupiedSpots + amount)
            } else {
                reservationSuccess = false
                currentInstance
            }
        }

        return reservationSuccess
    }

    override suspend fun setCancelled(id: Uuid) {
        instances.computeIfPresent(id) { _, instance -> instance.copy(isCancelled = true) }
    }

    override suspend fun attemptToReserveWaitlistSpot(instanceId: Uuid): Boolean {
        var success = false
        instances.computeIfPresent(instanceId) { _, current ->
            if (current.occupiedWaitlist + 1 <= current.waitlistCapacity) {
                success = true
                current.copy(occupiedWaitlist = current.occupiedWaitlist + 1)
            } else {
                success = false
                current
            }
        }
        return success
    }

    override suspend fun decrementOccupiedWaitlist(instanceId: Uuid, amount: Int): Int? =
        instances.computeIfPresent(instanceId) { _, current ->
            current.copy(occupiedWaitlist = current.occupiedWaitlist - amount)
        }?.occupiedWaitlist
}

class InMemoryEventSeriesRepository : EventSeriesRepository {
    private val instances = ConcurrentHashMap<Uuid, EventSeries>()

    override suspend fun findByOwnerEmails(emails: Set<String>): List<EventSeries> =
        instances.values.filter { item -> item.ownerEmails.any { normalizeEmail(it) in emails } }

    override suspend fun get(id: Uuid): EventSeries? = instances[id]
    override suspend fun getAll(seriesIds: List<Uuid>?): List<EventSeries> {
        return if (seriesIds == null) instances.values.toList()
        else instances.filterKeys { it in seriesIds }.values.toList()
    }

    override suspend fun getAllPublished(): List<EventSeries> =
        instances.values.filter { it.isPublished }.toList()

    override suspend fun getAllByDefinitionIds(definitionIds: List<Uuid>): List<EventSeries> =
        instances.values.filter { it.definitionId in definitionIds }.toList()

    override suspend fun create(series: EventSeries): EventSeries {
        val id = series.id
        val newSeries = series.copy(id = id)
        instances[id] = newSeries
        return newSeries
    }

    /**
     * Čítače obsazenosti, zrušení i šablonu nechává uložené — stejně jako
     * [ExposedEventSeriesRepository.update]; zrušení jde jen přes [setCancelled].
     */
    override suspend fun update(series: EventSeries): EventSeries =
        instances.compute(series.id) { _, current ->
            current?.let {
                series.copy(
                    occupiedSpots = it.occupiedSpots,
                    occupiedWaitlist = it.occupiedWaitlist,
                    isCancelled = it.isCancelled,
                    definitionId = it.definitionId,
                )
            } ?: series
        }!!

    override suspend fun delete(id: Uuid): Boolean {
        if (instances.containsKey(id)) {
            instances.remove(id)
            return true
        }
        return false
    }

    override suspend fun attemptToReserveSpots(seriesId: Uuid, amount: Int): Boolean {
        var reservationSuccess = false

        instances.computeIfPresent(seriesId) { _, currentInstance ->
            if (currentInstance.occupiedSpots + amount <= currentInstance.capacity) {
                reservationSuccess = true
                currentInstance.copy(occupiedSpots = currentInstance.occupiedSpots + amount)
            } else {
                reservationSuccess = false
                currentInstance
            }
        }

        return reservationSuccess
    }

    override suspend fun incrementOccupiedSpots(seriesId: Uuid, amount: Int): Int? {
        return instances.computeIfPresent(seriesId) { _, currentInstance ->
            currentInstance.copy(occupiedSpots = currentInstance.occupiedSpots + amount)
        }?.occupiedSpots
    }

    override suspend fun decrementOccupiedSpots(seriesId: Uuid, amount: Int): Int? {
        return instances.computeIfPresent(seriesId) { _, currentInstance ->
            currentInstance.copy(occupiedSpots = currentInstance.occupiedSpots - amount)
        }?.occupiedSpots
    }

    override suspend fun setCancelled(id: Uuid) {
        instances.computeIfPresent(id) { _, series -> series.copy(isCancelled = true) }
    }

    override suspend fun attemptToReserveWaitlistSpot(seriesId: Uuid): Boolean {
        var success = false
        instances.computeIfPresent(seriesId) { _, current ->
            if (current.occupiedWaitlist + 1 <= current.waitlistCapacity) {
                success = true
                current.copy(occupiedWaitlist = current.occupiedWaitlist + 1)
            } else {
                success = false
                current
            }
        }
        return success
    }

    override suspend fun decrementOccupiedWaitlist(seriesId: Uuid, amount: Int): Int? =
        instances.computeIfPresent(seriesId) { _, current ->
            current.copy(occupiedWaitlist = current.occupiedWaitlist - amount)
        }?.occupiedWaitlist
}