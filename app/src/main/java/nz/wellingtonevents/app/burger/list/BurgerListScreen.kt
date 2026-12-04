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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import nz.wellingtonevents.app.actions.LocalBurgerActionsManager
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
import nz.wellingtonevents.app.location.rememberHasLocationPermission
import nz.wellingtonevents.app.utils.AdaptiveCardList
import nz.wellingtonevents.app.utils.FavouritesFilterToggle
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
    val calendarAccess = rememberCalendarAccess { burgerId, _ ->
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
    BurgerListScreen(
        state = state,
        favouriteIds = favouriteIds,
        calendarIds = calendarIds,
        isLocationAuthorised = rememberHasLocationPermission(),
        actions = BurgerListActions(
            onBurgerTapped = onBurgerTapped,
            onCalendarTapped = { calendarAccess.request(it.id) },
            onSearchTextChanged = viewModel::onSearchTextChanged,
            onChipTapped = viewModel::onChipTapped,
            onClearFilter = { viewModel.clearFilters(listOf(it)) },
            onFavouritesFilterTapped = viewModel::didTapFavouritesFilter,
            onFavouriteTapped = viewModel::onFavouriteTapped,
            onShareTapped = context::shareUrl,
            onRefresh = viewModel::refresh,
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
    val onShareTapped: (String) -> Unit,
    val onRefresh: () -> Unit,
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
    isLocationAuthorised: Boolean,
    actions: BurgerListActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val message = (state.route as? BurgerListDestination.Alert)?.message?.let { stringResource(it.message) }
    val onRouteFinished by rememberUpdatedState(actions.onRouteFinished)
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onRouteFinished()
        }
    }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            WellingtonTopBar(onBack = onBack, scrollBehavior = scrollBehavior) {
                FavouritesFilterToggle(
                    isFavouritesFilterOn = state.isFavouritesFilterOn,
                    onFavouritesFilterTapped = actions.onFavouritesFilterTapped,
                    enabled = !state.isBusy,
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
                enabled = !state.isBusy,
                modifier = Modifier.padding(horizontal = Spacing.large),
            )
            FilterChipRow(
                chips = state.chips(isLocationAuthorised),
                onChipTapped = actions.onChipTapped,
                onClearTapped = actions.onClearFilter,
                enabled = !state.isBusy,
            )
            if (state.isLoading) {
                LoadingView(Modifier.weight(1f))
            } else {
                PullToRefreshBox(isRefreshing = state.isRefreshing, onRefresh = actions.onRefresh, modifier = Modifier.weight(1f)) {
                    AdaptiveCardList(items = state.burgers, key = { it.id }, scrollToTopRequests = state.scrollToTopRequests) { burger ->
                        BurgerCard(
                            burger = burger,
                            isFavourited = burger.id in favouriteIds,
                            isInCalendar = burger.id in calendarIds,
                            onCardTapped = { actions.onBurgerTapped(burger) },
                            onFavouriteTapped = { actions.onFavouriteTapped(burger) },
                            onCalendarTapped = { actions.onCalendarTapped(burger) },
                            onShareTapped = actions.onShareTapped,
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
            isLocationAuthorised = true,
            actions = BurgerListActions({}, {}, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }, {}, {}, {}),
            onBack = {},
        )
    }
}
