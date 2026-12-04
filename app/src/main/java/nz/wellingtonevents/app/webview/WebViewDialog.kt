package nz.wellingtonevents.app.webview

import android.content.Intent
import androidx.core.net.toUri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.utils.startActivityIfAble

/**
 * Port of the iOS web view sheet: [url] in a full-screen dialog with Close and "Open In Browser". Opening
 * the browser keeps the dialog open, as on iOS.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebViewDialog(url: String, onClose: () -> Unit) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {},
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close))
                        }
                    },
                    actions = {
                        TextButton(onClick = { context.startActivityIfAble(Intent(Intent.ACTION_VIEW, url.toUri())) }) {
                            Text(stringResource(R.string.open_in_browser))
                        }
                    },
                )
            },
        ) { padding ->
            EventWebView(url = url, modifier = Modifier.padding(padding).fillMaxSize())
        }
    }
}

/** Event pages need JavaScript, which WKWebView runs on iOS. */
@Composable
private fun EventWebView(url: String, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                webViewClient = WebViewClient()
                loadUrl(url)
            }
        },
        modifier = modifier,
        onRelease = { it.destroy() },
    )
}
