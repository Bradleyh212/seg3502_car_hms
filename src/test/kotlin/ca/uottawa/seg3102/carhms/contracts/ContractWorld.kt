package ca.uottawa.seg3102.carhms.contracts

import ca.uottawa.seg3102.carhms.application.dtos.MembershipStatus
import ca.uottawa.seg3102.carhms.application.dtos.SkillLevel
import ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty
import ca.uottawa.seg3102.carhms.application.dtos.queries.*
import ca.uottawa.seg3102.carhms.application.dtos.results.HikerForUpdate
import ca.uottawa.seg3102.carhms.application.dtos.results.HikeSummary
import ca.uottawa.seg3102.carhms.application.dtos.results.RegistrationSummary
import ca.uottawa.seg3102.carhms.application.dtos.results.SignUpResult
import ca.uottawa.seg3102.carhms.application.usecases.BrowseHikesHandler
import ca.uottawa.seg3102.carhms.application.usecases.CommandRejectedException
import ca.uottawa.seg3102.carhms.application.usecases.HikeState
import ca.uottawa.seg3102.carhms.application.usecases.RegisterHikerHandler
import ca.uottawa.seg3102.carhms.application.usecases.SignUpForHikeHandler
import ca.uottawa.seg3102.carhms.application.usecases.CancelHikeHandler
import ca.uottawa.seg3102.carhms.application.usecases.CancelSignUpHandler
import ca.uottawa.seg3102.carhms.application.usecases.CloseHikeHandler
import ca.uottawa.seg3102.carhms.application.usecases.CreateHikeHandler
import ca.uottawa.seg3102.carhms.application.usecases.UpdateHikerHandler
import ca.uottawa.seg3102.carhms.application.usecases.SendHikeReminderHandler
import ca.uottawa.seg3102.carhms.application.dtos.RegistrationStatus
import ca.uottawa.seg3102.carhms.application.dtos.SignUpStatus
import io.cucumber.datatable.DataTable
import io.cucumber.java.Scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import java.time.Duration
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.ZoneId
import java.util.UUID

internal class ContractWorld {
    val doubles = ContractTestDoubles()
    private val clock = Clock.fixed(Instant.parse("2027-06-08T14:00:00Z"), ZoneId.of("America/Toronto"))
    private val browseHikes = BrowseHikesHandler(doubles.repositories, doubles.authentication)
    private val registerHiker = RegisterHikerHandler(doubles.repositories, doubles.authentication, clock)
    private val signUpForHike = SignUpForHikeHandler(
        doubles.repositories, doubles.authentication, doubles.email, doubles.events, clock,
    )
    private val cancelHike = CancelHikeHandler(
        doubles.repositories, doubles.authentication, doubles.email, doubles.events, clock,
    )
    private val cancelSignUp = CancelSignUpHandler(
        doubles.repositories, doubles.authentication, doubles.email, doubles.events, clock,
    )
    private val closeHike = CloseHikeHandler(doubles.repositories, doubles.authentication, doubles.events, clock)
    private val createHike = CreateHikeHandler(doubles.repositories, doubles.authentication, doubles.events, clock)
    private val updateHiker = UpdateHikerHandler(doubles.repositories, doubles.authentication, doubles.events)
    private val sendReminder = SendHikeReminderHandler(doubles.repositories, doubles.authentication, doubles.email, doubles.weather, clock)
    private lateinit var stepIndex: ScenarioStepIndex
    private lateinit var featureTag: String
    private val givenFacts = mutableListOf<String>()
    private val actions = mutableListOf<String>()
    private val scenarioStatements = mutableListOf<String>()
    private var createHikeFields: Map<String, String> = emptyMap()
    private var commandInvoked = false
    private var commandResult: Any? = null
    private var commandFailure: CommandRejectedException? = null
    private var hikerBeforeCommand: ca.uottawa.seg3102.carhms.application.usecases.HikerRecord? = null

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
        if (featureTag == "browseHikes") doubles.arrangeBrowseFixture(statement)
        if (featureTag == "registerHiker") doubles.arrangeRegistrationFixture(statement)

