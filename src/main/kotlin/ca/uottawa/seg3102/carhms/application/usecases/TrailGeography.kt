package ca.uottawa.seg3102.carhms.application.usecases

data class GeoPoint(val latitude: Double, val longitude: Double) {
    init {
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) {
            throw CommandRejectedException("Coordonnées géographiques invalides")
        }
    }
}

data class TrailGeography(val lines: List<List<GeoPoint>>) {
    init { require(lines.isNotEmpty() && lines.all { it.size >= 2 }) }
}

interface TrailGeometryReader {
    fun geometry(trailId: String): TrailGeography?
}

data class HikeMap(val geography: TrailGeography?, val meetingPoint: GeoPoint?)

class TrailMaps(
    private val repository: HmsRepository,
    private val access: WebQueries,
    private val reader: TrailGeometryReader,
    private val authentication: HmsAuthentication,
) {
    fun forHike(id: java.util.UUID): HikeMap {
        val hike = repository.findHike(id) ?: throw ResourceMissing()
        if (hike.state != HikeState.OPEN) {
            if (authentication.authenticatedEmail() == null) throw ResourceMissing()
            access.hikeDetails(id)
        }
        return HikeMap(reader.geometry(hike.trailId), hike.meetingPoint)
    }

    fun forTrail(id: String): HikeMap {
        if (repository.findTrail(id) == null) throw ResourceMissing()
        return HikeMap(reader.geometry(id), null)
    }
}
