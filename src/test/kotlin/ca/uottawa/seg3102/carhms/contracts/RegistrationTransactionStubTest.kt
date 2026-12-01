package ca.uottawa.seg3102.carhms.contracts

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class RegistrationTransactionStubTest {
    @Test
    fun `la transaction retire le profil partiel si une écriture échoue`() {
        val transaction = StubHikerRegistrationTransaction()

        assertThrows(IllegalStateException::class.java) {
            transaction.registerAtomically(
                email = "lea@example.test",
                profile = "profil",
                passwordHash = "empreinte",
                invitationCode = "INV-1",
                failAfterProfile = true,
            )
        }

        assertEquals(emptyMap<String, String>(), transaction.profiles)
        assertEquals(emptyMap<String, String>(), transaction.credentials)
        assertEquals(emptyMap<String, String>(), transaction.consumedInvitations)
        assertEquals(1, transaction.rollbackCount)
    }
}
