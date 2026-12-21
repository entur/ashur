package org.entur.ror.ashur.filter

import org.entur.netex.tools.lib.app.FilterNetexApp
import org.entur.netex.tools.lib.config.TimePeriod
import org.entur.netex.tools.lib.extensions.toISO8601
import org.entur.netex.tools.lib.output.DelegatingXMLElementWriter
import org.entur.netex.tools.lib.selectors.entities.EntitySelector
import org.entur.ror.ashur.sax.plugins.activedates.ActiveDatesRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import java.io.File
import java.time.LocalDate

class BaseFilteringProfileConfigTest {

    private fun standardContext() =
        FilterContext(profile = FilterProfile.StandardImportFilter, codespace = "TST")

    private fun standardConfig() = StandardImportFilteringProfileConfig().build(standardContext())

    @Test
    fun testSharedSkipElements() {
        val config = standardConfig()

        assertTrue(
            config.skipElements.containsAll(
                listOf(
                    "/PublicationDelivery/dataObjects/ResourceFrame/organisations/Operator/ContactDetails/Email",
                    "/PublicationDelivery/dataObjects/CompositeFrame/frames/ResourceFrame/organisations/Operator/ContactDetails/Email",
                    "/PublicationDelivery/dataObjects/ResourceFrame/organisations/Authority/ContactDetails/Email",
                    "/PublicationDelivery/dataObjects/CompositeFrame/frames/ResourceFrame/organisations/Authority/ContactDetails/Email",
                    "/PublicationDelivery/dataObjects/CompositeFrame/codespaces/Codespace/Description",
                    "/PublicationDelivery/dataObjects/CompositeFrame/FrameDefaults",
                    "/PublicationDelivery/dataObjects/CompositeFrame/frames/ServiceFrame/lines/Line/routes",
                    "/PublicationDelivery/dataObjects/ServiceFrame/lines/Line/routes",
                    "/PublicationDelivery/dataObjects/CompositeFrame/frames/TimetableFrame/vehicleJourneys/DeadRun",
                    "/PublicationDelivery/dataObjects/TimetableFrame/vehicleJourneys/DeadRun",
                    "/PublicationDelivery/dataObjects/CompositeFrame/frames/TimetableFrame/trainNumbers",
                    "/PublicationDelivery/dataObjects/TimetableFrame/trainNumbers",
                    "/PublicationDelivery/dataObjects/CompositeFrame/frames/TimetableFrame/serviceFacilitySets",
                    "/PublicationDelivery/dataObjects/TimetableFrame/serviceFacilitySets",
                    "/PublicationDelivery/dataObjects/CompositeFrame/frames/ResourceFrame/dataSources",
                    "/PublicationDelivery/dataObjects/ResourceFrame/dataSources",
                    "/PublicationDelivery/dataObjects/CompositeFrame/frames/TimetableFrame/vehicleJourneys/ServiceJourney/parts",
                    "/PublicationDelivery/dataObjects/TimetableFrame/vehicleJourneys/ServiceJourney/parts",
                    "/PublicationDelivery/dataObjects/CompositeFrame/frames/SiteFrame",
                    "/PublicationDelivery/dataObjects/SiteFrame"
                )
            )
        )
    }

    @Test
    fun testSharedBuilderSettings() {
        val config = standardConfig()

        assertFalse(config.preserveComments)
        assertTrue(config.pruneReferences)
        assertEquals(
            setOf(
                "QuayRef",
                "VehicleTypeRef",
                "TrainElementRef",
                "TractiveElementTypeRef",
                "TrailingElementTypeRef",
            ),
            config.referencesToExcludeFromPruning
        )
        assertTrue(config.useSelfClosingTagsWhereApplicable)
    }

    /** TrainComponent requires one of these references, and they point to the external PEN registry. */
    @ParameterizedTest
    @EnumSource(
        value = FilterProfile::class,
        names = ["StandardImportFilter", "IncludeBlocksAndRestrictedJourneysFilter"]
    )
    fun testExternalTrainElementReferencesSurviveFiltering(profile: FilterProfile, @TempDir tempDir: File) {
        val input = File(tempDir, "input").also { it.mkdir() }
        val output = File(tempDir, "output").also { it.mkdir() }
        File(input, "_TRE_shared_data.xml").writeText(DATASET_WITH_EXTERNAL_TRAIN_ELEMENTS)
        val config = FilterConfigResolver().resolve(FilterContext(profile = profile, codespace = "TRE"))

        FilterNetexApp(filterConfig = config, input = input, target = output).run()

        val filtered = output.listFiles()!!.single().readText()
        listOf(
            "PEN:TrainElement:1",
            "PEN:TractiveElementType:2",
            "PEN:TrailingElementType:3",
        ).forEach { assertTrue(filtered.contains("\"$it\""), "Expected reference to $it to be kept in: $filtered") }
        // Other dangling references are still pruned
        assertFalse(filtered.contains("PEN:Train:4"), "Expected dangling TrainRef to be pruned in: $filtered")
    }

