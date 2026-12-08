package nz.wellingtonevents.app.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/** Opens this app's page in system Settings, where its permissions are changed. */
fun Context.openAppSettings(): Boolean =
    startActivityIfAble(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
