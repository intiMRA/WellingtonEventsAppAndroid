package nz.wellingtonevents.app.utils

import android.content.Context
import android.content.Intent
import java.net.URI
import java.net.URISyntaxException

/** [url] if it is a valid http(s) URL, else null (the share button is hidden then). */
fun shareableUrl(url: String): String? = try {
    URI(url).takeIf { it.scheme in WEB_SCHEMES && it.host != null }?.let { url }
} catch (_: URISyntaxException) {
    null
}

/** Opens the system share sheet with [url]; [title] names it in the sheet's preview and as an email subject. */
fun Context.shareUrl(url: String, title: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, url)
        .putExtra(Intent.EXTRA_TITLE, title)
        .putExtra(Intent.EXTRA_SUBJECT, title)
    startActivity(Intent.createChooser(send, null))
}

private val WEB_SCHEMES = setOf("http", "https")
