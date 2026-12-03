package ca.uottawa.seg3102.carhms.infrastructure.web

import org.springframework.dao.DataAccessException
import org.springframework.http.ResponseEntity
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

@RestController
internal class HealthController(private val jdbc: JdbcTemplate) {
    @GetMapping("/healthz")
    fun health(): ResponseEntity<Void> = try {
        jdbc.queryForObject("select 1", Int::class.javaObjectType)
        ResponseEntity.ok().build()
    } catch (_: DataAccessException) {
        ResponseEntity.status(503).build()
    }
}
