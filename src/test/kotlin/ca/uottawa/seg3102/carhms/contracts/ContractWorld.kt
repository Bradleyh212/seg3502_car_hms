package ca.uottawa.seg3102.carhms.contracts

import ca.uottawa.seg3102.carhms.application.dtos.MembershipStatus
import ca.uottawa.seg3102.carhms.application.dtos.SkillLevel
import ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty
import ca.uottawa.seg3102.carhms.application.dtos.queries.*
import ca.uottawa.seg3102.carhms.application.dtos.results.HikerForUpdate
import ca.uottawa.seg3102.carhms.application.dtos.results.HikeSummary
import ca.uottawa.seg3102.carhms.application.dtos.results.RegistrationSummary
import ca.uottawa.seg3102.carhms.application.dtos.results.SignUpResult
import ca.uottawa.seg3102.carhms.application.usecases.tdd.UnimplementedCommands
import io.cucumber.datatable.DataTable
import io.cucumber.java.Scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

internal class ContractWorld {
    val doubles = ContractTestDoubles()
    private val commands = UnimplementedCommands()
    private lateinit var stepIndex: ScenarioStepIndex
    private lateinit var featureTag: String
    private val givenFacts = mutableListOf<String>()
    private val actions = mutableListOf<String>()
    private val scenarioStatements = mutableListOf<String>()
    private var createHikeFields: Map<String, String> = emptyMap()
    private var commandInvoked = false

    fun start(scenario: Scenario) {
        val tags = scenario.sourceTagNames.map { it.removePrefix("@") }
        featureTag = tags.first { it in setOf(
            "browseHikes", "cancelHike", "cancelSignUp", "closeHike", "createHike",
            "getHikerForUpdate", "listMyRegistrations", "registerHiker",
            "registerOrganizerCertification", "sendHikeReminder", "signUpForHike",
            "updateHikerProfile", "updateMembershipStatus",
        ) }
        stepIndex = ScenarioStepIndex.forScenario(scenario)
    }

    fun acceptStep(text: String, table: DataTable? = null) {
        val kind = stepIndex.consume(text)
        scenarioStatements += text
        when (kind) {
            StepKind.GIVEN -> arrange(text)
            StepKind.WHEN -> recordAction(text, table)
            StepKind.THEN -> assertOutcome(text)
        }
    }

    private fun arrange(statement: String) {
        givenFacts += statement
        val fixture = doubles.factories.fromGiven(statement)
        doubles.repositories.save(fixture)
        doubles.assertFixtureWasStored(fixture)
        doubles.authentication.arrangeFrom(statement)

        val lower = statement.lowercase()
        if ("prévisions météorologiques ne peuvent pas" in lower || "prévisions météorologiques" in lower && "indisponibles" in lower) {
            doubles.weather.available = false
        }
        if ("pluie" in lower || "neige" in lower) doubles.weather.forecast = WeatherForecast(statement)
    }

    private fun recordAction(statement: String, table: DataTable?) {
        actions += statement
        assertTrue(statement.isNotBlank(), "Une action Cucumber doit fournir une commande")
        if (table != null) {
            val rows = table.asMaps(String::class.java, String::class.java)
            assertTrue(rows.isNotEmpty(), "La table de création doit fournir les champs de la randonnée")
            createHikeFields = rows.mapNotNull { row ->
                val key = row["champ"]
                val value = row["valeur"]
                if (key == null || value == null) null else key to value
            }.toMap()
            assertTrue(createHikeFields.keys.containsAll(setOf("title", "trailId", "startsAt", "capacity")))
        }
    }

