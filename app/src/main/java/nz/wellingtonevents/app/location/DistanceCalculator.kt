package nz.wellingtonevents.app.location

import nz.wellingtonevents.app.network.Location

/** Straight-line distance between two points, in metres. */
fun interface DistanceCalculator {
    fun metresBetween(from: Location, to: Location): Double
}

/** The framework's geodesic distance (`Location.distanceBetween`), like iOS `CLLocation.distance(from:)`. */
object FrameworkDistanceCalculator : DistanceCalculator {
    override fun metresBetween(from: Location, to: Location): Double {
        val results = FloatArray(1)
        android.location.Location.distanceBetween(from.lat, from.long, to.lat, to.long, results)
        return results[0].toDouble()
    }
}
