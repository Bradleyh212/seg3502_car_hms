package ca.uottawa.seg3102.carhms.infrastructure.web

import ca.uottawa.seg3102.carhms.application.usecases.HmsAuthentication
import ca.uottawa.seg3102.carhms.application.usecases.HmsRepository
import ca.uottawa.seg3102.carhms.application.usecases.TrailGeometryReader
import ca.uottawa.seg3102.carhms.application.usecases.TrailMaps
import ca.uottawa.seg3102.carhms.application.usecases.WebQueries
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@Configuration(proxyBeanMethods = false)
internal class TrailMapConfiguration {
    @Bean
    fun trailMaps(repository: HmsRepository, access: WebQueries, reader: TrailGeometryReader, authentication: HmsAuthentication) =
        TrailMaps(repository, access, reader, authentication)
}

@RestController
internal class TrailMapController(private val maps: TrailMaps) {
    @GetMapping("/api/hikes/{id}/map")
    fun hike(@PathVariable id: UUID) = maps.forHike(id)

    @GetMapping("/api/manage/trails/{id}/geometry")
    fun trail(@PathVariable id: String) = maps.forTrail(id)
}