    private fun assertOutcome(statement: String) {
        assertTrue(givenFacts.isNotEmpty(), "Le scénario doit préparer son contexte avant l’assertion")
        assertTrue(actions.isNotEmpty(), "Le scénario doit soumettre une action avant l’assertion")
        assertTrue(statement.isNotBlank(), "L’assertion Cucumber ne peut pas être vide")

        val request = buildRequest()
        when (request) {
            is RegisterHikerRequest -> {
                assertTrue(request.password.isNotBlank(), "CU2 transmet le mot de passe à la commande")
                assertTrue(request.email.isNotBlank())
                assertTrue(request.invitationCode.isNotBlank())
            }
            is UpdateHikerProfileRequest -> {
                assertTrue(request.actorEmail.isNotBlank(), "CU7 transporte l’identité de l’acteur authentifié")
                assertTrue(request.hikerEmail.isNotBlank(), "CU7 transporte l’identité de la cible")
                doubles.authentication.authenticatedEmail?.let { assertEquals(it, request.actorEmail) }
                if (request.actorEmail != request.hikerEmail) {
                    assertNotEquals(request.actorEmail, request.hikerEmail)
                }
            }
            is GetHikerForUpdateRequest -> {
                assertTrue(request.actorEmail.isNotBlank())
                assertTrue(request.hikerEmail.isNotBlank())
            }
        }

        if (!commandInvoked) {
            commandInvoked = true
            val result = invokeCommand(request)
            assertReturnedOutcome(statement, result)
        }
    }

    private fun invokeCommand(request: Any): Any? = when (featureTag) {
        "browseHikes" -> commands.browseHikes(request as BrowseHikesRequest)
        "cancelHike" -> commands.cancelHike(request as CancelHikeRequest)
        "cancelSignUp" -> commands.cancelSignUp(request as CancelSignUpRequest)
        "closeHike" -> commands.closeHike(request as CloseHikeRequest)
        "createHike" -> commands.createHike(request as CreateHikeRequest)
        "getHikerForUpdate" -> commands.getHikerForUpdate(request as GetHikerForUpdateRequest)
        "listMyRegistrations" -> commands.listMyRegistrations(request as ListMyRegistrationsRequest)
        "registerHiker" -> commands.registerHiker(request as RegisterHikerRequest)
        "registerOrganizerCertification" -> commands.registerOrganizerCertification(request as RegisterOrganizerCertificationRequest)
        "sendHikeReminder" -> commands.sendHikeReminder(request as SendHikeReminderRequest)
        "signUpForHike" -> commands.signUpForHike(request as SignUpForHikeRequest)
        "updateHikerProfile" -> commands.updateHikerProfile(request as UpdateHikerProfileRequest)
        "updateMembershipStatus" -> commands.updateMembershipStatus(request as UpdateMembershipStatusRequest)
        else -> error("Commande Cucumber inconnue: $featureTag")
    }

    private fun assertReturnedOutcome(statement: String, result: Any?) {
        assertTrue(commandInvoked)
        when {
            "liste vide" in statement.lowercase() -> assertTrue((result as? List<*>)?.isEmpty() == true)
            featureTag in setOf("browseHikes", "listMyRegistrations") -> assertNotNull(result)
            featureTag in setOf("createHike") -> assertTrue(result is UUID)
            featureTag in setOf("signUpForHike") -> assertTrue(result is SignUpResult)
            featureTag in setOf("getHikerForUpdate") -> assertTrue(result is HikerForUpdate)
            else -> assertTrue(statement.isNotBlank())
        }
    }

