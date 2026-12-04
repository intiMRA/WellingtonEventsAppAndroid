package nz.wellingtonevents.app.utils

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import coil3.compose.SubcomposeAsyncImage
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.designsystem.Spacing
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme

/**
 * A 16:9 content image, cropped to fill, with the no-image placeholder when it fails to load and [overlay]
 * drawn over it. [clipped] rounds its corners, for an image that isn't the top of a card.
 */
@Composable
fun ContentImage(
    imageUrl: String?,
    modifier: Modifier = Modifier,
    clipped: Boolean = false,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    Box(modifier = modifier) {
        SubcomposeAsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(IMAGE_ASPECT_RATIO)
                .then(if (clipped) Modifier.clip(MaterialTheme.shapes.medium) else Modifier)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            error = {
                Image(
                    painter = painterResource(R.drawable.no_image_at_time),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            },
        )
        overlay()
    }
}

/** A label over an image (iOS `imageOverlay`), such as an event's source or a burger's price. */
@Composable
fun ImagePill(text: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.padding(Spacing.small),
        shape = MaterialTheme.shapes.small,
        color = colors.primary,
        contentColor = colors.onPrimary,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = Spacing.small, vertical = Spacing.extraSmall),
        )
    }
}

private const val IMAGE_ASPECT_RATIO = 16f / 9f

@Preview(name = "ContentImage light", widthDp = 360)
@Preview(name = "ContentImage dark", widthDp = 360, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ContentImagePreview() {
    WellingtonEventsTheme {
        ContentImage(imageUrl = null, clipped = true) {
            ImagePill(text = "Eventfinda", modifier = Modifier.align(Alignment.BottomStart))
        }
    }
}
