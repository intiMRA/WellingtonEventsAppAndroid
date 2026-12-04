package nz.wellingtonevents.app.filters

import nz.wellingtonevents.app.location.DistanceCalculator
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.network.Location

/** The quick distances on the Distance sheet, in km (iOS `Distances`). */
val QUICK_DISTANCES_KM: List<Int> = listOf(1, 2, 5, 10, 15, 20, 50, 100, 200)

/** The Distance sheet slider's range, in km. */
val DISTANCE_RANGE_KM: ClosedFloatingPointRange<Float> = 1f..300f

/**
 * Events within [distanceKm] of [userLocation], bound included. Events without coordinates never match,
 * and with no user location nothing does, as on iOS.
 */
data class DistanceFilter(
    val distanceKm: Double,
    val userLocation: Location?,
    private val calculator: DistanceCalculator,
) : EventFilter {
    override val id = FilterId.Distance

    override fun matches(event: EventInfo): Boolean = calculator.isWithin(distanceKm, userLocation, event.location)
}

/** Whether [to] is within [distanceKm] of [from], bound included; false when either is unknown, as on iOS. */
fun DistanceCalculator.isWithin(distanceKm: Double, from: Location?, to: Location?): Boolean {
    if (from == null || to == null) return false
    return metresBetween(from, to) <= distanceKm * METRES_PER_KM
}

private const val METRES_PER_KM = 1000
