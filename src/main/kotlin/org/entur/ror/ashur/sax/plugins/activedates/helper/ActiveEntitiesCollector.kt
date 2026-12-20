package org.entur.ror.ashur.sax.plugins.activedates.helper

import org.entur.netex.tools.lib.extensions.putOrAddToSet
import org.entur.netex.tools.lib.model.NetexTypes

class ActiveEntitiesCollector {
    private val entities = mutableMapOf<String, MutableSet<String>>()

    /**
     * OperatingDays kept because they bound a kept OperatingPeriod. Held apart from the
     * OperatingDays in [entities] because bounding a period says nothing about whether anything
     * runs on that day, and the day may lie outside the window. A day that is also a running date
     * is in both sets. They are merged back in by [toMap], since they still have to be written out
     * for the period's bounds to resolve.
     */
    private val operatingPeriodBounds = mutableSetOf<String>()

    init {
        // Initialize all entity types with empty sets
        entities[NetexTypes.DATED_SERVICE_JOURNEY] = mutableSetOf()
        entities[NetexTypes.SERVICE_JOURNEY] = mutableSetOf()
        entities[NetexTypes.DAY_TYPE_ASSIGNMENT] = mutableSetOf()
        entities[NetexTypes.OPERATING_PERIOD] = mutableSetOf()
        entities[NetexTypes.OPERATING_DAY] = mutableSetOf()
        entities[NetexTypes.DEAD_RUN] = mutableSetOf()
    }

    fun addDatedServiceJourney(id: String) = add(NetexTypes.DATED_SERVICE_JOURNEY, id)
    fun addServiceJourney(id: String) = add(NetexTypes.SERVICE_JOURNEY, id)
    fun addDayTypeAssignment(id: String) = add(NetexTypes.DAY_TYPE_ASSIGNMENT, id)
    fun addOperatingPeriod(id: String) = add(NetexTypes.OPERATING_PERIOD, id)
    fun addOperatingDay(id: String) = add(NetexTypes.OPERATING_DAY, id)
    fun addOperatingPeriodBound(id: String) { operatingPeriodBounds.add(id) }
    fun addDeadRun(id: String) = add(NetexTypes.DEAD_RUN, id)

    private fun add(type: String, id: String) = entities.putOrAddToSet(type, id)

    fun serviceJourneys(): Set<String> = entities[NetexTypes.SERVICE_JOURNEY] ?: mutableSetOf()

    /** The OperatingDays something runs on in the window. Bounding a period is not on its own a reason to be here. */
    fun operatingDays(): Set<String> = entities[NetexTypes.OPERATING_DAY] ?: mutableSetOf()
    fun deadRuns(): Set<String> = entities[NetexTypes.DEAD_RUN] ?: mutableSetOf()

    // Additional getters for consistency
    fun datedServiceJourneys(): Set<String> = entities[NetexTypes.DATED_SERVICE_JOURNEY] ?: mutableSetOf()
    fun dayTypeAssignments(): Set<String> = entities[NetexTypes.DAY_TYPE_ASSIGNMENT] ?: mutableSetOf()
    fun operatingPeriods(): Set<String> = entities[NetexTypes.OPERATING_PERIOD] ?: mutableSetOf()

    /** The entities to keep, the OperatingDays bounding a kept OperatingPeriod among them. */
    fun toMap(): Map<String, Set<String>> =
        entities + (NetexTypes.OPERATING_DAY to (operatingDays() + operatingPeriodBounds))
}