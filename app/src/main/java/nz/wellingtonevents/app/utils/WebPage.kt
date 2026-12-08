package nz.wellingtonevents.app.utils

import android.content.Context
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri

/**
 * Opens [url] in a Custom Tab over the app, or in whichever app views it when the browser has no tabs. Returns
 * false when no installed app can.
 */
fun Context.openWebPage(url: String): Boolean {
    val tab = CustomTabsIntent.Builder().setShowTitle(true).build()
    return startActivityIfAble(tab.intent.setData(url.toUri()))
}

/** Opens [url] once, then tells [onFinished] whether an app took it, so the screen can clear the request. */
@Composable
fun OpenWebPageEffect(url: String, onFinished: (opened: Boolean) -> Unit) {
    val context = LocalContext.current
    val currentOnFinished by rememberUpdatedState(onFinished)
    LaunchedEffect(url) {
        currentOnFinished(context.openWebPage(url))
    }
}
