package ca.uottawa.seg3102.carhms.infrastructure.persistence

import ca.uottawa.seg3102.carhms.application.usecases.HikerDirectory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component

@Component
internal class PostgresHikerDirectory(
    private val hikers: HikerQueries,
    private val jdbc: JdbcTemplate,
) : HikerDirectory {
    override fun hikers() = hikers.findAllByOrderByEmailAsc().map(HikerEntity::toRecord)

    override fun isAdministrator(email: String): Boolean = jdbc.queryForObject(
        "select exists(select 1 from administrators where email = ?)", Boolean::class.javaObjectType, email,
    ) == true
}
