package nz.wellingtonevents.app.burger.list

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
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.actions.LocalBurgerActionsManager
import nz.wellingtonevents.app.alerts.AlertSnackbarEffect
import nz.wellingtonevents.app.burger.BurgerModel
import nz.wellingtonevents.app.calendar.LaunchCalendarEditor
import nz.wellingtonevents.app.calendar.rememberCalendarAccess
import nz.wellingtonevents.app.cards.BurgerCard
import nz.wellingtonevents.app.designsystem.Spacing
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme
import nz.wellingtonevents.app.filters.BurgerFilterId
import nz.wellingtonevents.app.filters.DistanceFilterSheet
import nz.wellingtonevents.app.filters.EventsSearchBar
import nz.wellingtonevents.app.filters.FilterChipRow
import nz.wellingtonevents.app.filters.FilterOptionsSheet
import nz.wellingtonevents.app.filters.PriceFilterSheet
import nz.wellingtonevents.app.location.LocationReason
import nz.wellingtonevents.app.location.rememberLocationAccess
import nz.wellingtonevents.app.utils.AdaptiveCardList
import nz.wellingtonevents.app.utils.EmptyListView
import nz.wellingtonevents.app.utils.FavouritesFilterToggle
import nz.wellingtonevents.app.utils.LoadFailedView
import nz.wellingtonevents.app.utils.LoadingView
import nz.wellingtonevents.app.utils.WellingtonTopBar
import nz.wellingtonevents.app.utils.shareUrl

/** Wires [BurgerListViewModel], the shared favourites and calendar state, and the calendar app into [BurgerListScreen]. */
@Composable
fun BurgerListRoute(
    viewModel: BurgerListViewModel,
    onBurgerTapped: (BurgerModel) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actionsManager = LocalBurgerActionsManager.current
    val favourites by actionsManager.favourites.collectAsStateWithLifecycle()
    val favouriteIds = remember(favourites) { favourites.mapTo(HashSet()) { it.id } }
    val calendarIds by actionsManager.burgersInCalendar.collectAsStateWithLifecycle()
    // Declined permissions only mean the search finds nothing, so a new event opens, as iOS reads it with `try?`.
    val calendarAccess = rememberCalendarAccess { burgerId, granted ->
        if (granted) viewModel.calendarAccessGranted()
        viewModel.burger(burgerId)?.let(viewModel::onCalendarTapped)
    }
    val context = LocalContext.current
    val route = state.route
    if (route is BurgerListDestination.EditCalendar && !route.edit.launched) {
        LaunchCalendarEditor(
            request = route.edit.request,
            onLaunched = viewModel::didLaunchCalendar,
            onLaunchFailed = viewModel::calendarLaunchFailed,
        )
    }
    LifecycleResumeEffect(viewModel) {
        viewModel.onCalendarEditorClosed()
        onPauseOrDispose {}
    }
    val locationAccess = rememberLocationAccess(
        onGranted = { viewModel.onChipTapped(BurgerFilterId.Distance) },
        onDeniedForGood = viewModel::locationAccessDenied,
    )
    BurgerListScreen(
        state = state,
        favouriteIds = favouriteIds,
        calendarIds = calendarIds,
        actions = BurgerListActions(
            onBurgerTapped = onBurgerTapped,
            onCalendarTapped = { calendarAccess.request(it.id) },
            onSearchTextChanged = viewModel::onSearchTextChanged,
            onChipTapped = { id ->
                if (id == BurgerFilterId.Distance) locationAccess.request(LocationReason.DistanceFilter) else viewModel.onChipTapped(id)
            },
            onClearFilter = { viewModel.clearFilters(listOf(it)) },
            onFavouritesFilterTapped = viewModel::didTapFavouritesFilter,
            onFavouriteTapped = viewModel::onFavouriteTapped,
            onShareTapped = context::shareUrl,
            onRefresh = viewModel::refresh,
            onRetry = viewModel::retry,
            onFilterValuesSelected = viewModel::didSelectFilterValues,
            onDistanceSelected = viewModel::didSelectDistance,
            onPriceSelected = viewModel::didSelectPrice,
            onRouteFinished = viewModel::resetRoute,
        ),
        onBack = onBack,
        modifier = modifier,
    )
}

