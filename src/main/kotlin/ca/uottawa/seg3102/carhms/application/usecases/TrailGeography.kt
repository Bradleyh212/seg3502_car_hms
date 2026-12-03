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
