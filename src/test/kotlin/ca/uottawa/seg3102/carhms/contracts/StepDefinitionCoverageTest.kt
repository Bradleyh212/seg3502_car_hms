package ca.uottawa.seg3102.carhms.contracts

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

class StepDefinitionCoverageTest {
    @Test
    fun `chaque étape des treize contrats correspond à une seule définition`() {
        val directory = Path.of("src/test/resources/contracts")
        val featureFiles = Files.list(directory).use { paths ->
            paths.filter { it.fileName.toString().endsWith(".feature") }.toList()
        }
        assertEquals(13, featureFiles.size)

        val stepLine = Regex("^\\s*(?:Étant donné|Etant donné|Quand|Alors|Et|Mais)\\s+(.+?)\\s*$")
        val catchAll = Regex("^((?!l’organisateur soumet sa propre identité et les informations suivantes$).+)$")
        val tableStep = Regex("^(l’organisateur soumet sa propre identité et les informations suivantes)$")
        val steps = featureFiles.flatMap { file ->
            Files.readAllLines(file).mapNotNull { line -> stepLine.matchEntire(line)?.groupValues?.get(1) }
        }.distinct()

        assertTrue(steps.isNotEmpty())
        steps.forEach { text ->
            assertEquals(1, listOf(catchAll.matches(text), tableStep.matches(text)).count { it }, "Pas sans liaison unique: $text")
        }
    }
}
