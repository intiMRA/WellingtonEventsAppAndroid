package nz.wellingtonevents.app.events.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.actions.LocalActionsManager
import nz.wellingtonevents.app.calendar.CalendarEditRequest
import nz.wellingtonevents.app.cards.EditableActionRow
import nz.wellingtonevents.app.calendar.DatePickerSheet
import nz.wellingtonevents.app.calendar.LaunchCalendarEditor
import nz.wellingtonevents.app.calendar.rememberCalendarAccess
import nz.wellingtonevents.app.designsystem.Spacing
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.network.Location
import nz.wellingtonevents.app.utils.ContentImage
import nz.wellingtonevents.app.utils.DateFormats
import nz.wellingtonevents.app.utils.ImagePill
import nz.wellingtonevents.app.utils.MapPreview
import nz.wellingtonevents.app.utils.StartProximity
import nz.wellingtonevents.app.utils.openDirections
import nz.wellingtonevents.app.utils.shareUrl
import nz.wellingtonevents.app.utils.shareableUrl
import nz.wellingtonevents.app.webview.WebViewDialog
import java.time.LocalDateTime

/** Wires [EventDetailsViewModel], the shared favourites and calendar state, and the calendar app into [EventDetailsScreen]. */
@Composable
fun EventDetailsRoute(viewModel: EventDetailsViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actionsManager = LocalActionsManager.current
    val favourites by actionsManager.favourites.collectAsStateWithLifecycle()
    val eventsInCalendar by actionsManager.eventsInCalendar.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val calendarAccess = rememberCalendarAccess { _, granted ->
        if (granted) viewModel.onCalendarTapped() else viewModel.calendarAccessDenied()
    }
    val route = state.route
    if (route is EventDetailsDestination.EditEvent && !route.launched) {
        LaunchCalendarEditor(
            request = CalendarEditRequest.Edit(route.entry),
            onLaunched = viewModel::didLaunchEdit,
            onLaunchFailed = viewModel::editLaunchFailed,
        )
    }
    LifecycleResumeEffect(viewModel) {
        viewModel.onEditFinished()
        onPauseOrDispose {}
    }
    EventDetailsScreen(
        event = viewModel.event,
        content = EventDetailsContent(
            startProximity = viewModel.startProximity,
            eventDate = viewModel.eventDate,
            hasMultipleDates = viewModel.hasMultipleDates,
            paragraphs = viewModel.paragraphs,
            isFavourited = favourites.any { it.id == viewModel.event.id },
            isInCalendar = eventsInCalendar.any { it.id == viewModel.event.id },
        ),
        state = state,
        actions = EventDetailsActions(
            onBack = onBack,
            onFavouriteTapped = viewModel::onFavouriteTapped,
            onCalendarTapped = { calendarAccess.request(viewModel.event.id) },
            onShareTapped = context::shareUrl,
            onViewEventTapped = viewModel::showWebView,
            onDirectionsTapped = { context.openDirections(it, viewModel.event.venue) },
            onCalendarDatePicked = viewModel::didPickCalendarDate,
            onRouteFinished = viewModel::resetRoute,
        ),
        modifier = modifier,
    )
}

/** What the details screen shows beyond the event itself. */
data class EventDetailsContent(
    val startProximity: StartProximity,
    val eventDate: EventDate?,
    val hasMultipleDates: Boolean,
    val paragraphs: List<String>,
    val isFavourited: Boolean,
    val isInCalendar: Boolean,
)

data class EventDetailsActions(
    val onBack: () -> Unit,
    val onFavouriteTapped: () -> Unit,
    val onCalendarTapped: () -> Unit,
    val onShareTapped: (String) -> Unit,
    val onViewEventTapped: () -> Unit,
    val onDirectionsTapped: (Location) -> Unit,
    val onCalendarDatePicked: (LocalDateTime) -> Unit,
    /** The snackbar was shown or a sheet or dialog was closed. */
    val onRouteFinished: () -> Unit,
)