    /**
     * An OperatingPeriod may give its bounds as references to OperatingDays instead of literal
     * FromDate / ToDate elements. Its journeys must be selected the same way.
     */
    @Test
    fun testJourneyOfOperatingPeriodBoundedByOperatingDayRefsSurvivesFiltering(@TempDir tempDir: File) {
        val filtered = filterDatasetWithOperatingDayRefBoundedPeriods(tempDir)

        assertEntityKept(filtered, "ServiceJourney", id = "TST:ServiceJourney:future")
        assertReferenceKeptFrom(
            filtered, source = "ServiceJourney", sourceId = "TST:ServiceJourney:future",
            elementName = "DayTypeRef", ref = "TST:DayType:future"
        )
        assertEntityKept(filtered, "OperatingPeriod", id = "TST:OperatingPeriod:future")

        // The period keeps its two bounds, and the OperatingDays they point at are kept with it.
        // Without both halves the kept period is left either without bounds or dangling.
        assertReferenceKeptFrom(
            filtered, source = "OperatingPeriod", sourceId = "TST:OperatingPeriod:future",
            elementName = "FromOperatingDayRef", ref = "TST:OperatingDay:futureFrom"
        )
        assertReferenceKeptFrom(
            filtered, source = "OperatingPeriod", sourceId = "TST:OperatingPeriod:future",
            elementName = "ToOperatingDayRef", ref = "TST:OperatingDay:futureTo"
        )
        assertEntityKept(filtered, "OperatingDay", id = "TST:OperatingDay:futureFrom")
        assertEntityKept(filtered, "OperatingDay", id = "TST:OperatingDay:futureTo")
    }

    @Test
    fun testJourneyOfOperatingPeriodBoundedByOperatingDayRefsOutsideTheWindowIsRemoved(@TempDir tempDir: File) {
        val filtered = filterDatasetWithOperatingDayRefBoundedPeriods(tempDir)

        assertRemoved(filtered, "TST:ServiceJourney:past")
        assertRemoved(filtered, "TST:OperatingPeriod:past")
        assertRemoved(filtered, "TST:OperatingDay:pastFrom")
        assertRemoved(filtered, "TST:OperatingDay:pastTo")
    }