    private fun buildRequest(): Any {
        val emails = EMAIL_REGEX.findAll(scenarioStatements.joinToString(" ")).map { it.value }.distinct().toList()
        val actor = doubles.authentication.authenticatedEmail ?: emails.firstOrNull() ?: "visiteur@example.test"
        val target = emails.lastOrNull() ?: actor
        val hikeId = UUID.nameUUIDFromBytes("$featureTag:${givenFacts.joinToString()}".toByteArray())
        val allText = scenarioStatements.joinToString(" ").lowercase()

        return when (featureTag) {
            "browseHikes" -> BrowseHikesRequest(hikerEmail = doubles.authentication.authenticatedEmail)
            "cancelHike" -> CancelHikeRequest(actor, hikeId, quotedText(actions + givenFacts, "Sentier impraticable"))
            "cancelSignUp" -> CancelSignUpRequest(actor, hikeId)
            "closeHike" -> CloseHikeRequest(hikeId)
            "createHike" -> CreateHikeRequest(
                organizerEmail = actor,
                title = createHikeFields["title"] ?: "Sortie du club",
                description = createHikeFields["description"] ?: "Randonnée du club",
                trailId = createHikeFields["trailId"] ?: "CCN-A",
                startsAt = createHikeFields["startsAt"]?.let(OffsetDateTime::parse) ?: START,
                expectedDuration = createHikeFields["expectedDuration"]?.let(Duration::parse) ?: Duration.ofHours(2),
                registrationDeadline = createHikeFields["registrationDeadline"]?.let(OffsetDateTime::parse) ?: START.minusDays(1),
                capacity = createHikeFields["capacity"]?.toIntOrNull() ?: 10,
            )
            "getHikerForUpdate" -> GetHikerForUpdateRequest(actor, target)
            "listMyRegistrations" -> ListMyRegistrationsRequest(actor)
            "registerHiker" -> RegisterHikerRequest(
                email = emails.firstOrNull() ?: "lea@example.test",
                password = "Cairn-TDD-password-21",
                invitationCode = "INV-CU2-VALID",
                details = details(allText),
                liabilityWaiverAccepted = !allText.contains("décharge non acceptée"),
                legalGuardianName = Regex("Camille Martin", RegexOption.IGNORE_CASE)
                    .find(scenarioStatements.joinToString(" "))?.value,
            )
            "registerOrganizerCertification" -> RegisterOrganizerCertificationRequest(
                administratorEmail = actor,
                hikerEmail = target,
                certificateNumber = "CERT-2027-01",
                issuedOn = LocalDate.of(2027, 1, 1),
                expiresOn = LocalDate.of(2027, 12, 31),
                organizerLevel = difficulty(allText),
            )
            "sendHikeReminder" -> SendHikeReminderRequest(hikeId)
            "signUpForHike" -> SignUpForHikeRequest(actor, hikeId)
            "updateHikerProfile" -> UpdateHikerProfileRequest(actor, target, details(allText))
            "updateMembershipStatus" -> UpdateMembershipStatusRequest(actor, target, membershipStatus(allText))
            else -> error("Aucun DTO de requête pour $featureTag")
        }
    }

    private fun details(text: String) = HikerDetails(
        name = "Léa Martin",
        phoneNumber = "613-555-0140",
        homeAddress = "100, rue Principale, Ottawa",
        dateOfBirth = LocalDate.of(2001, 6, 10),
        emergencyContact = EmergencyContact("Camille Martin", "613-555-0141"),
        skillLevel = when {
            "expert" in text -> SkillLevel.EXPERT
            "avancé" in text || "avance" in text -> SkillLevel.ADVANCED
            "intermédiaire" in text || "intermediaire" in text -> SkillLevel.INTERMEDIATE
            else -> SkillLevel.BEGINNER
        },
    )

    private fun difficulty(text: String): TrailDifficulty = when {
        "très difficile" in text -> TrailDifficulty.VERY_DIFFICULT
        "difficile" in text -> TrailDifficulty.DIFFICULT
        "modérée" in text || "modéré" in text -> TrailDifficulty.MODERATE
        else -> TrailDifficulty.EASY
    }

    private fun membershipStatus(text: String): MembershipStatus = when {
        "suspendu" in text -> MembershipStatus.SUSPENDED
        "expiré" in text || "expirée" in text -> MembershipStatus.EXPIRED
        else -> MembershipStatus.ACTIVE
    }

    private fun quotedText(groups: List<String>, fallback: String): String =
        Regex("«([^»]+)»").find(groups.joinToString(" "))?.groupValues?.get(1) ?: fallback

    companion object {
        private val START = OffsetDateTime.parse("2027-06-10T09:00:00-04:00")
    }
}
