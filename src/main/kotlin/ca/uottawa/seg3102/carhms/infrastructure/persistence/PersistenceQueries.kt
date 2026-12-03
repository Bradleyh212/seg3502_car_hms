package ca.uottawa.seg3102.carhms.infrastructure.persistence

import org.springframework.data.repository.Repository
import java.util.UUID

internal interface TrailQueries : Repository<TrailEntity, String> {
    fun findFirstByNameIgnoreCaseOrderByIdAsc(name: String): TrailEntity?
    fun findAllByOrderByIdAsc(): List<TrailEntity>
}

internal interface HikeQueries : Repository<HikeEntity, UUID> {
    fun findAllByOrderByStartsAtAscIdAsc(): List<HikeEntity>
}

internal interface RegistrationQueries : Repository<RegistrationEntity, RegistrationId> {
    fun findById_HikeIdOrderByRegisteredAtAscQueueOrderAsc(hikeId: UUID): List<RegistrationEntity>
    fun findById_HikerEmailOrderByRegisteredAtAscQueueOrderAsc(email: String): List<RegistrationEntity>
}

internal interface HikerQueries : Repository<HikerEntity, String> {
    fun findAllByOrderByEmailAsc(): List<HikerEntity>
}
