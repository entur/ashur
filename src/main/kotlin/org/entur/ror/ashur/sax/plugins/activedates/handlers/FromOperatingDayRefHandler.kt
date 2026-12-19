package org.entur.ror.ashur.sax.plugins.activedates.handlers

import org.entur.netex.tools.lib.model.Entity
import org.entur.netex.tools.lib.model.NetexTypes
import org.entur.ror.ashur.sax.plugins.activedates.ActiveDatesParsingContext
import org.entur.ror.ashur.sax.plugins.activedates.ActiveDatesRepository
import org.entur.ror.ashur.sax.plugins.activedates.ActiveDatesDataCollector
import org.xml.sax.Attributes

class FromOperatingDayRefHandler(
    val activeDatesRepository: ActiveDatesRepository,
): ActiveDatesDataCollector(
) {
    override fun startElement(
        context: ActiveDatesParsingContext,
        attributes: Attributes?,
        currentEntity: Entity
    ) {
        if (currentEntity.type == NetexTypes.OPERATING_PERIOD) {
            val operatingPeriodId = currentEntity.id
            val fromOperatingDayRef = attributes?.getValue("ref")
            val opPeriodData = activeDatesRepository.getOperatingPeriodData(operatingPeriodId)
            opPeriodData.fromOperatingDayId = fromOperatingDayRef.toString()
        }
    }
}