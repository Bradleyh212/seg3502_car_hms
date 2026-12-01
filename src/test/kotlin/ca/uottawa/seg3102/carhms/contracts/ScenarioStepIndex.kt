package ca.uottawa.seg3102.carhms.contracts

import io.cucumber.java.Scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue

internal enum class StepKind { GIVEN, WHEN, THEN }

internal data class IndexedStep(val text: String, val kind: StepKind)

/** Resolves each broad glue step against its exact feature text and inherited Gherkin phase. */
internal class ScenarioStepIndex private constructor(
    private var candidates: List<List<IndexedStep>>,
) {
    private var cursor = 0

    fun consume(actualText: String): StepKind {
        val actual = normalize(actualText)
        val matching = candidates.filter { normalize(it.getOrNull(cursor)?.text.orEmpty()) == actual }
        assertTrue(matching.isNotEmpty(), "Étape inattendue à la position ${cursor + 1}: $actualText")
        val kind = matching.first()[cursor].kind
        assertTrue(matching.all { it[cursor].kind == kind }, "Type d’étape ambigu pour: $actualText")
        candidates = matching
        cursor++
        return kind
    }

    companion object {
        private val featureFiles = mapOf(
            "browseHikes" to "browse_hikes",
            "cancelHike" to "cancel_hike",
            "cancelSignUp" to "cancel_sign_up",
            "closeHike" to "close_hike",
            "createHike" to "create_hike",
            "getHikerForUpdate" to "get_hiker_for_update",
            "listMyRegistrations" to "list_my_registrations",
            "registerHiker" to "register_hiker",
            "registerOrganizerCertification" to "register_organizer_certification",
            "sendHikeReminder" to "send_hike_reminder",
            "signUpForHike" to "sign_up_for_hike",
            "updateHikerProfile" to "update_hiker_profile",
            "updateMembershipStatus" to "update_membership_status",
        )
        private val scenarioHeader = Regex("^\\s*(?:Scénario|Plan du scénario):\\s*(.+?)\\s*$")
        private val stepLine = Regex("^\\s*(Étant donné|Etant donné|Quand|Alors|Et|Mais)\\s+(.+?)\\s*$")

        fun forScenario(scenario: Scenario): ScenarioStepIndex {
            val tags = scenario.sourceTagNames.map { it.removePrefix("@") }.toSet()
            val featureTag = tags.firstOrNull { it in featureFiles }
                ?: error("Aucun tag de fonctionnalité reconnu pour ${scenario.name}: $tags")
            val resource = "contracts/${featureFiles.getValue(featureTag)}.feature"
            val lines = ScenarioStepIndex::class.java.classLoader.getResourceAsStream(resource)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readLines() }
                ?: error("Contrat introuvable dans le classpath: $resource")
            val scenarios = parse(lines)
            val selected = scenarios.filter { scenario.name.contains(it.name) || it.name.contains(scenario.name) }
            assertTrue(selected.isNotEmpty(), "Scénario introuvable dans $resource: ${scenario.name}")
            val expanded = selected.flatMap { it.expand() }
            assertTrue(expanded.isNotEmpty(), "Aucune étape trouvée pour ${scenario.name}")
            return ScenarioStepIndex(expanded)
        }

        private fun parse(lines: List<String>): List<ScenarioTemplate> {
            val parsed = mutableListOf<ScenarioTemplate>()
            var name: String? = null
            var steps = mutableListOf<StepTemplate>()
            var exampleHeaders: List<String>? = null
            var exampleRows = mutableListOf<Map<String, String>>()
            var readingExamples = false
            var lastKind = StepKind.GIVEN

            fun finish() {
                val currentName = name ?: return
                parsed += ScenarioTemplate(currentName, steps.toList(), exampleRows.toList())
                name = null
                steps = mutableListOf()
                exampleHeaders = null
                exampleRows = mutableListOf()
                readingExamples = false
                lastKind = StepKind.GIVEN
            }

            for (line in lines) {
                val header = scenarioHeader.matchEntire(line)
                if (header != null) {
                    finish()
                    name = header.groupValues[1]
                    continue
                }
                if (name == null) continue
                val trimmed = line.trim()
                if (trimmed == "Exemples:" || trimmed == "Examples:") {
                    readingExamples = true
                    continue
                }
                if (readingExamples && trimmed.startsWith('|')) {
                    val cells = trimmed.trim('|').split('|').map(String::trim)
                    if (exampleHeaders == null) {
                        exampleHeaders = cells
                    } else if (cells.size == exampleHeaders!!.size) {
                        exampleRows += exampleHeaders!!.zip(cells).toMap()
                    }
                    continue
                }
                if (trimmed.startsWith('|')) continue // DataTable attached to the preceding step.
                if (trimmed.isNotEmpty()) readingExamples = false

                val match = stepLine.matchEntire(line) ?: continue
                val keyword = match.groupValues[1]
                val kind = when (keyword) {
                    "Quand" -> StepKind.WHEN
                    "Alors" -> StepKind.THEN
                    "Et", "Mais" -> lastKind
                    else -> StepKind.GIVEN
                }
                lastKind = kind
                steps += StepTemplate(normalize(match.groupValues[2]), kind)
            }
            finish()
            return parsed
        }

        private fun normalize(value: String): String = value.trim().replace(Regex("\\s+"), " ")

        private data class StepTemplate(val text: String, val kind: StepKind)

        private data class ScenarioTemplate(
            val name: String,
            val steps: List<StepTemplate>,
            val examples: List<Map<String, String>>,
        ) {
            fun expand(): List<List<IndexedStep>> {
                val rows = examples.ifEmpty { listOf(emptyMap()) }
                return rows.map { row ->
                    steps.map { step ->
                        val expanded = Regex("<([^>]+)>").replace(step.text) { match ->
                            row[match.groupValues[1]] ?: match.value
                        }
                        IndexedStep(expanded, step.kind)
                    }
                }
            }
        }
    }
}
