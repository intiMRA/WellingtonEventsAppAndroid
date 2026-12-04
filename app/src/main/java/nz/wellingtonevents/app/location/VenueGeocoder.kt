package nz.wellingtonevents.app.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import nz.wellingtonevents.app.network.Location
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Finds where a venue is, for events the feed sends without coordinates (iOS `CLGeocoder`). */
interface VenueGeocoder {
    /** The first match for [venue], or null when there's none or geocoding isn't available. Throws [GeocodingError]. */
    suspend fun location(venue: String): Location?
}

class GeocodingError(message: String?) : Exception(message)

/**
 * [VenueGeocoder] on the framework [Geocoder]. It uses the asynchronous API from Android 13; older devices
 * only have a blocking, deprecated one, so they get no geocoded location (and no map), as when no geocoder
 * is installed. A lookup that hasn't answered within [timeout] counts as no match.
 */
class FrameworkVenueGeocoder(
    private val context: Context,
    private val timeout: Duration = GEOCODE_TIMEOUT,
) : VenueGeocoder {
    override suspend fun location(venue: String): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !Geocoder.isPresent()) return null
        val geocoder = Geocoder(context)
        return withTimeoutOrNull(timeout) {
            suspendCancellableCoroutine { continuation ->
                geocoder.getFromLocationName(
                    venue,
                    1,
                    object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            val match = addresses.firstOrNull()
                            continuation.resume(match?.let { Location(lat = it.latitude, long = it.longitude) })
                        }

                        override fun onError(errorMessage: String?) {
                            continuation.resumeWithException(GeocodingError(errorMessage))
                        }
                    },
                )
            }
        }
    }

    private companion object {
        /** Geocoding is one network request; a slow one shouldn't leave the map spinning. */
        val GEOCODE_TIMEOUT = 15.seconds
    }
}
