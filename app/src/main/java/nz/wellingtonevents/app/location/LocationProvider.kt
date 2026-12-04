package nz.wellingtonevents.app.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import nz.wellingtonevents.app.network.Location
import kotlin.coroutines.resume
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** The user's location for the distance filter. */
interface LocationProvider {
    /** The user's location, or null when location access isn't granted or no fix arrives in time. */
    suspend fun currentLocation(): Location?
}

/** The location permissions the app asks for, as iOS asks for when-in-use access. */
val LOCATION_PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

/** Whether either location permission is granted. */
fun Context.hasLocationPermission(): Boolean = LOCATION_PERMISSIONS.any {
    ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
}

/**
 * Framework `LocationManager` (no Play Services): the newest last-known fix, or else one fresh fix.
 * iOS only reads the last cached fix; a fresh device or emulator often has none.
 */
class FrameworkLocationProvider(
    private val context: Context,
    private val fixTimeout: Duration = FIX_TIMEOUT,
) : LocationProvider {
    private val locationManager = requireNotNull(ContextCompat.getSystemService(context, LocationManager::class.java)) {
        "LocationManager is a framework service on every device"
    }

    override suspend fun currentLocation(): Location? {
        if (!context.hasLocationPermission()) return null
        val providers = locationManager.getProviders(/* enabledOnly = */ true)
        val fix = lastKnownFix(providers) ?: freshFix(providers)
        return fix?.let { Location(lat = it.latitude, long = it.longitude) }
    }

    /** The newest last-known fix. Access revoked after the check above means no location, as when it isn't granted. */
    private fun lastKnownFix(providers: List<String>): android.location.Location? = try {
        providers.mapNotNull { locationManager.getLastKnownLocation(it) }.maxByOrNull { it.time }
    } catch (_: SecurityException) {
        null
    }

    private suspend fun freshFix(providers: List<String>): android.location.Location? {
        val provider = PREFERRED_PROVIDERS.firstOrNull { it in providers } ?: return null
        return withTimeoutOrNull(fixTimeout) {
            suspendCancellableCoroutine { continuation ->
                val cancellation = CancellationSignal()
                continuation.invokeOnCancellation { cancellation.cancel() }
                try {
                    LocationManagerCompat.getCurrentLocation(
                        locationManager,
                        provider,
                        cancellation,
                        ContextCompat.getMainExecutor(context),
                    ) { location -> continuation.resume(location) }
                } catch (_: SecurityException) {
                    continuation.resume(null)
                }
            }
        }
    }

    private companion object {
        /** A network or fused fix takes a few seconds; a cold GPS fix can take far longer, so filter without one rather than wait. */
        val FIX_TIMEOUT = 8.seconds

        val PREFERRED_PROVIDERS = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
        }
    }
}
