package nz.wellingtonevents.app.utils

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme

/**
 * The app's top bar: the logo on top-level screens, or [title] on a pushed one, with [actions] at the end and a
 * back arrow when [onBack] is given.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WellingtonTopBar(
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    title: String? = null,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        modifier = modifier,
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.a11y_back))
                }
            }
        },
        scrollBehavior = scrollBehavior,
        title = {
            if (title != null) {
                Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Image(
                    painter = painterResource(R.drawable.bar),
                    contentDescription = stringResource(R.string.a11y_logo),
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.height(LOGO_HEIGHT),
                )
            }
        },
        actions = actions,
    )
}

/** The top app bar's heart, which toggles the favourites filter. */
@Composable
fun FavouritesFilterToggle(
    isFavouritesFilterOn: Boolean,
    onFavouritesFilterTapped: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    IconToggleButton(
        checked = isFavouritesFilterOn,
        onCheckedChange = { onFavouritesFilterTapped() },
        modifier = modifier,
        enabled = enabled,
    ) {
        Icon(
            imageVector = if (isFavouritesFilterOn) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = stringResource(R.string.a11y_show_favourites),
        )
    }
}

/** The logo's height in the top app bar, about the title text's cap height plus ascenders. */
private val LOGO_HEIGHT = 24.dp

@Preview(name = "WellingtonTopBar light")
@Preview(name = "WellingtonTopBar dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WellingtonTopBarPreview() {
    WellingtonEventsTheme {
        WellingtonTopBar(onBack = {}) {
            FavouritesFilterToggle(isFavouritesFilterOn = true, onFavouritesFilterTapped = {})
        }
    }
}
