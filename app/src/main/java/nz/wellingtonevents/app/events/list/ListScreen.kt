package nz.wellingtonevents.app.events.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.LocalDateTime
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.actions.LocalActionsManager
import nz.wellingtonevents.app.alerts.AlertSnackbarEffect
import nz.wellingtonevents.app.calendar.DatePickerSheet
import nz.wellingtonevents.app.calendar.rememberCalendarAccess
import nz.wellingtonevents.app.cards.EventsCard
import nz.wellingtonevents.app.designsystem.Spacing
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme
import nz.wellingtonevents.app.filters.DatesFilterSheet
import nz.wellingtonevents.app.filters.DistanceFilterSheet
import nz.wellingtonevents.app.filters.EventsSearchBar
import nz.wellingtonevents.app.filters.FilterChipRow
import nz.wellingtonevents.app.filters.FilterId
import nz.wellingtonevents.app.filters.FilterOptionsSheet
import nz.wellingtonevents.app.filters.QuickDateType
import nz.wellingtonevents.app.location.LocationReason
import nz.wellingtonevents.app.location.rememberLocationAccess
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.network.EventsRepository
import nz.wellingtonevents.app.report.ReportCategoryRoute
import nz.wellingtonevents.app.utils.AdaptiveCardList
import nz.wellingtonevents.app.utils.EmptyListView
import nz.wellingtonevents.app.utils.FavouritesFilterToggle
import nz.wellingtonevents.app.utils.LoadFailedView
import nz.wellingtonevents.app.utils.LoadingView
import nz.wellingtonevents.app.utils.WellingtonTopBar
import nz.wellingtonevents.app.utils.shareUrl

/**
 * The Events tab: wires [ListViewModel] and the shared favourites into [ListScreen]. The list also scrolls to
 * the top when [scrollToTopRequests] grows, which re-selecting the tab does.
 */
@Composable
fun ListRoute(
    viewModel: ListViewModel,
    repository: EventsRepository,
    onEventTapped: (EventInfo) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    title: String? = null,
    scrollToTopRequests: Int = 0,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actionsManager = LocalActionsManager.current
    val favourites by actionsManager.favourites.collectAsStateWithLifecycle()
    val favouriteIds = remember(favourites) { favourites.mapTo(HashSet()) { it.id } }
    val eventsInCalendar by actionsManager.eventsInCalendar.collectAsStateWithLifecycle()
    val calendarIds = remember(eventsInCalendar) { eventsInCalendar.mapTo(HashSet()) { it.id } }
    val calendarAccess = rememberCalendarAccess { eventId, granted ->
        val event = viewModel.event(eventId) ?: return@rememberCalendarAccess
        if (granted) viewModel.onCalendarTapped(event) else viewModel.calendarAccessDenied()
    }
    val context = LocalContext.current
    val locationAccess = rememberLocationAccess(
        onGranted = { viewModel.onChipTapped(FilterId.Distance) },
        onDeniedForGood = viewModel::locationAccessDenied,
    )
    LifecycleResumeEffect(viewModel) {
        viewModel.appBecameActive()
        onPauseOrDispose {}
    }
    ListScreen(
        state = state.copy(scrollToTopRequests = state.scrollToTopRequests + scrollToTopRequests),
        favouriteIds = favouriteIds,
        calendarIds = calendarIds,
        actions = ListActions(
            onEventTapped = onEventTapped,
            onCalendarTapped = { calendarAccess.request(it.id) },
            onCalendarDatePicked = viewModel::didPickCalendarDate,
            onSearchTextChanged = viewModel::onSearchTextChanged,
            onChipTapped = { id ->
                if (id == FilterId.Distance) locationAccess.request(LocationReason.DistanceFilter) else viewModel.onChipTapped(id)
            },
            onClearFilter = { viewModel.clearFilters(listOf(it)) },
            onFavouritesFilterTapped = viewModel::didTapFavouritesFilter,
            onFavouriteTapped = viewModel::onFavouriteTapped,
            onShareTapped = context::shareUrl,
            onReportTapped = viewModel::onReportTapped,
            onRefresh = viewModel::refresh,
            onRetry = viewModel::setup,
            onFilterValuesSelected = viewModel::didSelectFilterValues,
            onDatesSelected = viewModel::didSelectDates,
            onDistanceSelected = viewModel::didSelectDistance,
            onRouteFinished = viewModel::resetRoute,
        ),
        onBack = onBack,
        title = title,
        reportCategorySheet = { route ->
            ReportCategoryRoute(
                event = route.event,
                eventTypes = route.eventTypes,
                repository = repository,
                onDismiss = viewModel::resetRoute,
            )
        },
        modifier = modifier,
    )
}

data class ListActions(
    val onEventTapped: (EventInfo) -> Unit,
    val onCalendarTapped: (EventInfo) -> Unit,
    val onCalendarDatePicked: (EventInfo, LocalDateTime) -> Unit,
    val onSearchTextChanged: (String) -> Unit,
    val onChipTapped: (FilterId) -> Unit,
    val onClearFilter: (FilterId) -> Unit,
    val onFavouritesFilterTapped: () -> Unit,
    val onFavouriteTapped: (EventInfo) -> Unit,
    val onShareTapped: (url: String, title: String) -> Unit,
    val onReportTapped: (EventInfo) -> Unit,
    val onRefresh: () -> Unit,
    /** Try the first load again after it failed. */
    val onRetry: () -> Unit,
    val onFilterValuesSelected: (List<String>, FilterId) -> Unit,
    val onDatesSelected: (LocalDate, LocalDate, QuickDateType?) -> Unit,
    val onDistanceSelected: (Double) -> Unit,
    /** The snackbar was shown or a sheet was dismissed. */
    val onRouteFinished: () -> Unit,
)

