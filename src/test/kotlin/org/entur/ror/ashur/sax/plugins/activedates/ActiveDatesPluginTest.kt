package org.entur.ror.ashur.sax.plugins.activedates

import org.entur.netex.tools.lib.model.NetexTypes
import org.entur.ror.ashur.data.TestDataFactory
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The bounds of an OperatingPeriod are given either as literal dates (FromDate / ToDate) or as
 * references to OperatingDays. The reference form is named FromOperatingDayRef / ToOperatingDayRef
 * in the NeTEx schema, so the plugin has to listen for those element names.
 */
class ActiveDatesPluginTest {

    private val repository = ActiveDatesRepository()
    private val plugin = ActiveDatesPlugin(repository)

    private val operatingPeriodId = "TST:OperatingPeriod:1"
    private val operatingPeriod = TestDataFactory.defaultEntity(
        id = operatingPeriodId,
        type = NetexTypes.OPERATING_PERIOD
    )

    @Test
    fun testFromOperatingDayRefIsCollectedForOperatingPeriod() {
        plugin.startElement(
            "FromOperatingDayRef",
            TestDataFactory.defaultAttributes(ref = "TST:OperatingDay:1"),
            operatingPeriod
        )

        assertEquals("TST:OperatingDay:1", repository.getOperatingPeriodData(operatingPeriodId).fromOperatingDayId)
    }

    @Test
    fun testToOperatingDayRefIsCollectedForOperatingPeriod() {
        plugin.startElement(
            "ToOperatingDayRef",
            TestDataFactory.defaultAttributes(ref = "TST:OperatingDay:2"),
            operatingPeriod
        )

        assertEquals("TST:OperatingDay:2", repository.getOperatingPeriodData(operatingPeriodId).toOperatingDayId)
    }

    @Test
    fun testOperatingDayRefBoundsAreAmongTheSupportedElementTypes() {
        val supported = plugin.getSupportedElementTypes()

        assertTrue(supported.contains("FromOperatingDayRef"), "Plugin is never called for an element it does not support")
        assertTrue(supported.contains("ToOperatingDayRef"), "Plugin is never called for an element it does not support")
    }
}
