package org.entur.ror.ashur.sax.plugins.activedates

import org.entur.ror.ashur.sax.plugins.activedates.data.DayTypeData
import org.entur.ror.ashur.sax.plugins.activedates.data.OperatingPeriodData
import org.entur.ror.ashur.sax.plugins.activedates.data.VehicleJourneyData
import org.entur.ror.ashur.sax.plugins.activedates.model.Period
import java.time.LocalDate

class ActiveDatesRepository(
    val dayTypes: MutableMap<String, DayTypeData> = mutableMapOf(),
    val operatingPeriods: MutableMap<String, OperatingPeriodData> = mutableMapOf(),
    val operatingDays: MutableMap<String, LocalDate> = mutableMapOf(),
    val dayTypeAssignmentToDate: MutableMap<String, LocalDate> = mutableMapOf(),
    val dayTypeAssignmentsByDayTypeAndDate: MutableMap<Pair<String, LocalDate>, MutableSet<String>> = mutableMapOf(),
    val dayTypeAssignmentsByDayTypeAndExcludedDate: MutableMap<Pair<String, LocalDate>, MutableSet<String>> = mutableMapOf(),
    val serviceJourneys: MutableMap<String, VehicleJourneyData> = mutableMapOf(),
    val deadRuns: MutableMap<String, VehicleJourneyData> = mutableMapOf(),
    val datedServiceJourneyToOperatingDays: MutableMap<String, String> = mutableMapOf(),
) {
    fun getDayTypeData(dayTypeId: String): DayTypeData =
        dayTypes.getOrPut(dayTypeId) { DayTypeData() }

    fun getServiceJourneyData(serviceJourneyId: String): VehicleJourneyData =
        serviceJourneys.getOrPut(serviceJourneyId) { VehicleJourneyData() }

    fun getOperatingPeriodData(operatingPeriodId: String): OperatingPeriodData =
        operatingPeriods.getOrPut(operatingPeriodId) { OperatingPeriodData() }

    fun getDeadRunData(deadRunId: String): VehicleJourneyData =
        deadRuns.getOrPut(deadRunId) { VehicleJourneyData() }

    fun getDayTypeAssignmentDate(dayTypeAssignmentId: String): LocalDate? =
        dayTypeAssignmentToDate[dayTypeAssignmentId]

    /**
     * Each bound of an OperatingPeriod is given either as a literal date (`FromDate` / `ToDate`) or
     * as a reference to an OperatingDay (`FromOperatingDayRef` / `ToOperatingDayRef`), and the two
     * bounds may use different forms. A period is resolved only when both of its bounds are.
     */
    fun resolveOperatingPeriod(operatingPeriodId: String): Period? {
        val operatingPeriodData = operatingPeriods[operatingPeriodId] ?: return null
        val fromDate = operatingPeriodData.period?.fromDate
            ?: operatingPeriodData.fromOperatingDayId?.let { operatingDays[it] }
            ?: return null
        val toDate = operatingPeriodData.period?.toDate
            ?: operatingPeriodData.toOperatingDayId?.let { operatingDays[it] }
            ?: return null
        return Period(fromDate, toDate)
    }

    fun addDayTypeAssignmentForDate(dayTypeId: String, date: LocalDate, dayTypeAssignmentId: String) {
        dayTypeAssignmentsByDayTypeAndDate
            .getOrPut(dayTypeId to date) { mutableSetOf() }
            .add(dayTypeAssignmentId)
    }

    fun addDayTypeAssignmentForExcludedDate(dayTypeId: String, date: LocalDate, dayTypeAssignmentId: String) {
        dayTypeAssignmentsByDayTypeAndExcludedDate
            .getOrPut(dayTypeId to date) { mutableSetOf() }
            .add(dayTypeAssignmentId)
    }
}