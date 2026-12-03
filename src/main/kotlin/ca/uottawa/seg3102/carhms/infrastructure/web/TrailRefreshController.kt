package ca.uottawa.seg3102.carhms.infrastructure.web

import ca.uottawa.seg3102.carhms.infrastructure.config.DemoHikes
import ca.uottawa.seg3102.carhms.infrastructure.services.NccTrails
import org.springframework.beans.factory.ObjectProvider
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RestController

@RestController
internal class TrailRefreshController(
    private val trails: NccTrails,
    private val demo: ObjectProvider<DemoHikes>,
) {
    @PostMapping("/api/admin/trails/refresh")
    fun refresh() = trails.refresh().also {
        if (it.updated) demo.ifAvailable?.seedFromSnapshot()
    }
}
