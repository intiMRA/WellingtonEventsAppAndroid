package nz.wellingtonevents.app.testing

import nz.wellingtonevents.app.location.DistanceCalculator
import nz.wellingtonevents.app.location.LocationProvider
import nz.wellingtonevents.app.network.Location
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.time.Duration

/** Returns [location] after [delay] of virtual time, as a fix that takes a while to arrive. */
class FakeLocationProvider(var location: Location? = null, var delay: Duration = Duration.ZERO) : LocationProvider {
    var requests = 0
        private set

    override suspend fun currentLocation(): Location? {
        requests++
        delay(delay)
        return location
    }
}

/** One degree of latitude is 1 km, so test distances are easy to read. */
val LatitudeKmCalculator = DistanceCalculator { from, to -> abs(from.lat - to.lat) * 1000 }