data class BurgerListActions(
    val onBurgerTapped: (BurgerModel) -> Unit,
    val onCalendarTapped: (BurgerModel) -> Unit,
    val onSearchTextChanged: (String) -> Unit,
    val onChipTapped: (BurgerFilterId) -> Unit,
    val onClearFilter: (BurgerFilterId) -> Unit,
    val onFavouritesFilterTapped: () -> Unit,
    val onFavouriteTapped: (BurgerModel) -> Unit,
    val onShareTapped: (url: String, title: String) -> Unit,
    val onRefresh: () -> Unit,
    /** Try the first load again after it failed. */
    val onRetry: () -> Unit,
    val onFilterValuesSelected: (List<String>, BurgerFilterId) -> Unit,
    val onDistanceSelected: (Double) -> Unit,
    val onPriceSelected: (Double) -> Unit,
    /** The snackbar was shown or a sheet was dismissed. */
    val onRouteFinished: () -> Unit,
)

/**
 * Port of iOS `BurgerListView`: top app bar, search and filter chips over the loading view or the burgers.
 * As on iOS there is no empty or error message. The top app bar hides while the list scrolls down.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BurgerListScreen(
    state: BurgerListUiState,
    favouriteIds: Set<String>,
    calendarIds: Set<String>,
    actions: BurgerListActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    AlertSnackbarEffect(
        alert = (state.route as? BurgerListDestination.Alert)?.message,
        snackbarHostState = snackbarHostState,
        onFinished = actions.onRouteFinished,
        onRetry = actions.onRefresh,
    )
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            WellingtonTopBar(onBack = onBack, title = stringResource(R.string.burger_wellington), scrollBehavior = scrollBehavior) {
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
                placeholder = R.string.search_burgers,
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
                PullToRefreshBox(isRefreshing = state.isRefreshing || state.isLocating, onRefresh = actions.onRefresh, modifier = Modifier.weight(1f)) {
                    if (state.loadFailed) {
                        LoadFailedView(onRetry = actions.onRetry)
                        return@PullToRefreshBox
                    }
                    if (state.burgers.isEmpty()) {
                        EmptyListView(text = stringResource(R.string.no_burgers_found))
                        return@PullToRefreshBox
                    }
                    AdaptiveCardList(items = state.burgers, key = { it.id }, scrollToTopRequests = state.scrollToTopRequests) { burger ->
                        BurgerCard(
                            burger = burger,
                            isFavourited = burger.id in favouriteIds,
                            isInCalendar = burger.id in calendarIds,
                            onCardTapped = { actions.onBurgerTapped(burger) },
                            onFavouriteTapped = { actions.onFavouriteTapped(burger) },
                            onCalendarTapped = { actions.onCalendarTapped(burger) },
                            onShareTapped = { actions.onShareTapped(it, burger.name) },
                        )
                    }
                }
            }
        }
    }
    SheetFor(route = state.route, actions = actions)
}

@Composable
private fun SheetFor(route: BurgerListDestination?, actions: BurgerListActions) {
    when (route) {
        is BurgerListDestination.FilterOptions -> FilterOptionsSheet(
            title = stringResource(
                when (route.id) {
                    BurgerFilterId.Protein -> R.string.proteins
                    BurgerFilterId.BeerMatches -> R.string.beers
                    else -> R.string.restrictions
                },
            ),
            options = route.options,
            initiallySelected = route.selected,
            onApply = { actions.onFilterValuesSelected(it, route.id) },
            onDismiss = actions.onRouteFinished,
        )
        is BurgerListDestination.Distance -> DistanceFilterSheet(
            distanceKm = route.distanceKm,
            onApply = actions.onDistanceSelected,
            onDismiss = actions.onRouteFinished,
        )
        is BurgerListDestination.Price -> PriceFilterSheet(
            selectedPrice = route.selectedPrice,
            min = route.min,
            max = route.max,
            onApply = actions.onPriceSelected,
            onDismiss = actions.onRouteFinished,
        )
        is BurgerListDestination.Alert, is BurgerListDestination.EditCalendar, null -> Unit
    }
}

@Preview(name = "BurgerListScreen light")
@Preview(name = "BurgerListScreen dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun BurgerListScreenPreview() {
    WellingtonEventsTheme {
        BurgerListScreen(
            state = BurgerListUiState(isLoading = false),
            favouriteIds = emptySet(),
            calendarIds = emptySet(),
            actions = BurgerListActions({}, {}, {}, {}, {}, {}, {}, { _, _ -> }, {}, {}, { _, _ -> }, {}, {}, {}),
            onBack = {},
        )
    }
}
