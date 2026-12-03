package ca.uottawa.seg3102.carhms.infrastructure.persistence

import ca.uottawa.seg3102.carhms.application.dtos.RegistrationStatus
import ca.uottawa.seg3102.carhms.application.usecases.CommandRejectedException
import ca.uottawa.seg3102.carhms.application.usecases.HikeRecord
import ca.uottawa.seg3102.carhms.application.usecases.HikeRegistrationRecord
import ca.uottawa.seg3102.carhms.application.usecases.HikerRecord
import ca.uottawa.seg3102.carhms.application.usecases.HmsRepository
import ca.uottawa.seg3102.carhms.application.usecases.InvitationRecord
import jakarta.persistence.EntityManager
import jakarta.persistence.LockModeType
import org.springframework.stereotype.Component
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.transaction.support.TransactionTemplate
import java.util.UUID

@Component
internal class PostgresHmsRepository(
    private val entities: EntityManager,
    private val trailQueries: TrailQueries,
    private val hikeQueries: HikeQueries,
    private val registrationQueries: RegistrationQueries,
    transactionManager: PlatformTransactionManager,
) : HmsRepository {
    private val transactions = TransactionTemplate(transactionManager).apply {
        isolationLevel = TransactionDefinition.ISOLATION_READ_COMMITTED
    }

    override fun <T> transaction(action: () -> T): T =
        checkNotNull(transactions.execute { TransactionResult(action()) }).value

    override fun findHiker(email: String): HikerRecord? {
        val key = email.lowercase()
        if (inWriteTransaction()) {
            // This lock also covers a profile whose row has not been created yet.
            entities.createNativeQuery("select 1 from pg_advisory_xact_lock(hashtextextended(cast(:key as text), 0))")
                .setParameter("key", "car-hms:hiker:$key")
                .singleResult
        }
        return entities.find(HikerEntity::class.java, key)?.toRecord()
    }

    @Transactional
    override fun saveHiker(hiker: HikerRecord) {
        entities.merge(HikerEntity(hiker))
    }

    override fun findCredential(email: String): String? =
        entities.find(CredentialEntity::class.java, email.lowercase())?.passwordHash

    @Transactional
    override fun saveCredential(email: String, passwordHash: String) {
        entities.merge(CredentialEntity(email.lowercase(), passwordHash))
    }

    override fun findInvitation(code: String): InvitationRecord? =
        entities.find(InvitationEntity::class.java, code, readLock())?.let { InvitationRecord(it.code, it.consumedBy) }

    @Transactional
    override fun saveInvitation(invitation: InvitationRecord) {
        val existing = entities.find(InvitationEntity::class.java, invitation.code, LockModeType.PESSIMISTIC_WRITE)
        if (existing == null) {
            entities.persist(InvitationEntity(invitation.code, invitation.consumedBy?.lowercase()))
        } else {
            check(existing.consumedBy == invitation.consumedBy?.lowercase()) {
                "Pour consommer une invitation, utiliser consumeInvitation"
            }
        }
    }

    @Transactional
    override fun consumeInvitation(code: String, email: String) {
        val invitation = entities.find(InvitationEntity::class.java, code, LockModeType.PESSIMISTIC_WRITE)
        if (invitation == null || invitation.consumedBy != null) {
            throw CommandRejectedException("Le code d’invitation n’est plus disponible")
        }
        invitation.consumedBy = email.lowercase()
    }

    override fun findTrail(id: String) = entities.find(TrailEntity::class.java, id)?.toRecord()
    override fun findTrailByName(name: String) = trailQueries.findFirstByNameIgnoreCaseOrderByIdAsc(name)?.toRecord()
    override fun trails() = trailQueries.findAllByOrderByIdAsc().map(TrailEntity::toRecord)
    override fun findHike(id: UUID) = entities.find(HikeEntity::class.java, id, readLock())?.toRecord()
    override fun hikes() = hikeQueries.findAllByOrderByStartsAtAscIdAsc().map(HikeEntity::toRecord)

    @Transactional
    override fun saveHike(hike: HikeRecord) {
        entities.merge(HikeEntity(hike))
    }

    override fun registrationsForHike(hikeId: UUID) =
        registrationQueries.findById_HikeIdOrderByRegisteredAtAscQueueOrderAsc(hikeId).map(RegistrationEntity::toRecord)

    override fun registrationsForHiker(email: String) =
        registrationQueries.findById_HikerEmailOrderByRegisteredAtAscQueueOrderAsc(email.lowercase()).map(RegistrationEntity::toRecord)

    override fun findRegistration(hikeId: UUID, email: String) =
        entities.find(RegistrationEntity::class.java, RegistrationId(hikeId, email.lowercase()))?.toRecord()

    @Transactional
    override fun saveRegistration(registration: HikeRegistrationRecord) {
        val id = RegistrationId(registration.hikeId, registration.hikerEmail.lowercase())
        val existing = entities.find(RegistrationEntity::class.java, id)
        val rejoined = existing?.status == RegistrationStatus.CANCELLED && registration.status != RegistrationStatus.CANCELLED
        val order = if (existing == null || rejoined) {
            (entities.createNativeQuery("select nextval('registration_queue_order')").singleResult as Number).toLong()
        } else {
            existing.queueOrder
        }
        entities.merge(RegistrationEntity(registration, order))
    }

    private fun readLock() = if (inWriteTransaction()) LockModeType.PESSIMISTIC_WRITE else LockModeType.NONE

    private fun inWriteTransaction() =
        TransactionSynchronizationManager.isActualTransactionActive() &&
            !TransactionSynchronizationManager.isCurrentTransactionReadOnly()

    private data class TransactionResult<T>(val value: T)
}
