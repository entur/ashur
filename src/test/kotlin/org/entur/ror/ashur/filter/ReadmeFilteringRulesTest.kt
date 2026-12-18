package org.entur.ror.ashur.filter

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * README.md documents the filtering rules for data providers and data consumers. These tests fail
 * when a rule configured in [BaseFilteringProfileConfig] is not named there, so that a rule cannot
 * be added without being documented. They check that the name appears in a code span, not that the
 * description is right.
 */
class ReadmeFilteringRulesTest {

    private val readme = File("README.md").readText()

    private val codeSpans: List<String> = Regex("`([^`\n]+)`").findAll(readme).map { it.groupValues[1] }.toList()

    private fun isNamedInReadme(name: String): Boolean {
        val asWord = Regex("(?<![A-Za-z])${Regex.escape(name)}(?![A-Za-z])")
        return codeSpans.any { asWord.containsMatchIn(it) }
    }

    private fun assertAllNamedInReadme(kind: String, names: Collection<String>) {
        val missing = names.filterNot(::isNamedInReadme)
        assertTrue(missing.isEmpty(), "$kind not documented in README.md: $missing")
    }

    private fun configOf(profile: FilterProfile) =
        FilterConfigResolver().resolve(FilterContext(profile = profile, codespace = "TST"))

    private val standardConfig = configOf(FilterProfile.StandardImportFilter)

    @Test
    fun skippedElementsAreDocumented() {
        assertAllNamedInReadme(
            "Skipped elements",
            standardConfig.skipElements.map { it.substringAfterLast('/') }.distinct(),
        )
    }

    @Test
    fun prunedEntityTypesAreDocumented() {
        assertAllNamedInReadme("Pruned entity types", standardConfig.unreferencedEntitiesToPrune)
    }

    @Test
    fun referencesExcludedFromPruningAreDocumented() {
        assertAllNamedInReadme("References excluded from pruning", standardConfig.referencesToExcludeFromPruning)
    }

    @Test
    fun elementsWithRequiredChildrenAreDocumented() {
        assertAllNamedInReadme(
            "Elements with required children",
            standardConfig.elementsRequiredChildren.flatMap { (parent, children) -> children + parent },
        )
    }

    @Test
    fun rewrittenElementsAreDocumented() {
        assertAllNamedInReadme(
            "Elements with a custom handler",
            standardConfig.customElementHandlers.keys.map { it.substringAfterLast('/') }.distinct(),
        )
    }

    @Test
    fun filterProfilesAreDocumented() {
        assertAllNamedInReadme("Filter profiles", FilterProfile.entries.map { it.name })
    }

    @Test
    fun publicationWindowIsDocumented() {
        val period = BaseFilteringProfileConfig.standardTimePeriod()
        val today = LocalDate.now()
        val daysBefore = ChronoUnit.DAYS.between(period.start, today)
        val yearsAfter = ChronoUnit.YEARS.between(today, period.end)

        assertTrue(readme.contains("**$daysBefore days before**"), "Start of the publication window ($daysBefore days before) not documented in README.md")
        assertTrue(readme.contains("**$yearsAfter years after**"), "End of the publication window ($yearsAfter years after) not documented in README.md")
    }
}