/**
 * Port of iOS `EventDetailsView`: the image with the source over it, the actions, name, timing and date,
 * description, map and "View Event". iOS shows no title, so the top app bar has only back and "View Event".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventDetailsScreen(
    event: EventInfo,
    content: EventDetailsContent,
    state: EventDetailsUiState,
    actions: EventDetailsActions,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val message = (state.route as? EventDetailsDestination.Alert)?.message?.let { stringResource(it.message) }
    val onRouteFinished by rememberUpdatedState(actions.onRouteFinished)
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onRouteFinished()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.a11y_back))
                    }
                },
                actions = {
                    TextButton(onClick = actions.onViewEventTapped) {
                        Text(stringResource(R.string.view_event), fontWeight = FontWeight.Bold)
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.large),
            verticalArrangement = Arrangement.spacedBy(Spacing.medium),
        ) {
            ContentImage(imageUrl = event.imageUrl, clipped = true) {
                ImagePill(text = event.source, modifier = Modifier.align(Alignment.BottomStart))
            }
            EditableActionRow(
                isFavourited = content.isFavourited,
                isInCalendar = content.isInCalendar,
                shareUrl = shareableUrl(event.url),
                onFavouriteTapped = actions.onFavouriteTapped,
                onCalendarTapped = actions.onCalendarTapped,
                onShareTapped = actions.onShareTapped,
            )
            HorizontalDivider()
            EventInfoSection(name = event.name, content = content)
            HorizontalDivider()
            if (content.paragraphs.isNotEmpty()) {
                content.paragraphs.forEach { paragraph ->
                    Text(text = paragraph, style = MaterialTheme.typography.bodyLarge)
                }
                HorizontalDivider()
            }
            MapPreview(
                location = state.location,
                isLoading = state.isLoadingLocation,
                venue = event.venue,
                onDirectionsTapped = actions.onDirectionsTapped,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            HorizontalDivider()
            Button(
                onClick = actions.onViewEventTapped,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Spacing.large),
            ) {
                Text(stringResource(R.string.view_event))
            }
        }
    }
    DetailsDestinationFor(route = state.route, event = event, actions = actions)
}

/** The sheet or dialog the route asks for, if any. */
@Composable
private fun DetailsDestinationFor(route: EventDetailsDestination?, event: EventInfo, actions: EventDetailsActions) {
    when (route) {
        is EventDetailsDestination.WebView -> WebViewDialog(url = route.url, onClose = actions.onRouteFinished)
        EventDetailsDestination.CalendarDates -> DatePickerSheet(
            dates = event.dates,
            onAddToCalendar = actions.onCalendarDatePicked,
            onDismiss = actions.onRouteFinished,
        )
        is EventDetailsDestination.Alert, is EventDetailsDestination.EditEvent, null -> Unit
    }
}

@Composable
private fun EventInfoSection(name: String, content: EventDetailsContent) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.extraSmall)) {
        Text(text = name, style = MaterialTheme.typography.headlineSmall)
        if (content.startProximity == StartProximity.Soon) {
            Text(
                text = stringResource(R.string.happening_soon),
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
            )
        }
        if (content.startProximity == StartProximity.Now) {
            Text(
                text = stringResource(R.string.happening_now),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.error,
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.extraSmall)) {
                Text(
                    text = stringResource(R.string.date),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurfaceVariant,
                )
                content.eventDate?.let { eventDate ->
                    val formatter = if (eventDate.isAllDay) DateFormats.shortDisplay() else DateFormats.shortDisplayWithTime()
                    Text(text = eventDate.date.format(formatter), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
        }
        if (content.hasMultipleDates) {
            Text(text = stringResource(R.string.multiple_dates_2), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Preview(name = "EventDetailsScreen light", widthDp = 360, heightDp = 1200)
@Preview(name = "EventDetailsScreen dark", widthDp = 360, heightDp = 1200, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EventDetailsScreenPreview() {
    val date = LocalDateTime.of(2026, 12, 5, 19, 30)
    WellingtonEventsTheme {
        EventDetailsScreen(
            event = EventInfo(
                id = "1",
                name = "Jazz Night",
                description = "",
                imageUrl = null,
                venue = "Meow, Wellington",
                dates = listOf(date, date.plusDays(1)),
                displayDate = "Sat 05 Dec",
                url = "https://example.com",
                source = "Eventfinda",
                labels = listOf("Music"),
                location = null,
            ),
            content = EventDetailsContent(
                startProximity = StartProximity.Soon,
                eventDate = EventDate(date, isAllDay = false),
                hasMultipleDates = true,
                paragraphs = listOf("An evening of jazz.", "Doors open at 7pm."),
                isFavourited = true,
                isInCalendar = true,
            ),
            state = EventDetailsUiState(isLoadingLocation = true),
            actions = EventDetailsActions(
                onBack = {},
                onFavouriteTapped = {},
                onCalendarTapped = {},
                onShareTapped = {},
                onViewEventTapped = {},
                onDirectionsTapped = {},
                onCalendarDatePicked = {},
                onRouteFinished = {},
            ),
        )
    }
}
