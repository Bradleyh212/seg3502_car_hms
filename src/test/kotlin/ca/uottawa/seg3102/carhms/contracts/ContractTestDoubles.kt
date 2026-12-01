package ca.uottawa.seg3102.carhms.contracts

import ca.uottawa.seg3102.carhms.application.dtos.MembershipStatus
import ca.uottawa.seg3102.carhms.application.dtos.RegistrationStatus
import ca.uottawa.seg3102.carhms.application.dtos.SkillLevel
import ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty
import ca.uottawa.seg3102.carhms.application.dtos.queries.EmergencyContact
import ca.uottawa.seg3102.carhms.application.dtos.queries.HikerDetails
import ca.uottawa.seg3102.carhms.application.dtos.results.OrganizerCertificationDetails
import ca.uottawa.seg3102.carhms.application.usecases.HikeRecord
import ca.uottawa.seg3102.carhms.application.usecases.HikeRegistrationRecord
import ca.uottawa.seg3102.carhms.application.usecases.HikeState
import ca.uottawa.seg3102.carhms.application.usecases.HikerRecord
import ca.uottawa.seg3102.carhms.application.usecases.HmsAuthentication
import ca.uottawa.seg3102.carhms.application.usecases.HmsEmailGateway
import ca.uottawa.seg3102.carhms.application.usecases.HmsEvent
import ca.uottawa.seg3102.carhms.application.usecases.HmsEventPublisher
import ca.uottawa.seg3102.carhms.application.usecases.HmsRepository
import ca.uottawa.seg3102.carhms.application.usecases.HmsRole
import ca.uottawa.seg3102.carhms.application.usecases.HmsWeatherGateway
import ca.uottawa.seg3102.carhms.application.usecases.InvitationRecord
import ca.uottawa.seg3102.carhms.application.usecases.TrailRecord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import java.security.MessageDigest
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

internal val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")

internal enum class FixtureKind { HIKER, HIKE, TRAIL, REGISTRATION, INVITATION, OTHER }

internal data class FixtureRecord(val id: String, val kind: FixtureKind, val statement: String)

internal class StubFactories {
    private var nextId = 0

    fun fromGiven(statement: String): FixtureRecord {
        val text = statement.lowercase()
        val kind = when {
            "invitation" in text || "code d’invitation" in text -> FixtureKind.INVITATION
            "sentier" in text -> FixtureKind.TRAIL
            "inscription" in text -> FixtureKind.REGISTRATION
            "randonnée" in text -> FixtureKind.HIKE
            "randonneur" in text || "organisateur" in text || "visiteur" in text || "courriel" in text -> FixtureKind.HIKER
            else -> FixtureKind.OTHER
        }
        return FixtureRecord("fixture-${++nextId}", kind, statement)
    }
}

internal class InMemoryRepositories : HmsRepository {
    private val records = mutableMapOf<FixtureKind, MutableMap<String, FixtureRecord>>()
    private val hikers = linkedMapOf<String, HikerRecord>()
    private val credentials = linkedMapOf<String, String>()
    private val invitations = linkedMapOf<String, InvitationRecord>()
    private val trailsById = linkedMapOf<String, TrailRecord>()
    private val hikesById = linkedMapOf<UUID, HikeRecord>()
    private val registrationsByKey = linkedMapOf<Pair<UUID, String>, HikeRegistrationRecord>()

    fun save(record: FixtureRecord) {
        records.getOrPut(record.kind) { linkedMapOf() }[record.id] = record
    }

    fun find(record: FixtureRecord): FixtureRecord? = records[record.kind]?.get(record.id)

    fun all(kind: FixtureKind): List<FixtureRecord> = records[kind]?.values?.toList().orEmpty()

