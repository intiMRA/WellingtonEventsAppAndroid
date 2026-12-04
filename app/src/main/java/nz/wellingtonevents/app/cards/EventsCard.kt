package nz.wellingtonevents.app.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.designsystem.Spacing
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.utils.ContentImage
import nz.wellingtonevents.app.utils.shareableUrl

/**
 * An event as a Material card: the image, then the source, name, date, venue and labels, and an action
 * row with favourite, calendar, share and report category (when [onReportTapped] is given). Share is hidden when the event's URL isn't a
 * valid web URL, as on iOS. Tapping the card opens the event.
 */
@Composable
fun EventsCard(
    event: EventInfo,
    isFavourited: Boolean,
    isInCalendar: Boolean,
    onCardTapped: () -> Unit,
    onFavouriteTapped: () -> Unit,
    onCalendarTapped: () -> Unit,
    onShareTapped: (url: String) -> Unit,
    onReportTapped: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    ElevatedCard(onClick = onCardTapped, modifier = modifier) {
        ContentImage(imageUrl = event.imageUrl)
        Column(
            modifier = Modifier.padding(start = Spacing.large, end = Spacing.large, top = Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.extraSmall),
        ) {
            Text(text = event.source, style = MaterialTheme.typography.labelLarge, color = colors.primary)
            Text(text = event.name, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text(text = event.displayDate, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Text(text = event.venue, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            if (event.labels.isNotEmpty()) {
                Text(
                    text = event.labels.joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.extraSmall),
            horizontalArrangement = Arrangement.End,
        ) {
            FavouriteButton(isFavourited = isFavourited, onClick = onFavouriteTapped)
            IconToggleButton(checked = isInCalendar, onCheckedChange = { onCalendarTapped() }) {
                Icon(
                    painter = painterResource(if (isInCalendar) R.drawable.ic_event_available else R.drawable.ic_event),
                    contentDescription = stringResource(
                        if (isInCalendar) R.string.a11y_remove_from_calendar else R.string.a11y_add_to_calendar,
                    ),
                )
            }
            val url = shareableUrl(event.url)
            if (url != null) ShareButton(onClick = { onShareTapped(url) })
            if (onReportTapped != null) {
                IconButton(onClick = onReportTapped) {
                    Icon(Icons.Filled.Warning, contentDescription = stringResource(R.string.report_category))
                }
            }
        }
    }
}

@Preview(name = "EventsCard light", widthDp = 360)
@Preview(name = "EventsCard dark", widthDp = 360, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EventsCardPreview() {
    WellingtonEventsTheme {
        EventsCard(
            event = EventInfo(
                id = "1",
                name = "Jazz Night",
                description = "",
                imageUrl = null,
                venue = "Meow",
                dates = emptyList(),
                displayDate = "Sat 14 Mar",
                url = "https://example.com",
                source = "Eventfinda",
                labels = listOf("Music", "Outdoors"),
                location = null,
            ),
            isFavourited = true,
            isInCalendar = false,
            onCardTapped = {},
            onFavouriteTapped = {},
            onCalendarTapped = {},
            onShareTapped = {},
            onReportTapped = {},
            modifier = Modifier.padding(Spacing.large),
        )
    }
}
