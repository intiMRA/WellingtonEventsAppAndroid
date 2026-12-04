package nz.wellingtonevents.app.utils

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import nz.wellingtonevents.app.network.Location

/**
 * Driving directions to [location] (iOS opens Apple Maps in driving mode): Google Maps navigation when it is
 * installed, else any maps app through a `geo:` link labelled with [venue]. With neither, nothing opens,
 * as there is nothing to direct the user to.
 */
fun Context.openDirections(location: Location, venue: String) {
    val coordinates = "${location.lat},${location.long}"
    val navigation = Intent(Intent.ACTION_VIEW, "google.navigation:q=$coordinates&mode=d".toUri())
    val geo = Intent(Intent.ACTION_VIEW, ("geo:$coordinates?q=" + Uri.encode("$coordinates($venue)")).toUri())
    if (!startActivityIfAble(navigation)) startActivityIfAble(geo)
}

/** Starts [intent]; returns false when no installed app handles it. */
fun Context.startActivityIfAble(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
}