    override fun findHiker(email: String): HikerRecord? = hikers[email.lowercase()]
    override fun saveHiker(hiker: HikerRecord) { hikers[hiker.email.lowercase()] = hiker }
    override fun findCredential(email: String): String? = credentials[email.lowercase()]
    override fun saveCredential(email: String, passwordHash: String) { credentials[email.lowercase()] = passwordHash }
    override fun findInvitation(code: String): InvitationRecord? = invitations[code]
    override fun saveInvitation(invitation: InvitationRecord) { invitations[invitation.code] = invitation }
    override fun consumeInvitation(code: String, email: String) {
        val invitation = invitations[code] ?: error("Invitation absente: $code")
        check(invitation.consumedBy == null) { "Invitation déjà consommée: $code" }
        invitations[code] = invitation.copy(consumedBy = email.lowercase())
    }
    override fun findTrail(id: String): TrailRecord? = trailsById[id]
    override fun findTrailByName(name: String): TrailRecord? = trailsById.values.firstOrNull { it.name.equals(name, true) }
    override fun trails(): List<TrailRecord> = trailsById.values.toList()
    fun saveTrailIfMissing(trail: TrailRecord) { trailsById.putIfAbsent(trail.id, trail) }
    fun saveTrailRecord(trail: TrailRecord) { trailsById[trail.id] = trail }
    override fun findHike(id: UUID): HikeRecord? = hikesById[id]
    override fun hikes(): List<HikeRecord> = hikesById.values.toList()
    override fun saveHike(hike: HikeRecord) { hikesById[hike.id] = hike }
    override fun registrationsForHike(hikeId: UUID): List<HikeRegistrationRecord> = registrationsByKey.values.filter { it.hikeId == hikeId }
    override fun registrationsForHiker(email: String): List<HikeRegistrationRecord> = registrationsByKey.values.filter { it.hikerEmail.equals(email, true) }
    override fun findRegistration(hikeId: UUID, email: String): HikeRegistrationRecord? = registrationsByKey[hikeId to email.lowercase()]
    override fun saveRegistration(registration: HikeRegistrationRecord) {
        registrationsByKey[registration.hikeId to registration.hikerEmail.lowercase()] = registration
    }

    override fun <T> transaction(action: () -> T): T {
        val hikerSnapshot = hikers.toMap()
        val credentialSnapshot = credentials.toMap()
        val invitationSnapshot = invitations.toMap()
        val hikeSnapshot = hikesById.toMap()
        val registrationSnapshot = registrationsByKey.toMap()
        try {
            return action()
        } catch (failure: Throwable) {
            hikers.clear(); hikers.putAll(hikerSnapshot)
            credentials.clear(); credentials.putAll(credentialSnapshot)
            invitations.clear(); invitations.putAll(invitationSnapshot)
            hikesById.clear(); hikesById.putAll(hikeSnapshot)
            registrationsByKey.clear(); registrationsByKey.putAll(registrationSnapshot)
            throw failure
        }
    }
}

internal class StubAuthenticationService : HmsAuthentication {
    var authenticatedEmail: String? = null
        private set
    var role: HmsRole? = null
        private set

    fun arrangeFrom(statement: String) {
        val text = statement.lowercase()
        val email = EMAIL_REGEX.find(statement)?.value
        when {
            "non authentifié" in text || "non authentifie" in text -> {
                authenticatedEmail = null
                role = null
            }
            "exécution interne autorisée" in text || "exécution interne" in text -> {
                authenticatedEmail = "system@car-hms.internal"
                role = HmsRole.SYSTEM
            }
            "administrateur authentifié" in text || "administrateur authentifie" in text -> {
                authenticatedEmail = email ?: "admin@example.test"
                role = HmsRole.ADMINISTRATOR
            }
            "organisateur authentifié" in text || "organisateur authentifie" in text -> {
                authenticatedEmail = email ?: "organisateur@example.test"
                role = HmsRole.ORGANIZER
            }
            "randonneur" in text && ("authentifié" in text || "authentifie" in text) -> {
                authenticatedEmail = email ?: "lea@example.test"
                role = HmsRole.HIKER
            }
            "utilisateur authentifié comme" in text || "utilisateur authentifie comme" in text -> {
                authenticatedEmail = email
                role = HmsRole.HIKER
            }
        }
    }

