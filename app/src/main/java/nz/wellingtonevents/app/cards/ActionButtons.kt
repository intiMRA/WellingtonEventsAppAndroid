package nz.wellingtonevents.app.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.designsystem.Spacing
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme

@Composable
fun FavouriteButton(isFavourited: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconToggleButton(checked = isFavourited, onCheckedChange = { onClick() }, modifier = modifier) {
        Icon(
            imageVector = if (isFavourited) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = stringResource(R.string.a11y_favourite),
        )
    }
}

/**
 * The calendar button of a screen where tapping it edits the calendar event once there is one: it adds, then
 * turns into an edit button in the primary colour.
 */
@Composable
fun EditableCalendarButton(isInCalendar: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = if (isInCalendar) {
        IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary)
    } else {
        IconButtonDefaults.iconButtonColors()
    }
    IconButton(onClick = onClick, modifier = modifier, colors = colors) {
        Icon(
            painter = painterResource(if (isInCalendar) R.drawable.ic_edit_calendar else R.drawable.ic_event),
            contentDescription = stringResource(
                if (isInCalendar) R.string.a11y_edit_calendar_event else R.string.a11y_add_to_calendar,
            ),
        )
    }
}

@Composable
fun ShareButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.a11y_share))
    }
}

/**
 * The favourite, calendar and share buttons of a details screen or burger card; share only when there is a
 * web [shareUrl], as on iOS.
 */
@Composable
fun EditableActionRow(
    isFavourited: Boolean,
    isInCalendar: Boolean,
    shareUrl: String?,
    onFavouriteTapped: () -> Unit,
    onCalendarTapped: () -> Unit,
    onShareTapped: (url: String) -> Unit,
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(Spacing.extraSmall),
) {
    Row(modifier = modifier, horizontalArrangement = horizontalArrangement, verticalAlignment = Alignment.Top) {
        FavouriteButton(isFavourited = isFavourited, onClick = onFavouriteTapped)
        EditableCalendarButton(isInCalendar = isInCalendar, onClick = onCalendarTapped)
        if (shareUrl != null) ShareButton(onClick = { onShareTapped(shareUrl) })
    }
}

@Preview(name = "EditableActionRow light")
@Preview(name = "EditableActionRow dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EditableActionRowPreview() {
    WellingtonEventsTheme {
        EditableActionRow(
            isFavourited = true,
            isInCalendar = true,
            shareUrl = "https://example.com",
            onFavouriteTapped = {},
            onCalendarTapped = {},
            onShareTapped = {},
        )
    }
}