        val lower = statement.lowercase()
        if ("prévisions météorologiques ne peuvent pas" in lower || "prévisions météorologiques" in lower && "indisponibles" in lower) {
            doubles.weather.available = false
        }
        if ("annoncent ni pluie ni neige" in lower) doubles.weather.forecast = WeatherForecast("Ciel dégagé")
        else if ("de la pluie" in lower) doubles.weather.forecast = WeatherForecast("Pluie prévue")
        else if ("de la neige" in lower) doubles.weather.forecast = WeatherForecast("Neige prévue")
    }

    private fun recordAction(statement: String, table: DataTable?) {
        actions += statement
        assertTrue(statement.isNotBlank(), "Une action Cucumber doit fournir une commande")
        doubles.authentication.arrangeFrom(statement)
        if (featureTag == "signUpForHike") {
            val id = UUID.nameUUIDFromBytes("$featureTag:${givenFacts.joinToString()}".toByteArray())
            doubles.arrangeSignUpFixture(givenFacts, doubles.authentication.authenticatedEmail, id)
        }
        if (featureTag == "cancelHike") {
            val id = UUID.nameUUIDFromBytes("$featureTag:${givenFacts.joinToString()}".toByteArray())
            doubles.arrangeCancelHikeFixture(givenFacts, doubles.authentication.authenticatedEmail, id)
        }
        if (featureTag == "cancelSignUp") {
            val id = UUID.nameUUIDFromBytes("$featureTag:${givenFacts.joinToString()}".toByteArray())
            doubles.arrangeCancelSignUpFixture(givenFacts, doubles.authentication.authenticatedEmail, id)
        }
        if (featureTag == "listMyRegistrations") {
            val id = UUID.nameUUIDFromBytes("$featureTag:${givenFacts.joinToString()}".toByteArray())
            doubles.arrangeListRegistrationsFixture(givenFacts, doubles.authentication.authenticatedEmail, id)
        }
        if (featureTag == "closeHike") {
            val id = UUID.nameUUIDFromBytes("$featureTag:${givenFacts.joinToString()}".toByteArray())
            doubles.arrangeCloseHikeFixture(givenFacts, id)
        }
        if (featureTag == "createHike") doubles.arrangeCreateHikeFixture(givenFacts, doubles.authentication.authenticatedEmail)
        if (featureTag == "sendHikeReminder") {
            val id = UUID.nameUUIDFromBytes("$featureTag:${givenFacts.joinToString()}".toByteArray())
            doubles.arrangeReminderFixture(givenFacts, id)
        }
        if (featureTag in setOf("getHikerForUpdate", "updateHikerProfile", "updateMembershipStatus", "registerOrganizerCertification")) {
            doubles.arrangeHikerUpdateFixture(featureTag, givenFacts, doubles.authentication.authenticatedEmail)
        }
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
        val allText = scenarioStatements.joinToString(" ").lowercase()

        val request = buildRequest()
        when (request) {
            is RegisterHikerRequest -> {
                assertTrue(request.password.isNotBlank(), "CU2 transmet le mot de passe à la commande")
                assertTrue(request.email.isNotBlank())
                assertTrue(request.invitationCode.isNotBlank())
                if (allText.contains("code d’invitation invalide")) {
                    assertEquals("INV-CU2-INVALID", request.invitationCode, "Le scénario doit fournir le véritable code invalide")
                }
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
            is SignUpForHikeRequest -> {
                if (!commandInvoked && allText.contains("deux inscriptions sont déjà en attente")) {
                    assertEquals(
                        2,
                        doubles.repositories.registrationsForHike(request.hikeId).count { it.status == RegistrationStatus.WAITLISTED },
                        "Le fixture doit réellement contenir les deux attentes avant l’inscription testée: $givenFacts",
                    )
                }
                if (allText.contains("difficulté très difficile") && allText.contains("randonneur débutant")) {
                    assertEquals(SkillLevel.BEGINNER, doubles.repositories.findHiker(request.hikerEmail)?.details?.skillLevel)
                    assertEquals(TrailDifficulty.VERY_DIFFICULT, doubles.repositories.findTrail("CCN-A")?.difficulty)
                }
            }
        }

        if (!commandInvoked) {
            commandInvoked = true
            val hikerEmail = when (request) {
                is GetHikerForUpdateRequest -> request.hikerEmail
                is UpdateHikerProfileRequest -> request.hikerEmail
                is UpdateMembershipStatusRequest -> request.hikerEmail
                is RegisterOrganizerCertificationRequest -> request.hikerEmail
                else -> null
            }
            hikerBeforeCommand = hikerEmail?.let(doubles.repositories::findHiker)
            try {
                commandResult = invokeCommand(request)
            } catch (failure: CommandRejectedException) {
                commandFailure = failure
            }
        }
        assertReturnedOutcome(statement, request, commandResult, commandFailure)
    }

    private fun invokeCommand(request: Any): Any? = when (featureTag) {
        "browseHikes" -> browseHikes.browseHikes(request as BrowseHikesRequest)
        "cancelHike" -> cancelHike.cancelHike(request as CancelHikeRequest)
        "cancelSignUp" -> cancelSignUp.cancelSignUp(request as CancelSignUpRequest)
        "closeHike" -> closeHike.closeHike(request as CloseHikeRequest)
        "createHike" -> createHike.createHike(request as CreateHikeRequest)
        "getHikerForUpdate" -> updateHiker.getHikerForUpdate(request as GetHikerForUpdateRequest)
        "listMyRegistrations" -> cancelSignUp.listMyRegistrations(request as ListMyRegistrationsRequest)
        "registerHiker" -> registerHiker.registerHiker(request as RegisterHikerRequest)
        "registerOrganizerCertification" -> updateHiker.registerOrganizerCertification(request as RegisterOrganizerCertificationRequest)
        "sendHikeReminder" -> sendReminder.sendHikeReminder(request as SendHikeReminderRequest)
        "signUpForHike" -> signUpForHike.signUpForHike(request as SignUpForHikeRequest)
        "updateHikerProfile" -> updateHiker.updateHikerProfile(request as UpdateHikerProfileRequest)
        "updateMembershipStatus" -> updateHiker.updateMembershipStatus(request as UpdateMembershipStatusRequest)
        else -> error("Commande Cucumber inconnue: $featureTag")
    }

    private fun assertReturnedOutcome(statement: String, request: Any, result: Any?, failure: CommandRejectedException?) {
        assertTrue(commandInvoked)
        val rejected = scenarioStatements.any { "refus" in it.lowercase() || "accès à la commande est refusé" in it.lowercase() }
        if (rejected) assertNotNull(failure, "Le contrat prévoit un refus explicite: $statement")
        else assertNull(failure, "La commande ne doit pas être refusée: $statement")
        if (failure != null) {
            assertNull(result, "Une commande refusée ne retourne pas de résultat: $statement")
        } else {
            when (featureTag) {
                "browseHikes", "listMyRegistrations" -> assertTrue(result is List<*>, "La commande doit retourner une liste")
                "createHike" -> assertTrue(result is UUID, "La création doit retourner l’identifiant de la randonnée")
                "signUpForHike" -> assertTrue(result is SignUpResult, "L’inscription doit retourner son statut")
                "getHikerForUpdate" -> assertTrue(result is HikerForUpdate, "La consultation doit retourner le formulaire")
                "cancelHike", "cancelSignUp", "closeHike", "registerHiker",
                "registerOrganizerCertification", "sendHikeReminder", "updateHikerProfile",
                "updateMembershipStatus" -> assertEquals(Unit, result, "La commande de modification ne retourne pas de valeur")
                else -> error("Aucun contrat de résultat pour la commande $featureTag")
            }
        }

        if (featureTag == "browseHikes" && failure == null) {
            val hikes = result as? List<*> ?: error("browseHikes doit retourner une liste")
            val summaries = hikes.map { it as HikeSummary }
            val lower = statement.lowercase()
            when {
                "seules les deux randonnées ouvertes" in lower -> {
                    assertEquals(2, summaries.size)
                    assertEquals(listOf(LocalDate.of(2027, 6, 10), LocalDate.of(2027, 6, 12)), summaries.map { it.startsAt.toLocalDate() })
                    assertTrue(summaries.all { it.title.isNotBlank() && it.description.isNotBlank() && it.trail.trailId.isNotBlank() })
                    assertTrue(summaries.all { it.organizer.email == "organisateur@example.test" && it.organizer.name.isNotBlank() })
                    assertTrue(summaries.all { it.remainingPlaces == it.capacity && it.capacity > 0 })
                }
                "seule la randonnée correspondante" in lower -> {
                    assertEquals(1, summaries.size)
                    assertBrowseFilterMatches(request as BrowseHikesRequest, summaries.single())
                }
                "chaque résultat satisfait simultanément" in lower -> {
                    assertTrue(summaries.isNotEmpty(), "Aucun résultat pour $request; randonnées=${doubles.repositories.hikes()}")
                    summaries.forEach { assertBrowseFilterMatches(request as BrowseHikesRequest, it) }
                }
                "une liste vide" in lower -> assertTrue(summaries.isEmpty())
                "les trois randonnées sont retournées" in lower -> {
                    assertEquals(3, summaries.size)
                    assertEquals(listOf(true, true, false), summaries.map { it.matchesHikerSkillLevel })
                }
            }
        } else if (featureTag == "registerHiker") {
            val registration = request as RegisterHikerRequest
            val existing = doubles.repositories.findHiker(registration.email)
            val credential = doubles.repositories.findCredential(registration.email)
            val invitation = doubles.repositories.findInvitation(registration.invitationCode)
            when {
                "aucun profil n’est créé" in statement.lowercase() || "aucun randonneur n’est créé" in statement.lowercase() -> {
                    assertNull(existing, "Le refus ne doit pas créer de profil")
                    assertNull(credential, "Le refus ne doit pas créer d’identifiants")
                    assertNull(invitation?.consumedBy, "Le refus ne doit pas consommer l’invitation")
                }
                "randonneur existant reste inchangé" in statement.lowercase() -> assertNotNull(existing)
                "randonneur est enregistré" in statement.lowercase() -> {
                    assertNotNull(existing)
                    assertEquals(registration.details, existing?.details)
                    assertEquals(registration.legalGuardianName, existing?.legalGuardianName)
                }
                "adhésion est active" in statement.lowercase() -> assertEquals(MembershipStatus.ACTIVE, existing?.membershipStatus)
                "mot de passe est traité" in statement.lowercase() -> {
                    assertNotNull(credential)
                    assertNotEquals(registration.password, credential)
                }
                "même transaction" in statement.lowercase() -> {
                    assertNotNull(existing)
                    assertNotNull(credential)
                    assertEquals(registration.email, invitation?.consumedBy)
                }
            }
        } else if (featureTag == "signUpForHike") {
            val signupRequest = request as SignUpForHikeRequest
            val registration = doubles.repositories.findRegistration(signupRequest.hikeId, signupRequest.hikerEmail)
            val hike = doubles.repositories.findHike(signupRequest.hikeId)
            val lower = statement.lowercase()
            when {
                "inscription est refusée" in lower -> {
                    assertNull(registration, "Un refus ne doit pas créer d’inscription")
                }
                "inscription est confirmée" in lower -> {
                    assertEquals(SignUpStatus.CONFIRMED, (result as SignUpResult).status)
                    assertEquals(RegistrationStatus.CONFIRMED, registration?.status)
                }
                "inscription est en liste d’attente" in lower -> {
                    assertEquals(SignUpStatus.WAITLISTED, (result as SignUpResult).status)
                    assertEquals(3, (result as SignUpResult).waitlistPosition)
                    assertEquals(RegistrationStatus.WAITLISTED, registration?.status)
                }
                "résultat indique une confirmation sans position" in lower -> {
                    assertEquals(SignUpStatus.CONFIRMED, (result as SignUpResult).status)
                    assertNull((result as SignUpResult).waitlistPosition)
                }
                "il reste une place" in lower -> assertEquals(HikeState.OPEN, hike?.state)
                "randonnée devient complète" in lower -> {
                    assertEquals(HikeState.FULL, hike?.state)
                    assertEquals(signupRequest.hikerEmail, hike?.changedBy)
                }
                "la randonnée reste complète" in lower -> assertEquals(HikeState.FULL, hike?.state)
                "courriel de confirmation lui est envoyé" in lower -> {
                    assertTrue(doubles.email.deliveries.any { it.recipient == signupRequest.hikerEmail && "confirmée" in it.subject })
                }
                "le résultat et le courriel indiquent la position 3" in lower -> {
                    assertEquals(3, (result as SignUpResult).waitlistPosition)
                    assertTrue(doubles.email.deliveries.any { it.recipient == signupRequest.hikerEmail && it.body.contains("3") })
                }
            }
        } else if (featureTag == "cancelHike") {
            val cancellation = request as CancelHikeRequest
            val hike = doubles.repositories.findHike(cancellation.hikeId)
            val registrations = doubles.repositories.registrationsForHike(cancellation.hikeId)
            val lower = statement.lowercase()
            when {
                "annulation est refusée" in lower -> {
                    assertTrue(hike?.state != HikeState.CANCELLED)
                    assertTrue(hike?.cancellationReason == null)
                    assertTrue(doubles.email.deliveries.isEmpty())
                }
                "randonnée devient annulée" in lower -> {
                    assertEquals(HikeState.CANCELLED, hike?.state)
                    assertEquals(cancellation.reason, hike?.cancellationReason)
                }
                "inscriptions confirmées et en attente deviennent annulées" in lower -> {
                    assertTrue(registrations.filter { it.hikerEmail in setOf("confirmé@example.test", "attente@example.test") }
                        .all { it.status == RegistrationStatus.CANCELLED && it.changedBy == cancellation.actorEmail })
                    assertEquals(RegistrationStatus.CANCELLED, registrations.single { it.hikerEmail == "annule@example.test" }.status)
                }
                "courriel contenant ce motif" in lower -> {
                    assertEquals(2, doubles.email.deliveries.size)
                    assertTrue(doubles.email.deliveries.all { cancellation.reason in it.body })
                }
                "acteur de l’annulation" in lower -> {
                    assertEquals(cancellation.actorEmail, hike?.changedBy)
                    assertEquals(cancellation.actorEmail, doubles.events.events.lastOrNull()?.actorEmail)
                }
                "randonnée et ses inscriptions restent inchangées" in lower -> {
                    assertTrue(hike?.state != HikeState.CANCELLED)
                    assertTrue(registrations.none { it.status == RegistrationStatus.CANCELLED && it.changedBy == cancellation.actorEmail })
                }
            }
        } else if (featureTag == "cancelSignUp") {
            val cancellation = request as CancelSignUpRequest
            val registration = doubles.repositories.findRegistration(cancellation.hikeId, cancellation.hikerEmail)
            val hike = doubles.repositories.findHike(cancellation.hikeId)
            val registrations = doubles.repositories.registrationsForHike(cancellation.hikeId)
            val lower = statement.lowercase()
            when {
                "inscription est refusée" in lower -> assertTrue(registration?.status != RegistrationStatus.CANCELLED)
                "son inscription devient annulée" in lower -> assertEquals(RegistrationStatus.CANCELLED, registration?.status)
                "une place est disponible" in lower -> {
                    assertEquals(HikeState.OPEN, hike?.state)
                    assertEquals(cancellation.hikerEmail, hike?.changedBy)
                }
                "premier@example.test» devient confirmée" in lower -> {
                    assertEquals(RegistrationStatus.CONFIRMED, doubles.repositories.findRegistration(cancellation.hikeId, "premier@example.test")?.status)
                    assertEquals(RegistrationStatus.WAITLISTED, doubles.repositories.findRegistration(cancellation.hikeId, "suivant@example.test")?.status)
                }
                "courriel informe «premier@example.test»" in lower -> {
                    assertTrue(doubles.email.deliveries.any { it.recipient == "premier@example.test" && "promu" in it.body })
                }
                "inscriptions confirmées restent inchangées" in lower -> assertTrue(registrations.filter { it.hikerEmail != cancellation.hikerEmail && it.status == RegistrationStatus.CONFIRMED }.isNotEmpty())
                "aucune place confirmée n’est libérée" in lower -> assertEquals(HikeState.FULL, hike?.state)
                "inscription reste confirmée" in lower -> assertEquals(RegistrationStatus.CONFIRMED, registration?.status)
                "inscription reste inchangée" in lower -> assertNotNull(registration)
                "inscriptions restent inchangées" in lower -> assertTrue(registrations.isEmpty())
            }
        } else if (featureTag == "listMyRegistrations" && failure == null) {
            val list = result as? List<*> ?: error("listMyRegistrations doit retourner une liste")
            val summaries = list.map { it as RegistrationSummary }
            val lower = statement.lowercase()
            when {
                "seules ses inscriptions sont retournées" in lower -> {
                    assertEquals(2, summaries.size)
                    assertTrue(summaries.all { it.status in setOf(RegistrationStatus.CONFIRMED, RegistrationStatus.WAITLISTED) })
                }
                "une liste vide" in lower -> assertTrue(summaries.isEmpty())
                "statut annulé" in lower -> assertTrue(summaries.any { it.status == RegistrationStatus.CANCELLED && !it.canCancel })
                "non annulable" in lower -> assertTrue(summaries.isNotEmpty() && summaries.all { !it.canCancel })
                "statut et la possibilité d’annuler" in lower -> assertTrue(summaries.all { it.hikeId != UUID(0, 0) && it.hikeTitle.isNotBlank() && it.trailName.isNotBlank() })
            }
        } else if (featureTag == "closeHike") {
            val closeRequest = request as CloseHikeRequest
            val hike = doubles.repositories.findHike(closeRequest.hikeId)
            val lower = statement.lowercase()
            when {
                "randonnée devient fermée" in lower -> {
                    assertEquals(HikeState.CLOSED, hike?.state)
                    assertEquals("system@car-hms.internal", hike?.changedBy)
                }
                "acteur système est consigné" in lower -> assertEquals("system@car-hms.internal", doubles.events.events.lastOrNull()?.actorEmail)
                "inscriptions et annulations d’inscription ne sont plus acceptées" in lower -> assertEquals(HikeState.CLOSED, hike?.state)
                "randonnée reste ouverte" in lower -> assertEquals(HikeState.OPEN, hike?.state)
                "inscriptions confirmées et en attente sont conservées" in lower -> {
                    val saved = doubles.repositories.registrationsForHike(closeRequest.hikeId)
                    assertEquals(setOf(RegistrationStatus.CONFIRMED, RegistrationStatus.WAITLISTED), saved.map { it.status }.toSet())
                }
                "randonnée reste inchangée" in lower -> assertNotEquals(HikeState.CLOSED, hike?.state)
            }
        } else if (featureTag == "createHike") {
            val createRequest = request as CreateHikeRequest
            val hikes = doubles.repositories.hikes()
            val lower = statement.lowercase()
            if ("aucune randonnée n’est créée" in lower) {
                assertTrue(hikes.none { it.organizerEmail == createRequest.organizerEmail && it.title == createRequest.title })
            }
            if ("randonnée est enregistrée" in lower || "randonnée est créée ouverte" in lower) {
                val id = result as? UUID ?: error("L’identifiant UUID doit être retourné")
                val saved = doubles.repositories.findHike(id)
                assertNotNull(saved)
                assertEquals(createRequest.title, saved?.title)
                assertEquals(createRequest.description, saved?.description)
                assertEquals(createRequest.startsAt, saved?.startsAt)
                assertEquals(createRequest.registrationDeadline, saved?.registrationDeadline)
                assertEquals(HikeState.OPEN, saved?.state)
                assertEquals(createRequest.organizerEmail, saved?.changedBy)
            }
            if ("point de rencontre sélectionné est conservé" in lower) {
                val point = requireNotNull(createRequest.meetingPoint)
                assertEquals(point, doubles.repositories.findHike(result as UUID)?.meetingPoint)
            }
            if ("identifiant est retourné" in lower) assertTrue(result is UUID)
            if ("difficulté est celle du sentier" in lower) {
                val saved = hikes.single()
                val trail = doubles.repositories.findTrail(saved.trailId)
                assertEquals(TrailDifficulty.MODERATE, trail?.difficulty)
                assertEquals(trail?.startLocation, "Stationnement du parc")
            }
            if ("organisateur est consigné comme acteur" in lower) assertEquals(createRequest.organizerEmail, doubles.events.events.single().actorEmail)
        } else if (featureTag == "getHikerForUpdate") {
            val readRequest = request as GetHikerForUpdateRequest
            val stored = doubles.repositories.findHiker(readRequest.hikerEmail)
            val lower = statement.lowercase()
            if (failure != null) {
                assertEquals(hikerBeforeCommand, stored, "Une lecture refusée ne modifie pas le profil cible")
                assertNull(result, "Une lecture refusée ne retourne aucun renseignement privé")
            } else {
                val form = result as? HikerForUpdate ?: error("La consultation doit retourner le formulaire courant")
                assertEquals(hikerBeforeCommand?.email, form.email)
                assertEquals(hikerBeforeCommand?.details, form.details)
                assertEquals(hikerBeforeCommand?.membershipStatus, form.membershipStatus)
                assertEquals(hikerBeforeCommand?.organizerCertification, form.organizerCertification)
                assertEquals(hikerBeforeCommand, stored, "La consultation ne modifie aucune donnée")
                if ("certification d’organisateur est absente" in lower) assertNull(form.organizerCertification)
                if ("certification enregistrée avec son numéro" in lower) assertNotNull(form.organizerCertification)
            }
        } else if (featureTag == "updateHikerProfile") {
            val update = request as UpdateHikerProfileRequest
            val stored = doubles.repositories.findHiker(update.hikerEmail)
            val lower = statement.lowercase()
            if (failure != null) {
                assertEquals(hikerBeforeCommand, stored, "Une modification refusée doit conserver le profil")
            } else {
                assertEquals(update.details, stored?.details)
                assertEquals(hikerBeforeCommand?.membershipStatus, stored?.membershipStatus)
                assertEquals(hikerBeforeCommand?.organizerCertification, stored?.organizerCertification)
                if ("reste distinct du randonneur cible" in lower) assertNotEquals(update.actorEmail, update.hikerEmail)
            }
        } else if (featureTag == "updateMembershipStatus") {
            val update = request as UpdateMembershipStatusRequest
            val stored = doubles.repositories.findHiker(update.hikerEmail)
            if (failure != null) assertEquals(hikerBeforeCommand, stored)
            else {
                assertEquals(update.membershipStatus, stored?.membershipStatus)
                assertEquals(hikerBeforeCommand?.details, stored?.details)
                assertEquals(hikerBeforeCommand?.organizerCertification, stored?.organizerCertification)
            }
        } else if (featureTag == "registerOrganizerCertification") {
            val update = request as RegisterOrganizerCertificationRequest
            val stored = doubles.repositories.findHiker(update.hikerEmail)
            if (failure != null) assertEquals(hikerBeforeCommand, stored)
            else {
                val saved = stored?.organizerCertification
                assertEquals(update.certificateNumber.trim(), saved?.certificateNumber)
                assertEquals(update.issuedOn, saved?.issuedOn)
                assertEquals(update.expiresOn, saved?.expiresOn)
                assertEquals(update.organizerLevel, saved?.organizerLevel)
                assertEquals(hikerBeforeCommand?.details, stored?.details)
                assertEquals(hikerBeforeCommand?.membershipStatus, stored?.membershipStatus)
            }
        } else if (featureTag == "sendHikeReminder") {
            val deliveries = doubles.email.deliveries
            val lower = statement.lowercase()
            when {
                "chaque participant confirmé reçoit" in lower || "le rappel est envoyé à chaque participant confirmé" in lower -> {
                    assertEquals(listOf("confirmé@example.test"), deliveries.map { it.recipient })
                    assertTrue(deliveries.all { "2027-06-09" in it.body && "09:00" in it.body && "Sentier A" in it.body && "Stationnement du parc" in it.body })
                }
                "aucun inscrit en attente ou annulé ne reçoit" in lower -> assertTrue(deliveries.none { it.recipient in setOf("attente@example.test", "annule@example.test") })
                "ne comporte pas d’avertissement" in lower || "sans avertissement météorologique" in lower -> assertTrue(deliveries.all { "Avertissement météo" !in it.body })
                "contient un avertissement correspondant" in lower -> assertTrue(deliveries.single().body.contains("Avertissement météo"))
                "aucun courriel de rappel n’est envoyé" in lower || "aucun courriel n’est envoyé" in lower -> assertTrue(deliveries.isEmpty())
            }
        }
    }

    private fun assertBrowseFilterMatches(request: BrowseHikesRequest, result: HikeSummary) {
        request.trailName?.let { assertTrue(result.trail.name.contains(it, ignoreCase = true), "${result.trail.name} ne contient pas $it") }
        request.date?.let { assertEquals(it, result.startsAt.toLocalDate(), "Date inattendue pour ${result.title}") }
        request.difficulty?.let { assertEquals(it, result.trail.difficulty, "Difficulté inattendue pour ${result.title}") }
    }

    private fun buildRequest(): Any {
        val emails = EMAIL_REGEX.findAll(scenarioStatements.joinToString(" ")).map { it.value }.distinct().toList()
        val actor = doubles.authentication.authenticatedEmail ?: emails.firstOrNull() ?: "visiteur@example.test"
        val target = emails.lastOrNull() ?: actor
        val hikeId = UUID.nameUUIDFromBytes("$featureTag:${givenFacts.joinToString()}".toByteArray())
        val allText = scenarioStatements.joinToString(" ").lowercase()

        return when (featureTag) {
            "browseHikes" -> BrowseHikesRequest(
                trailName = Regex("sentier\\s+«([^»]+)»", RegexOption.IGNORE_CASE).find(actions.joinToString(" "))?.groupValues?.get(1)?.trim()
                    ?: Regex("nom du sentier et la valeur «([^»]+)»", RegexOption.IGNORE_CASE).find(actions.joinToString(" "))?.groupValues?.get(1)?.trim(),
                date = searchDate(actions.joinToString(" ")),
                difficulty = searchDifficulty(actions.joinToString(" ")),
                hikerEmail = when {
                    "sous l’identité" in allText || "sous l'identité" in allText -> emails.lastOrNull()
                    else -> doubles.authentication.authenticatedEmail
                },
            )
            "cancelHike" -> CancelHikeRequest(
                actor,
                hikeId,
                if (allText.contains("motif vide")) "" else quotedText(actions + givenFacts, "Sentier impraticable"),
            )
            "cancelSignUp" -> CancelSignUpRequest(
                if (actions.joinToString(" ").contains("inscription de")) emails.lastOrNull() ?: actor else actor,
                hikeId,
            )
            "closeHike" -> CloseHikeRequest(hikeId)
            "createHike" -> CreateHikeRequest(
                organizerEmail = actor,
                title = if (allText.contains("titre obligatoire est vide")) "" else createHikeFields["title"] ?: "Sortie du club",
                description = createHikeFields["description"] ?: "Randonnée du club",
                trailId = if (allText.contains("sentier n’existe pas")) "CCN-MISSING" else createHikeFields["trailId"] ?: "CCN-A",
                startsAt = createHikeFields["startsAt"]?.let(OffsetDateTime::parse)
                    ?: frenchDateTime(scenarioStatements.joinToString(" "), "15 juin") ?: START,
                expectedDuration = createHikeFields["expectedDuration"]?.let(Duration::parse) ?: Duration.ofHours(2),
                registrationDeadline = createHikeFields["registrationDeadline"]?.let(OffsetDateTime::parse)
                    ?: when {
                        allText.contains("précède de plus de deux semaines") -> START.minusDays(15)
                        allText.contains("postérieure au début") -> START.plusHours(1)
                        allText.contains("date limite est le 1 juin 2027") -> frenchDateTime(scenarioStatements.joinToString(" "), "1 juin") ?: START.minusDays(14)
                        else -> (frenchDateTime(scenarioStatements.joinToString(" "), "15 juin") ?: START).minusDays(1)
                    },
                capacity = createHikeFields["capacity"]?.toIntOrNull() ?: 10,
                meetingPoint = createHikeFields["latitude"]?.let {
                    ca.uottawa.seg3102.carhms.application.usecases.GeoPoint(it.toDouble(), createHikeFields.getValue("longitude").toDouble())
                },
            )
            "getHikerForUpdate" -> GetHikerForUpdateRequest(
                Regex("fournissant «([^»]+)» comme acteur", RegexOption.IGNORE_CASE).find(actions.joinToString(" "))?.groupValues?.get(1)?.trim() ?: actor,
                target,
            )
            "listMyRegistrations" -> ListMyRegistrationsRequest(
                if (actions.joinToString(" ").contains("inscriptions de")) emails.lastOrNull() ?: actor else actor,
            )
            "registerHiker" -> RegisterHikerRequest(
                email = emails.firstOrNull() ?: "lea@example.test",
                password = "Cairn-TDD-password-21",
                invitationCode = when {
                    allText.contains("code d’invitation invalide") -> Regex("INV-[A-Z0-9-]+", RegexOption.IGNORE_CASE).find(actions.joinToString(" "))?.value ?: "INV-CU2-INVALID"
                    else -> Regex("INV-[A-Z0-9-]+", RegexOption.IGNORE_CASE).find(scenarioStatements.joinToString(" "))?.value ?: "INV-CU2-VALID"
                },
                details = details(allText),
                liabilityWaiverAccepted = !allText.contains("décharge non acceptée"),
                legalGuardianName = Regex("Camille Martin", RegexOption.IGNORE_CASE)
                    .find(scenarioStatements.joinToString(" "))?.value,
            )
            "registerOrganizerCertification" -> RegisterOrganizerCertificationRequest(
                administratorEmail = actor,
                hikerEmail = target,
                certificateNumber = if (allText.contains("numéro vide")) "" else "CERT-2027-01",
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

    private fun details(text: String): HikerDetails {
        val age = Regex("âgé de (\\d+) ans").find(text)?.groupValues?.get(1)?.toIntOrNull()
        val emergencyContact = if ("sans nom ni téléphone pour son contact d’urgence" in text) {
            EmergencyContact("", "")
        } else {
            EmergencyContact("Camille Martin", "613-555-0141")
        }
        return HikerDetails(
            name = "Léa Martin",
            phoneNumber = if ("nouveau téléphone" in text) "613-555-0199" else "613-555-0140",
            homeAddress = "100, rue Principale, Ottawa",
            dateOfBirth = age?.let { LocalDate.of(2027, 6, 8).minusYears(it.toLong()) } ?: LocalDate.of(2001, 6, 10),
            emergencyContact = emergencyContact,
            skillLevel = when {
                "expert" in text -> SkillLevel.EXPERT
                "avancé" in text || "avance" in text -> SkillLevel.ADVANCED
                "intermédiaire" in text || "intermediaire" in text -> SkillLevel.INTERMEDIATE
                else -> SkillLevel.BEGINNER
            },
        )
    }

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
        Regex("«([^»]+)»").find(groups.joinToString(" "))?.groupValues?.get(1)?.trim() ?: fallback

    private fun searchDate(text: String): LocalDate? = Regex("20\\d{2}-\\d{2}-\\d{2}")
        .find(text)?.value?.let(LocalDate::parse)
        ?: Regex("(10|12) juin 2027", RegexOption.IGNORE_CASE).find(text)?.let {
            LocalDate.of(2027, 6, it.groupValues[1].toInt())
        }

    private fun frenchDateTime(text: String, dayAndMonth: String): OffsetDateTime? {
        return Regex("(\\d{1,2}) juin 2027 à (\\d{1,2}) heures", RegexOption.IGNORE_CASE)
            .findAll(text)
            .firstOrNull { "${it.groupValues[1]} juin" == dayAndMonth }
            ?.let { match ->
                LocalDate.of(2027, 6, match.groupValues[1].toInt())
                    .atTime(match.groupValues[2].toInt(), 0)
                    .atOffset(ZoneOffset.ofHours(-4))
            }
    }

    private fun searchDifficulty(text: String) = when {
        "très difficile" in text.lowercase() -> TrailDifficulty.VERY_DIFFICULT
        "difficile" in text.lowercase() -> TrailDifficulty.DIFFICULT
        "modérée" in text.lowercase() || "modere" in text.lowercase() -> TrailDifficulty.MODERATE
        "facile" in text.lowercase() -> TrailDifficulty.EASY
        else -> null
    }

    companion object {
        private val START = OffsetDateTime.parse("2027-06-10T09:00:00-04:00")
    }
}