    override fun authenticatedEmail(): String? = authenticatedEmail
    override fun roles(email: String): Set<HmsRole> = if (email.equals(authenticatedEmail, true)) setOfNotNull(role) else emptySet()
    override fun preparePassword(email: String, password: String): String {
        require(password.length >= 12) { "Le mot de passe doit contenir au moins 12 caractères" }
        val digest = MessageDigest.getInstance("SHA-256").digest(password.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
    fun isAuthenticatedAs(email: String): Boolean = authenticatedEmail == email
}

internal data class EmailDelivery(val recipient: String, val subject: String, val body: String)

internal class StubEmailService : HmsEmailGateway {
    val deliveries = mutableListOf<EmailDelivery>()

    override fun send(recipient: String, subject: String, body: String) {
        deliveries += EmailDelivery(recipient, subject, body)
    }
}

internal data class WeatherForecast(val description: String)

internal class StubWeatherService : HmsWeatherGateway {
    var available: Boolean = true
    var forecast: WeatherForecast? = null

    fun forecast(): WeatherForecast? = if (available) forecast else null
    override fun forecast(trailId: String, date: LocalDate): String? = forecast()?.description
}

internal class RecordingEventEmitter : HmsEventPublisher {
    val events = mutableListOf<HmsEvent>()

    override fun publish(event: HmsEvent) {
        events += event
    }
}

/** Fake transaction snapshots all three writes and restores all of them on failure. */
internal class StubHikerRegistrationTransaction {
    val profiles = linkedMapOf<String, String>()
    val credentials = linkedMapOf<String, String>()
    val consumedInvitations = linkedMapOf<String, String>()
    var rollbackCount: Int = 0
        private set

    fun registerAtomically(email: String, profile: String, passwordHash: String, invitationCode: String, failAfterProfile: Boolean = false) {
        val profileSnapshot = profiles.toMap()
        val credentialSnapshot = credentials.toMap()
        val invitationSnapshot = consumedInvitations.toMap()
        try {
            profiles[email] = profile
            if (failAfterProfile) error("Échec simulé après l’écriture du profil")
            credentials[email] = passwordHash
            consumedInvitations[invitationCode] = email
        } catch (failure: RuntimeException) {
            profiles.clear()
            profiles.putAll(profileSnapshot)
            credentials.clear()
            credentials.putAll(credentialSnapshot)
            consumedInvitations.clear()
            consumedInvitations.putAll(invitationSnapshot)
            rollbackCount++
            throw failure
        }
    }
}

internal class ContractTestDoubles {
    val factories = StubFactories()
    val repositories = InMemoryRepositories()
    val authentication = StubAuthenticationService()
    val email = StubEmailService()
    val weather = StubWeatherService()
    val events = RecordingEventEmitter()
    val hikerRegistrationTransaction = StubHikerRegistrationTransaction()

    fun arrangeRegistrationFixture(statement: String) {
        val invitationCode = Regex("INV-[A-Z0-9-]+", RegexOption.IGNORE_CASE).find(statement)?.value
        if ("invitation" in statement.lowercase() && "valide" in statement.lowercase()) {
            repositories.saveInvitation(InvitationRecord(invitationCode ?: "INV-CU2-VALID"))
        } else if ("demande d’enregistrement" in statement.lowercase() || "demande d'enregistrement" in statement.lowercase()) {
            repositories.saveInvitation(InvitationRecord("INV-CU2-VALID"))
        }
        if ("randonneur enregistré sous" in statement.lowercase()) {
            val email = EMAIL_REGEX.find(statement)?.value ?: error("Le scénario d’adresse déjà inscrite doit fournir un courriel")
            ensureHiker(email, SkillLevel.BEGINNER)
            repositories.saveInvitation(InvitationRecord("INV-CU2-VALID"))
        }
    }

    fun arrangeSignUpFixture(facts: List<String>, actorEmail: String?, hikeId: UUID) {
        val text = facts.joinToString(" ").lowercase()
        val email = actorEmail ?: "lea@example.test"
        val skill = when {
            "expert" in text -> SkillLevel.EXPERT
            "avancé" in text || "avance" in text -> SkillLevel.ADVANCED
            "intermédiaire" in text || "intermediaire" in text -> SkillLevel.INTERMEDIATE
            else -> SkillLevel.BEGINNER
        }
        val membership = when {
            "suspendue" in text || "suspendu" in text -> MembershipStatus.SUSPENDED
            "expirée" in text || "expiré" in text -> MembershipStatus.EXPIRED
            else -> MembershipStatus.ACTIVE
        }
        repositories.saveHiker(HikerRecord(email, memberDetails(skill), membership))

        val difficulty = when {
            "très difficile" in text -> TrailDifficulty.VERY_DIFFICULT
            "difficile" in text -> TrailDifficulty.DIFFICULT
            "modérée" in text || "modéré" in text -> TrailDifficulty.MODERATE
            else -> TrailDifficulty.EASY
        }
        repositories.saveTrailRecord(TrailRecord("CCN-A", "Sentier A", difficulty, "Stationnement du parc"))
        val state = when {
            "annulée" in text || "annulé" in text -> HikeState.CANCELLED
            "fermée" in text || "fermé" in text -> HikeState.CLOSED
            "complète" in text || "complet" in text -> HikeState.FULL
            else -> HikeState.OPEN
        }
        val deadline = if ("date limite est passée" in text || "date limite est passée depuis" in text) {
            OffsetDateTime.parse("2027-06-07T18:00:00-04:00")
        } else {
            OffsetDateTime.parse("2027-06-09T18:00:00-04:00")
        }
        val capacity = when {
            "deux places restantes" in text -> 3
            "une seule place" in text -> 1
            state == HikeState.FULL -> 1
            else -> 10
        }
        repositories.saveHike(
            HikeRecord(
                id = hikeId,
                title = "Randonnée test",
                description = "Sortie de test",
                trailId = "CCN-A",
                organizerEmail = "organisateur@example.test",
                startsAt = OffsetDateTime.parse("2027-06-10T09:00:00-04:00"),
                expectedDuration = Duration.ofHours(2),
                registrationDeadline = deadline,
                capacity = capacity,
                state = state,
            ),
        )

        if ("deux places restantes" in text) {
            repositories.saveRegistration(
                HikeRegistrationRecord(hikeId, "participant@example.test", OffsetDateTime.parse("2027-06-07T10:00:00-04:00"), RegistrationStatus.CONFIRMED),
            )
        }
        if (state == HikeState.FULL) {
            repositories.saveRegistration(
                HikeRegistrationRecord(hikeId, "participant@example.test", OffsetDateTime.parse("2027-06-07T10:00:00-04:00"), RegistrationStatus.CONFIRMED),
            )
        }
        if ("inscriptions sont déjà en attente" in text) {
            val emails = listOf("attente-1@example.test", "attente-2@example.test")
            emails.forEachIndexed { index, waitingEmail ->
                repositories.saveRegistration(
                    HikeRegistrationRecord(
                        hikeId,
                        waitingEmail,
                        OffsetDateTime.parse("2027-06-07T11:00:00-04:00").plusMinutes(index.toLong()),
                        RegistrationStatus.WAITLISTED,
                    ),
                )
            }
        }
    }

    fun arrangeCancelHikeFixture(facts: List<String>, actorEmail: String?, hikeId: UUID) {
        val text = facts.joinToString(" ").lowercase()
        val actor = actorEmail ?: "organisateur@example.test"
        val owner = if ("ni responsable" in text) "responsable@example.test"
        else if (HmsRole.ORGANIZER in authentication.roles(actor)) actor
        else "responsable@example.test"
        ensureHiker(actor, SkillLevel.EXPERT, if (actor == owner || HmsRole.ORGANIZER in authentication.roles(actor)) TrailDifficulty.VERY_DIFFICULT else null)
        ensureHiker(owner, SkillLevel.EXPERT, TrailDifficulty.VERY_DIFFICULT)
        val state = if ("randonnée fermée" in text || "fermée avant son début" in text) HikeState.CLOSED else HikeState.OPEN
        val startsAt = if ("déjà commencé" in text) {
            OffsetDateTime.parse("2027-06-07T09:00:00-04:00")
        } else {
            OffsetDateTime.parse("2027-06-10T09:00:00-04:00")
        }
        repositories.saveTrailRecord(TrailRecord("CCN-A", "Sentier A", TrailDifficulty.MODERATE, "Départ du sentier"))
        repositories.saveHike(
            HikeRecord(
                hikeId, "Randonnée test", "Sortie de test", "CCN-A", owner, startsAt, Duration.ofHours(2),
                OffsetDateTime.parse("2027-06-09T18:00:00-04:00"), 10, state,
            ),
        )
        if ("inscriptions confirmées, en attente et déjà annulées" in text) {
            val entries = listOf(
                "confirmé@example.test" to RegistrationStatus.CONFIRMED,
                "attente@example.test" to RegistrationStatus.WAITLISTED,
                "annule@example.test" to RegistrationStatus.CANCELLED,
            )
            entries.forEachIndexed { index, (email, status) ->
                repositories.saveRegistration(
                    HikeRegistrationRecord(hikeId, email, OffsetDateTime.parse("2027-06-07T10:00:00-04:00").plusMinutes(index.toLong()), status),
                )
            }
        }
    }

    fun arrangeCancelSignUpFixture(facts: List<String>, actorEmail: String?, hikeId: UUID) {
        val text = facts.joinToString(" ").lowercase()
        val actor = actorEmail ?: "lea@example.test"
        ensureHiker(actor, SkillLevel.BEGINNER)
        val state = if ("randonnée complète" in text || "randonnée complète" in text) HikeState.FULL else HikeState.OPEN
        val deadline = if ("date limite" in text && "passée" in text) {
            OffsetDateTime.parse("2027-06-07T18:00:00-04:00")
        } else OffsetDateTime.parse("2027-06-09T18:00:00-04:00")
        repositories.saveTrailRecord(TrailRecord("CCN-A", "Sentier A", TrailDifficulty.EASY, "Départ du sentier"))
        repositories.saveHike(HikeRecord(
            hikeId, "Randonnée test", "Sortie de test", "CCN-A", "organisateur@example.test",
            OffsetDateTime.parse("2027-06-10T09:00:00-04:00"), Duration.ofHours(2), deadline,
            if (state == HikeState.FULL) 1 else 4, state,
        ))

        val status = when {
            "inscription annulée" in text || "inscription annulée" in text -> RegistrationStatus.CANCELLED
            "liste d’attente" in text || "liste d'attente" in text -> RegistrationStatus.WAITLISTED
            "inscrit avec confirmation" in text || "inscription confirmée" in text -> RegistrationStatus.CONFIRMED
            else -> null
        }
        status?.let {
            repositories.saveRegistration(HikeRegistrationRecord(
                hikeId, actor, OffsetDateTime.parse("2027-06-07T10:00:00-04:00"), it,
            ))
        }
        if (state == HikeState.FULL && status != RegistrationStatus.CONFIRMED) {
            repositories.saveRegistration(HikeRegistrationRecord(
                hikeId, "participant@example.test", OffsetDateTime.parse("2027-06-07T10:00:00-04:00"), RegistrationStatus.CONFIRMED,
            ))
        }
        val queueEmails = EMAIL_REGEX.findAll(facts.joinToString(" ")).map { it.value }
            .filter { it != actor && it != "lea@example.test" }
            .distinct().toList()
        queueEmails.forEachIndexed { index, waitingEmail ->
            repositories.saveRegistration(HikeRegistrationRecord(
                hikeId, waitingEmail, OffsetDateTime.parse("2027-06-07T11:00:00-04:00").plusMinutes(index.toLong()), RegistrationStatus.WAITLISTED,
            ))
        }
        if ("inscription de «autre@example.test»" in text || "inscription de « autre@example.test »" in text ||
            "inscription confirmée appartient à «autre@example.test»" in text
        ) {
            ensureHiker("autre@example.test", SkillLevel.BEGINNER)
            repositories.saveRegistration(HikeRegistrationRecord(
                hikeId, "autre@example.test", OffsetDateTime.parse("2027-06-07T10:30:00-04:00"), RegistrationStatus.CONFIRMED,
            ))
        }
    }

    fun arrangeListRegistrationsFixture(facts: List<String>, actorEmail: String?, id: UUID) {
        val text = facts.joinToString(" ").lowercase()
        val actor = actorEmail ?: "lea@example.test"
        ensureHiker(actor, SkillLevel.BEGINNER)
        val deadline = if ("date limite est passée" in text) OffsetDateTime.parse("2027-06-07T18:00:00-04:00")
        else OffsetDateTime.parse("2027-06-09T18:00:00-04:00")
        repositories.saveTrailRecord(TrailRecord("CCN-A", "Sentier A", TrailDifficulty.EASY, "Départ du sentier"))
        fun saveHike(hikeId: UUID, title: String) = repositories.saveHike(HikeRecord(
            hikeId, title, "Sortie de test", "CCN-A", "organisateur@example.test",
            OffsetDateTime.parse("2027-06-10T09:00:00-04:00"), Duration.ofHours(2), deadline, 4,
            if ("fermée" in text) HikeState.CLOSED else HikeState.OPEN,
        ))
        val id2 = UUID.nameUUIDFromBytes("$id:second".toByteArray())
        saveHike(id, "Randonnée A")
        saveHike(id2, "Randonnée B")
        when {
            "inscription confirmée et une inscription en attente" in text -> {
                repositories.saveRegistration(HikeRegistrationRecord(id, actor, OffsetDateTime.parse("2027-06-07T10:00:00-04:00"), RegistrationStatus.CONFIRMED))
                repositories.saveRegistration(HikeRegistrationRecord(id2, actor, OffsetDateTime.parse("2027-06-07T11:00:00-04:00"), RegistrationStatus.WAITLISTED))
                ensureHiker("autre@example.test", SkillLevel.BEGINNER)
                repositories.saveRegistration(HikeRegistrationRecord(id2, "autre@example.test", OffsetDateTime.parse("2027-06-07T12:00:00-04:00"), RegistrationStatus.CONFIRMED))
            }
            "inscription annulée" in text -> repositories.saveRegistration(HikeRegistrationRecord(id, actor, OffsetDateTime.parse("2027-06-07T10:00:00-04:00"), RegistrationStatus.CANCELLED))
            "date limite est passée" in text -> repositories.saveRegistration(HikeRegistrationRecord(id, actor, OffsetDateTime.parse("2027-06-07T10:00:00-04:00"), RegistrationStatus.CONFIRMED))
            "sans inscription" !in text && "sans authentification" !in text -> Unit
        }
        if ("possède des inscriptions enregistrées" in text) {
            ensureHiker("autre@example.test", SkillLevel.BEGINNER)
            repositories.saveRegistration(HikeRegistrationRecord(id2, "autre@example.test", OffsetDateTime.parse("2027-06-07T12:00:00-04:00"), RegistrationStatus.CONFIRMED))
        }
    }

    fun arrangeCloseHikeFixture(facts: List<String>, hikeId: UUID) {
        val text = facts.joinToString(" ").lowercase()
        val state = if ("randonnée complète" in text) HikeState.FULL else HikeState.OPEN
        val deadline = if ("date limite est passée" in text || "après sa date limite" in text) {
            OffsetDateTime.parse("2027-06-07T18:00:00-04:00")
        } else OffsetDateTime.parse("2027-06-09T18:00:00-04:00")
        repositories.saveTrailRecord(TrailRecord("CCN-A", "Sentier A", TrailDifficulty.EASY, "Départ du sentier"))
        repositories.saveHike(HikeRecord(
            hikeId, "Randonnée test", "Sortie de test", "CCN-A", "organisateur@example.test",
            OffsetDateTime.parse("2027-06-10T09:00:00-04:00"), Duration.ofHours(2), deadline,
            2, state,
        ))
        if ("inscriptions confirmées et en attente" in text) {
            repositories.saveRegistration(HikeRegistrationRecord(hikeId, "confirmé@example.test", OffsetDateTime.parse("2027-06-07T10:00:00-04:00"), RegistrationStatus.CONFIRMED))
            repositories.saveRegistration(HikeRegistrationRecord(hikeId, "attente@example.test", OffsetDateTime.parse("2027-06-07T11:00:00-04:00"), RegistrationStatus.WAITLISTED))
        }
    }

    fun arrangeCreateHikeFixture(facts: List<String>, actorEmail: String?) {
        val text = facts.joinToString(" ").lowercase()
        val actor = actorEmail ?: "organisateur@example.test"
        val issueDate = if ("pas encore valide" in text) LocalDate.of(2027, 6, 11) else LocalDate.of(2027, 1, 1)
        val expiryDate = when {
            "expire avant" in text -> LocalDate.of(2027, 6, 9)
            "expire le 10 juin 2027" in text || "expire le jour de la randonnée" in text -> LocalDate.of(2027, 6, 10)
            else -> LocalDate.of(2027, 12, 31)
        }
        val organizerLevel = if ("niveau d’organisateur est inférieur" in text) TrailDifficulty.EASY else TrailDifficulty.MODERATE
        val certification = OrganizerCertificationDetails("CERT-ORG-1", issueDate, expiryDate, organizerLevel)
        repositories.saveHiker(HikerRecord(actor, memberDetails(SkillLevel.EXPERT), MembershipStatus.ACTIVE, organizerCertification = certification))

        if ("le sentier n’existe pas" in text) return
        val difficulty = if ("niveau d’organisateur est inférieur" in text) TrailDifficulty.DIFFICULT else TrailDifficulty.MODERATE
        val seasonCloses = if ("hors de la saison" in text) LocalDate.of(2027, 5, 31) else LocalDate.of(2027, 11, 1)
        repositories.saveTrailRecord(
            TrailRecord(
                "CCN-A", "Sentier A", difficulty, "Stationnement du parc",
                isInCapitalRegion = "hors de la région" !in text,
                allowsHiking = "randonnée est interdite" !in text,
                seasonOpens = LocalDate.of(2027, 4, 1),
                seasonCloses = seasonCloses,
            ),
        )
    }

    fun arrangeHikerUpdateFixture(featureTag: String, facts: List<String>, actorEmail: String?) {
        val text = facts.joinToString(" ").lowercase()
        val actor = actorEmail ?: "lea@example.test"
        val emails = EMAIL_REGEX.findAll(facts.joinToString(" ")).map { it.value }.distinct().toList()
        val target = emails.lastOrNull() ?: actor
        ensureHiker(actor, SkillLevel.BEGINNER)
        ensureHiker(target, SkillLevel.BEGINNER)

        val hasCertification = "certification enregistrée" in text || "certification complète" in text || "certification d’organisateur" in text
        if (hasCertification && "sans certification" !in text) {
            val expired = "date d’expiration est passée" in text || "certification expirée" in text
            val certificate = OrganizerCertificationDetails(
                "CERT-UPDATE-1",
                LocalDate.of(2025, 1, 1),
                if (expired) LocalDate.of(2026, 12, 31) else LocalDate.of(2027, 12, 31),
                TrailDifficulty.DIFFICULT,
            )
            val current = repositories.findHiker(target) ?: error("Le profil cible doit exister")
            repositories.saveHiker(current.copy(organizerCertification = certificate))
        }
        if (featureTag == "registerOrganizerCertification" && "randonneur existant sans certification" in text) {
            val current = repositories.findHiker(target) ?: error("Le profil cible doit exister")
            repositories.saveHiker(current.copy(organizerCertification = null))
        }
    }

    fun arrangeReminderFixture(facts: List<String>, hikeId: UUID) {
        val text = facts.joinToString(" ").lowercase()
        repositories.saveTrailRecord(TrailRecord("CCN-A", "Sentier A", TrailDifficulty.MODERATE, "Stationnement du parc"))
        repositories.saveHike(HikeRecord(
            hikeId, "Randonnée test", "Sortie de test", "CCN-A", "organisateur@example.test",
            OffsetDateTime.parse("2027-06-09T09:00:00-04:00"), Duration.ofHours(2),
            OffsetDateTime.parse("2027-06-08T18:00:00-04:00"), 10,
            if ("non annulée" in text) HikeState.OPEN else HikeState.OPEN,
        ))
        if ("participants confirmés" in text || "inscriptions confirmées, en attente et annulées" in text) {
            repositories.saveRegistration(HikeRegistrationRecord(hikeId, "confirmé@example.test", OffsetDateTime.parse("2027-06-07T10:00:00-04:00"), RegistrationStatus.CONFIRMED))
        }
        if ("en attente" in text) {
            repositories.saveRegistration(HikeRegistrationRecord(hikeId, "attente@example.test", OffsetDateTime.parse("2027-06-07T11:00:00-04:00"), RegistrationStatus.WAITLISTED))
        }
        if ("annulées" in text) {
            repositories.saveRegistration(HikeRegistrationRecord(hikeId, "annule@example.test", OffsetDateTime.parse("2027-06-07T12:00:00-04:00"), RegistrationStatus.CANCELLED))
        }
    }

    private fun memberDetails(skill: SkillLevel) = HikerDetails(
        "Léa Martin", "613-555-0140", "100, rue Principale, Ottawa", LocalDate.of(1990, 1, 1),
        EmergencyContact("Camille Martin", "613-555-0141"), skill,
    )

    fun arrangeBrowseFixture(statement: String) {
        val lower = statement.lowercase()
        ensureHiker("organisateur@example.test", SkillLevel.EXPERT, TrailDifficulty.VERY_DIFFICULT)

        if ("ouverte le 12 juin 2027" in lower) {
            browseHike("open-june-12", "Sentier B", TrailDifficulty.MODERATE, LocalDate.of(2027, 6, 12))
            browseHike("open-june-10", "Sentier A", TrailDifficulty.EASY, LocalDate.of(2027, 6, 10))
        }
        if ("randonnées complète, fermée et annulée" in lower) {
            browseHike("full", "Sentier complet", TrailDifficulty.EASY, LocalDate.of(2027, 6, 11), HikeState.FULL)
            browseHike("closed", "Sentier fermé", TrailDifficulty.EASY, LocalDate.of(2027, 6, 13), HikeState.CLOSED)
            browseHike("cancelled", "Sentier annulé", TrailDifficulty.EASY, LocalDate.of(2027, 6, 14), HikeState.CANCELLED)
        }
        Regex("dont une seule correspond au critère (.+) de valeur (.+)").find(statement)?.let { match ->
            val criterion = match.groupValues[1].lowercase()
            val value = match.groupValues[2].trim().removeSurrounding("«", "»")
            val targetDate = if (criterion == "date") LocalDate.parse(value) else LocalDate.of(2027, 6, 10)
            val targetDifficulty = if (criterion == "difficulté") browseDifficulty(value) else TrailDifficulty.EASY
            val targetTrail = if (criterion == "nom du sentier") value else "Sentier A"
            browseHike("criterion-match", targetTrail, targetDifficulty, targetDate)
            browseHike(
                "criterion-other",
                if (criterion == "nom du sentier") "Sentier différent" else "Sentier B",
                if (criterion == "difficulté") TrailDifficulty.VERY_DIFFICULT else TrailDifficulty.MODERATE,
                if (criterion == "date") targetDate.plusDays(1) else LocalDate.of(2027, 6, 12),
            )
        }
        if ("plusieurs randonnées ouvertes" in lower) {
            browseHike("combined-match", "Sentier A", TrailDifficulty.EASY, LocalDate.of(2027, 6, 10))
            browseHike("combined-other", "Sentier B", TrailDifficulty.MODERATE, LocalDate.of(2027, 6, 12))
        }
        if ("trois randonnées ouvertes" in lower) {
            ensureHiker("lea@example.test", SkillLevel.BEGINNER)
            browseHike("skill-easy", "Facile", TrailDifficulty.EASY, LocalDate.of(2027, 6, 10))
            browseHike("skill-moderate", "Modéré", TrailDifficulty.MODERATE, LocalDate.of(2027, 6, 11))
            browseHike("skill-hard", "Très difficile", TrailDifficulty.VERY_DIFFICULT, LocalDate.of(2027, 6, 12))
        }
        if ("sous l’identité" in lower || "sous l'identité" in lower) {
            browseHike("personalized-private", "Sentier privé", TrailDifficulty.EASY, LocalDate.of(2027, 6, 10))
        }
    }

    fun ensureHiker(email: String, skill: SkillLevel, organizerLevel: TrailDifficulty? = null) {
        if (repositories.findHiker(email) != null) return
        val details = HikerDetails(
            name = if (organizerLevel != null) "Organisateur" else "Léa Martin",
            phoneNumber = "613-555-0140",
            homeAddress = "100, rue Principale, Ottawa",
            dateOfBirth = LocalDate.of(1990, 1, 1),
            emergencyContact = EmergencyContact("Camille Martin", "613-555-0141"),
            skillLevel = skill,
        )
        val certification = organizerLevel?.let {
            OrganizerCertificationDetails("CERT-ORG-1", LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31), it)
        }
        repositories.saveHiker(HikerRecord(email, details, MembershipStatus.ACTIVE, organizerCertification = certification))
    }

    private fun browseHike(key: String, trailName: String, difficulty: TrailDifficulty, date: LocalDate, state: HikeState = HikeState.OPEN) {
        ensureHiker("organisateur@example.test", SkillLevel.EXPERT, TrailDifficulty.VERY_DIFFICULT)
        val trailId = "TR-${trailName.lowercase().replace(' ', '-')}"
        repositories.saveTrailIfMissing(TrailRecord(trailId, trailName, difficulty, "Départ $trailName"))
        repositories.saveHike(
            HikeRecord(
                id = UUID.nameUUIDFromBytes(key.toByteArray()),
                title = "Randonnée $trailName",
                description = "Description de $trailName",
                trailId = trailId,
                organizerEmail = "organisateur@example.test",
                startsAt = date.atTime(9, 0).atOffset(ZoneOffset.ofHours(-4)),
                expectedDuration = Duration.ofHours(2),
                registrationDeadline = date.minusDays(1).atTime(18, 0).atOffset(ZoneOffset.ofHours(-4)),
                capacity = 8,
                state = state,
            ),
        )
    }

    private fun browseDifficulty(value: String): TrailDifficulty = when (value.lowercase()) {
        "facile" -> TrailDifficulty.EASY
        "modérée", "modere" -> TrailDifficulty.MODERATE
        "difficile" -> TrailDifficulty.DIFFICULT
        else -> TrailDifficulty.VERY_DIFFICULT
    }

    fun assertFixtureWasStored(record: FixtureRecord) {
        assertNotNull(repositories.find(record))
        assertEquals(record, repositories.find(record))
        assertTrue(repositories.all(record.kind).contains(record))
    }

}