/**
 * The events list: top app bar, search and filter chips over the loading view, the list or the grid.
 * [reportCategorySheet] draws the report sheet while the route asks for it. The top app bar shows a back arrow
 * when [onBack] is given and [title] in place of the logo when one is, and hides while the list scrolls down.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScreen(
    state: ListUiState,
    favouriteIds: Set<String>,
    calendarIds: Set<String>,
    actions: ListActions,
    reportCategorySheet: @Composable (ListDestination.ReportCategory) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    title: String? = null,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    AlertSnackbarEffect(
        alert = (state.route as? ListDestination.Alert)?.message,
        snackbarHostState = snackbarHostState,
        onFinished = actions.onRouteFinished,
        onRetry = actions.onRefresh,
    )
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            WellingtonTopBar(onBack = onBack, title = title, scrollBehavior = scrollBehavior) {
                FavouritesFilterToggle(
                    isFavouritesFilterOn = state.isFavouritesFilterOn,
                    onFavouritesFilterTapped = actions.onFavouritesFilterTapped,
                    enabled = !state.isLoading,
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            EventsSearchBar(
                query = state.searchText,
                onQueryChange = actions.onSearchTextChanged,
                enabled = !state.isLoading,
                modifier = Modifier.padding(horizontal = Spacing.large),
            )
            FilterChipRow(
                chips = state.chips,
                onChipTapped = actions.onChipTapped,
                onClearTapped = actions.onClearFilter,
                enabled = !state.isLoading,
            )
            if (state.isLoading) {
                LoadingView(Modifier.weight(1f))
            } else {
                EventsContent(
                    state = state,
                    favouriteIds = favouriteIds,
                    calendarIds = calendarIds,
                    actions = actions,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
    SheetFor(route = state.route, actions = actions, reportCategorySheet = reportCategorySheet)
}

/** The sheet the route asks for, if any. */
@Composable
private fun SheetFor(
    route: ListDestination?,
    actions: ListActions,
    reportCategorySheet: @Composable (ListDestination.ReportCategory) -> Unit,
) {
    when (route) {
        is ListDestination.FilterOptions -> FilterOptionsSheet(
            title = stringResource(if (route.id == FilterId.Source) R.string.sources else R.string.event_types),
            options = route.options,
            initiallySelected = route.selected,
            onApply = { actions.onFilterValuesSelected(it, route.id) },
            onDismiss = actions.onRouteFinished,
        )
        is ListDestination.Dates -> DatesFilterSheet(
            startDate = route.selection.startDate,
            endDate = route.selection.endDate,
            quickDate = route.selection.quickDate,
            onApply = actions.onDatesSelected,
            onDismiss = actions.onRouteFinished,
        )
        is ListDestination.Distance -> DistanceFilterSheet(
            distanceKm = route.distanceKm,
            onApply = actions.onDistanceSelected,
            onDismiss = actions.onRouteFinished,
        )
        is ListDestination.CalendarDates -> DatePickerSheet(
            dates = route.event.dates,
            onAddToCalendar = { actions.onCalendarDatePicked(route.event, it) },
            onDismiss = actions.onRouteFinished,
        )
        is ListDestination.ReportCategory -> reportCategorySheet(route)
        is ListDestination.Alert, null -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventsContent(
    state: ListUiState,
    favouriteIds: Set<String>,
    calendarIds: Set<String>,
    actions: ListActions,
    modifier: Modifier = Modifier,
) {
    PullToRefreshBox(isRefreshing = state.isRefreshing || state.isLocating, onRefresh = actions.onRefresh, modifier = modifier) {
        if (state.loadFailed) {
            LoadFailedView(onRetry = actions.onRetry)
            return@PullToRefreshBox
        }
        if (state.events.isEmpty()) {
            EmptyListView(text = stringResource(R.string.no_events_found))
            return@PullToRefreshBox
        }
        AdaptiveCardList(items = state.events, key = { it.id }, scrollToTopRequests = state.scrollToTopRequests) { event ->
            EventsCard(
                event = event,
                isFavourited = event.id in favouriteIds,
                isInCalendar = event.id in calendarIds,
                onCardTapped = { actions.onEventTapped(event) },
                onFavouriteTapped = { actions.onFavouriteTapped(event) },
                onCalendarTapped = { actions.onCalendarTapped(event) },
                onShareTapped = { actions.onShareTapped(it, event.name) },
                onReportTapped = { actions.onReportTapped(event) },
            )
        }
    }
}


@Preview(name = "ListScreen empty light")
@Preview(name = "ListScreen empty dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ListScreenPreview() {
    WellingtonEventsTheme {
        ListScreen(
            state = ListUiState(isLoading = false),
            favouriteIds = emptySet(),
            calendarIds = emptySet(),
            actions = ListActions({}, {}, { _, _ -> }, {}, {}, {}, {}, {}, { _, _ -> }, {}, {}, {}, { _, _ -> }, { _, _, _ -> }, {}, {}),
            reportCategorySheet = {},
        )
    }
}
