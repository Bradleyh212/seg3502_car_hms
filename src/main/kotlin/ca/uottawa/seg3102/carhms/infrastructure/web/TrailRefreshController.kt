package ca.uottawa.seg3102.carhms.infrastructure.web

import ca.uottawa.seg3102.carhms.infrastructure.services.NccTrails
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RestController

@RestController
internal class TrailRefreshController(private val trails: NccTrails) {
    @PostMapping("/api/admin/trails/refresh")
    fun refresh() = trails.refresh()
}