    /**
     * Asserts that the object itself is in the output. The whitespace after the element name keeps
     * `OperatingDay` from matching an `OperatingDayRef`, which starts with the same letters.
     */
    private fun assertEntityKept(filtered: String, elementName: String, id: String) {
        assertTrue(
            Regex("""<$elementName\s[^>]*id="$id"""").containsMatchIn(filtered),
            "Expected <$elementName id=\"$id\"> to be kept in: $filtered"
        )
    }

    /**
     * Asserts that the reference is kept on the object that is supposed to carry it. Searching the
     * whole file would not do: the same ref often appears on several objects, so a match elsewhere
     * would hide the reference being stripped off this one.
     */
    private fun assertReferenceKeptFrom(
        filtered: String,
        source: String,
        sourceId: String,
        elementName: String,
        ref: String
    ) {
        val sourceElement = Regex("""<$source\s[^>]*id="$sourceId".*?</$source>""", RegexOption.DOT_MATCHES_ALL)
            .find(filtered)
        assertNotNull(sourceElement, "Expected <$source id=\"$sourceId\"> to be kept in: $filtered")
        assertTrue(
            Regex("""<$elementName[^>]*ref="$ref"""").containsMatchIn(sourceElement!!.value),
            "Expected <$elementName ref=\"$ref\"/> inside <$source id=\"$sourceId\"> in: $filtered"
        )
    }

    /** Asserts that the id appears nowhere: neither as an object of its own nor in a reference. */
    private fun assertRemoved(filtered: String, id: String) {
        assertFalse(
            filtered.contains("\"$id\""),
            "Expected $id to be removed from: $filtered"
        )
    }

    private fun filterDatasetWithOperatingDayRefBoundedPeriods(tempDir: File): String {
        val input = File(tempDir, "input").also { it.mkdir() }
        val output = File(tempDir, "output").also { it.mkdir() }
        File(input, "_TST_shared_data.xml").writeText(datasetWithOperatingDayRefBoundedPeriods())
        val config = FilterConfigResolver().resolve(
            FilterContext(profile = FilterProfile.StandardImportFilter, codespace = "TST")
        )

        FilterNetexApp(filterConfig = config, input = input, target = output).run()

        return output.listFiles()!!.single().readText()
    }

    @Test
    fun testSharedUnreferencedEntitiesToPrune() {
        val config = standardConfig()

        assertTrue(
            config.unreferencedEntitiesToPrune.containsAll(
                listOf(
                    "JourneyPattern",
                    "Route",
                    "Line",
                    "Operator",
                    "Notice",
                    "DestinationDisplay",
                    "ServiceLink",
                    "ScheduledStopPoint",
                    "RoutePoint",
                    "DayType",
                    "OperatingPeriod",
                    "OperatingDay"
                )
            )
        )
    }

    @Test
    fun testSharedRequiredChildren() {
        val config = standardConfig()

        assertTrue(config.elementsRequiredChildren.containsKey("NoticeAssignment"))
        assertTrue(
            config.elementsRequiredChildren["NoticeAssignment"]!!
                .containsAll(listOf("NoticeRef", "NoticedObjectRef"))
        )
    }

    @Test
    fun testSharedEntitySelectors() {
        val config = standardConfig()

        val selectorClassNames = config.entitySelectors.map { it.javaClass.simpleName }
        assertTrue(selectorClassNames.contains("ActiveDatesSelector"))
        assertTrue(selectorClassNames.contains("PassengerStopAssignmentSelector"))
        assertTrue(selectorClassNames.contains("ServiceJourneyInterchangeSelector"))
    }

    @Test
    fun testStandardTimePeriodStartsTwoDaysBeforeToday() {
        val period = BaseFilteringProfileConfig.standardTimePeriod()

        assertEquals(LocalDate.now().minusDays(2), period.start)
    }

    @Test
    fun testStandardTimePeriodEndsThreeYearsAfterToday() {
        val period = BaseFilteringProfileConfig.standardTimePeriod()

        assertEquals(LocalDate.now().plusYears(3), period.end)
    }

    @Test
    fun testIncludeElementsHookRemovesPathsFromSkipElements() {
        val included = listOf(
            "/PublicationDelivery/dataObjects/CompositeFrame/frames/SiteFrame",
            "/PublicationDelivery/dataObjects/SiteFrame"
        )
        val config = TestableBaseFilteringProfileConfig(includeElementsHook = included)
            .build(standardContext())

        included.forEach { path ->
            assertFalse(
                config.skipElements.contains(path),
                "Expected path '$path' to be excluded from skipElements when listed in includeElements()"
            )
        }
        // Sanity check: an unrelated path should still be skipped
        assertTrue(
            config.skipElements.contains(
                "/PublicationDelivery/dataObjects/TimetableFrame/serviceFacilitySets"
            )
        )
    }

    @Test
    fun testAdditionalEntitySelectorsHookIsAppendedAfterShared() {
        val extraSelector = NoOpEntitySelector()
        val config = TestableBaseFilteringProfileConfig(additionalEntitySelectorsHook = listOf(extraSelector))
            .build(standardContext())

        assertTrue(config.entitySelectors.contains(extraSelector))
        // Shared selectors must still be present
        val selectorClassNames = config.entitySelectors.map { it.javaClass.simpleName }
        assertTrue(selectorClassNames.contains("ActiveDatesSelector"))
        assertTrue(selectorClassNames.contains("PassengerStopAssignmentSelector"))
        assertTrue(selectorClassNames.contains("ServiceJourneyInterchangeSelector"))
    }

    @Test
    fun testAdditionalElementsRequiredChildrenHookIsMergedWithDefaults() {
        val extra = mapOf("CustomElement" to listOf("ChildA", "ChildB"))
        val config = TestableBaseFilteringProfileConfig(additionalRequiredChildrenHook = extra)
            .build(standardContext())

        assertTrue(config.elementsRequiredChildren.containsKey("NoticeAssignment"))
        assertTrue(config.elementsRequiredChildren.containsKey("CustomElement"))
        assertEquals(listOf("ChildA", "ChildB"), config.elementsRequiredChildren["CustomElement"])
    }

    @Test
    fun testRemovePrivateDataIsPropagatedFromSubclass() {
        val configRemoves = TestableBaseFilteringProfileConfig(removePrivateDataValue = true)
            .build(standardContext())
        val configKeeps = TestableBaseFilteringProfileConfig(removePrivateDataValue = false)
            .build(standardContext())

        assertTrue(configRemoves.removePrivateData)
        assertFalse(configKeeps.removePrivateData)
    }

    @Test
    fun testBuildReturnsNonNullConfig() {
        assertNotNull(standardConfig())
    }

    @Test
    fun testAvailabilityConditionHandlersAreWiredToCompositeFrameValidityConditions() {
        val config = standardConfig()
        val availabilityCondition =
            "/PublicationDelivery/dataObjects/CompositeFrame/validityConditions/AvailabilityCondition"

        val expectedHandlers = mapOf(
            availabilityCondition to "AvailabilityConditionHandler",
            "$availabilityCondition/FromDate" to "AvailabilityConditionFromDateHandler",
        )

        expectedHandlers.forEach { (path, expectedHandler) ->
            assertEquals(
                expectedHandler,
                config.customElementHandlers[path]?.javaClass?.simpleName,
                "Wrong or missing custom element handler registered for '$path'"
            )
        }
    }

    @Test
    fun testAvailabilityConditionHandlerIsGivenTheStandardTimePeriod() {
        // Own codespace: driving the handler increments the process-global NetexIdGenerator
        // counter, which other tests assert exact values on.
        val config = StandardImportFilteringProfileConfig().build(
            FilterContext(profile = FilterProfile.StandardImportFilter, codespace = "bra")
        )
        val handler = config
            .customElementHandlers["/PublicationDelivery/dataObjects/CompositeFrame/validityConditions/AvailabilityCondition"]!!
        val writer = mock<DelegatingXMLElementWriter>()

        handler.startElement("", "AvailabilityCondition", "AvailabilityCondition", null, writer)

        val period = BaseFilteringProfileConfig.standardTimePeriod()
        val expectedFromDate = period.start!!.toISO8601()
        verify(writer).characters(expectedFromDate.toCharArray(), 0, expectedFromDate.length)
    }

    /**
     * Test subclass exposing the hook methods of [BaseFilteringProfileConfig] so the hook
     * contract can be verified without coupling to a production subclass.
     */
    private class TestableBaseFilteringProfileConfig(
        private val removePrivateDataValue: Boolean = false,
        private val includeElementsHook: List<String> = emptyList(),
        private val additionalEntitySelectorsHook: List<EntitySelector> = emptyList(),
        private val additionalRequiredChildrenHook: Map<String, List<String>> = emptyMap()
    ) : BaseFilteringProfileConfig() {
        override val removePrivateData: Boolean
            get() = removePrivateDataValue

        override fun includeElements(): List<String> = includeElementsHook

        override fun additionalEntitySelectors(
            activeDatesRepository: ActiveDatesRepository,
            timePeriod: TimePeriod
        ): List<EntitySelector> = additionalEntitySelectorsHook

        override fun additionalElementsRequiredChildren(): Map<String, List<String>> =
            additionalRequiredChildrenHook
    }

    private class NoOpEntitySelector : EntitySelector {
        override fun selectEntities(
            context: org.entur.netex.tools.lib.selectors.entities.EntitySelectorContext
        ) = context.currentEntitySelection!!
    }

    /**
     * Two OperatingPeriods bounded by OperatingDayRefs: one inside the standard window, one well
     * before it. Dates are relative to today so the dataset stays inside the window as time passes.
     */
    private fun datasetWithOperatingDayRefBoundedPeriods(): String {
        val today = LocalDate.now()
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <PublicationDelivery xmlns="http://www.netex.org.uk/netex" version="2.0:NO-NeTEx-networktimetable:2.0">
              <PublicationTimestamp>2026-01-01T00:00:00</PublicationTimestamp>
              <ParticipantRef>TST</ParticipantRef>
              <dataObjects>
                <CompositeFrame version="1" id="TST:CompositeFrame:1">
                  <frames>
                    <ServiceCalendarFrame version="1" id="TST:ServiceCalendarFrame:1">
                      <operatingDays>
                        <OperatingDay version="1" id="TST:OperatingDay:futureFrom">
                          <CalendarDate>${today.plusDays(10)}</CalendarDate>
                        </OperatingDay>
                        <OperatingDay version="1" id="TST:OperatingDay:futureTo">
                          <CalendarDate>${today.plusDays(40)}</CalendarDate>
                        </OperatingDay>
                        <OperatingDay version="1" id="TST:OperatingDay:pastFrom">
                          <CalendarDate>${today.minusDays(60)}</CalendarDate>
                        </OperatingDay>
                        <OperatingDay version="1" id="TST:OperatingDay:pastTo">
                          <CalendarDate>${today.minusDays(30)}</CalendarDate>
                        </OperatingDay>
                      </operatingDays>
                      <operatingPeriods>
                        <OperatingPeriod version="1" id="TST:OperatingPeriod:future">
                          <FromOperatingDayRef ref="TST:OperatingDay:futureFrom" version="1"/>
                          <ToOperatingDayRef ref="TST:OperatingDay:futureTo" version="1"/>
                        </OperatingPeriod>
                        <OperatingPeriod version="1" id="TST:OperatingPeriod:past">
                          <FromOperatingDayRef ref="TST:OperatingDay:pastFrom" version="1"/>
                          <ToOperatingDayRef ref="TST:OperatingDay:pastTo" version="1"/>
                        </OperatingPeriod>
                      </operatingPeriods>
                      <dayTypes>
                        <DayType version="1" id="TST:DayType:future"/>
                        <DayType version="1" id="TST:DayType:past"/>
                      </dayTypes>
                      <dayTypeAssignments>
                        <DayTypeAssignment version="1" order="1" id="TST:DayTypeAssignment:future">
                          <OperatingPeriodRef ref="TST:OperatingPeriod:future" version="1"/>
                          <DayTypeRef ref="TST:DayType:future" version="1"/>
                        </DayTypeAssignment>
                        <DayTypeAssignment version="1" order="1" id="TST:DayTypeAssignment:past">
                          <OperatingPeriodRef ref="TST:OperatingPeriod:past" version="1"/>
                          <DayTypeRef ref="TST:DayType:past" version="1"/>
                        </DayTypeAssignment>
                      </dayTypeAssignments>
                    </ServiceCalendarFrame>
                    <TimetableFrame version="1" id="TST:TimetableFrame:1">
                      <vehicleJourneys>
                        <ServiceJourney version="1" id="TST:ServiceJourney:future">
                          <dayTypes>
                            <DayTypeRef ref="TST:DayType:future" version="1"/>
                          </dayTypes>
                        </ServiceJourney>
                        <ServiceJourney version="1" id="TST:ServiceJourney:past">
                          <dayTypes>
                            <DayTypeRef ref="TST:DayType:past" version="1"/>
                          </dayTypes>
                        </ServiceJourney>
                      </vehicleJourneys>
                    </TimetableFrame>
                  </frames>
                </CompositeFrame>
              </dataObjects>
            </PublicationDelivery>
        """.trimIndent()
    }

    private companion object {
        val DATASET_WITH_EXTERNAL_TRAIN_ELEMENTS = """
            <?xml version="1.0" encoding="UTF-8"?>
            <PublicationDelivery xmlns="http://www.netex.org.uk/netex" version="2.0:NO-NeTEx-networktimetable:2.0">
              <PublicationTimestamp>2026-01-01T00:00:00</PublicationTimestamp>
              <ParticipantRef>TRE</ParticipantRef>
              <dataObjects>
                <CompositeFrame version="1" id="TRE:CompositeFrame:1">
                  <frames>
                    <ResourceFrame version="1" id="TRE:ResourceFrame:1">
                      <vehicleTypes>
                        <Train version="1" id="TRE:Train:1">
                          <components>
                            <TrainComponent order="1" version="1" id="TRE:TrainComponent:1">
                              <TrainElementRef ref="PEN:TrainElement:1" versionRef="1"/>
                            </TrainComponent>
                            <TrainComponent order="2" version="1" id="TRE:TrainComponent:2">
                              <TractiveElementTypeRef ref="PEN:TractiveElementType:2" versionRef="1"/>
                            </TrainComponent>
                            <TrainComponent order="3" version="1" id="TRE:TrainComponent:3">
                              <TrainRef ref="PEN:Train:4" versionRef="1"/>
                              <TrailingElementTypeRef ref="PEN:TrailingElementType:3" versionRef="1"/>
                            </TrainComponent>
                          </components>
                        </Train>
                      </vehicleTypes>
                    </ResourceFrame>
                  </frames>
                </CompositeFrame>
              </dataObjects>
            </PublicationDelivery>
        """.trimIndent()
    }
}
