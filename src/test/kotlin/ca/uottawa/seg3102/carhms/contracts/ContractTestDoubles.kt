package ca.uottawa.seg3102.carhms.contracts

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue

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

internal class InMemoryRepositories {
    private val records = mutableMapOf<FixtureKind, MutableMap<String, FixtureRecord>>()

    fun save(record: FixtureRecord) {
        records.getOrPut(record.kind) { linkedMapOf() }[record.id] = record
    }

    fun find(record: FixtureRecord): FixtureRecord? = records[record.kind]?.get(record.id)

    fun all(kind: FixtureKind): List<FixtureRecord> = records[kind]?.values?.toList().orEmpty()
}

internal enum class ActorRole { VISITOR, HIKER, ORGANIZER, ADMINISTRATOR, SYSTEM }

internal class StubAuthenticationService {
    var authenticatedEmail: String? = null
        private set
    var role: ActorRole = ActorRole.VISITOR
        private set

    fun arrangeFrom(statement: String) {
        val text = statement.lowercase()
        val email = EMAIL_REGEX.find(statement)?.value
        when {
            "non authentifié" in text || "non authentifie" in text -> {
                authenticatedEmail = null
                role = ActorRole.VISITOR
            }
            "administrateur authentifié" in text || "administrateur authentifie" in text -> {
                authenticatedEmail = email ?: "admin@example.test"
                role = ActorRole.ADMINISTRATOR
            }
            "organisateur authentifié" in text || "organisateur authentifie" in text -> {
                authenticatedEmail = email ?: "organisateur@example.test"
                role = ActorRole.ORGANIZER
            }
            "randonneur authentifié" in text || "randonneur authentifie" in text -> {
                authenticatedEmail = email ?: "lea@example.test"
                role = ActorRole.HIKER
            }
            "utilisateur authentifié comme" in text || "utilisateur authentifie comme" in text -> {
                authenticatedEmail = email
                role = ActorRole.HIKER
            }
        }
    }

    fun isAuthenticatedAs(email: String): Boolean = authenticatedEmail == email
}

internal data class EmailDelivery(val recipient: String, val subject: String, val body: String)

internal class StubEmailService {
    val deliveries = mutableListOf<EmailDelivery>()

    fun send(recipient: String, subject: String, body: String) {
        deliveries += EmailDelivery(recipient, subject, body)
    }
}

internal data class WeatherForecast(val description: String)

internal class StubWeatherService {
    var available: Boolean = true
    var forecast: WeatherForecast? = null

    fun forecast(): WeatherForecast? = if (available) forecast else null
}

internal class RecordingEventEmitter {
    val events = mutableListOf<Any>()

    fun emit(event: Any) {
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

    fun assertFixtureWasStored(record: FixtureRecord) {
        assertNotNull(repositories.find(record))
        assertEquals(record, repositories.find(record))
        assertTrue(repositories.all(record.kind).contains(record))
    }

}
