package nz.wellingtonevents.app.burger.list

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.actions.BurgerActionsManager
import nz.wellingtonevents.app.actions.BurgerCalendarEdit
import nz.wellingtonevents.app.alerts.AlertMessage
import nz.wellingtonevents.app.burger.BurgerFilters
import nz.wellingtonevents.app.burger.BurgerModel
import nz.wellingtonevents.app.burger.BurgerRepository
import nz.wellingtonevents.app.burger.BurgerRepositoryError
import nz.wellingtonevents.app.filters.BeerMatchesFilter
import nz.wellingtonevents.app.filters.BurgerDistanceFilter
import nz.wellingtonevents.app.filters.BurgerFavouritesFilter
import nz.wellingtonevents.app.filters.BurgerFilter
import nz.wellingtonevents.app.filters.BurgerFilterId
import nz.wellingtonevents.app.filters.BurgerSearchFilter
import nz.wellingtonevents.app.filters.ChipTitle
import nz.wellingtonevents.app.filters.DietaryRestrictionsFilter
import nz.wellingtonevents.app.filters.FilterChipModel
import nz.wellingtonevents.app.filters.PriceFilter
import nz.wellingtonevents.app.filters.ProteinFilter
import nz.wellingtonevents.app.filters.SEARCH_TEXT_KEY
import nz.wellingtonevents.app.filters.SidesFilter
import nz.wellingtonevents.app.filters.applying
import nz.wellingtonevents.app.filters.debouncedSearch
import nz.wellingtonevents.app.filters.distanceChip
import nz.wellingtonevents.app.filters.optionsChip
import nz.wellingtonevents.app.filters.replacing
import nz.wellingtonevents.app.filters.selectedFilter
import nz.wellingtonevents.app.filters.toggling
import nz.wellingtonevents.app.filters.withSearch
import nz.wellingtonevents.app.location.DistanceCalculator
import nz.wellingtonevents.app.location.LocationProvider
import nz.wellingtonevents.app.network.CachePolicy
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** What the burger list presents on top of itself (iOS `BurgerListViewModel.Destination`). */
sealed interface BurgerListDestination {
    /** A snackbar message; the screen calls [BurgerListViewModel.resetRoute] once it has been shown. */
    data class Alert(val message: AlertMessage) : BurgerListDestination

    /** The multi-select sheet for [id] (restrictions, proteins or beers), with the feed's [options]. */
    data class FilterOptions(val id: BurgerFilterId, val options: List<String>, val selected: List<String>) : BurgerListDestination

    /** The Distance sheet, opened on the applied distance (0 when none). */
    data class Distance(val distanceKm: Double) : BurgerListDestination

    /** The Price sheet: a slider from [min] to [max] NZD, opened on [selectedPrice]. */
    data class Price(val selectedPrice: Double, val min: Double, val max: Double) : BurgerListDestination

    data class EditCalendar(val edit: BurgerCalendarEdit) : BurgerListDestination
}

data class BurgerListUiState(
    /** The first load: the brand fountain replaces the list. */
    val isLoading: Boolean = true,
    /** A pull to refresh: the list stays, under the refresh indicator. */
    val isRefreshing: Boolean = false,
    /** The burgers couldn't be fetched and there is nothing to show. */
    val loadFailed: Boolean = false,
    /** A distance was applied and the app is waiting for the user's location. */
    val isLocating: Boolean = false,
    val burgers: List<BurgerModel> = emptyList(),
    val searchText: String = "",
    val selectedFilters: List<BurgerFilter> = emptyList(),
    val route: BurgerListDestination? = null,
    /** Increments each time the filters are applied; the list scrolls to the top when it changes. */
    val scrollToTopRequests: Int = 0,
) {
    val isFavouritesFilterOn: Boolean get() = isSelected(BurgerFilterId.Favorited)

    fun isSelected(id: BurgerFilterId): Boolean = selectedFilters.any { it.id == id }

    /** The chip row, in iOS order. */
    val chips: List<FilterChipModel<BurgerFilterId>> get() = buildList {
        add(
            optionsChip(
                BurgerFilterId.DietaryRestrictions,
                R.string.restrictions,
                selectedFilters.selectedFilter<DietaryRestrictionsFilter>()?.restrictions,
            ),
        )
        add(
            optionsChip(
                BurgerFilterId.Protein,
                R.string.proteins,
                selectedFilters.selectedFilter<ProteinFilter>()?.proteins,
            ),
        )
        add(distanceChip(BurgerFilterId.Distance, selectedFilters.selectedFilter<BurgerDistanceFilter>()?.distanceKm))
        val maxPrice = selectedFilters.selectedFilter<PriceFilter>()?.maxPrice
        val priceTitle = maxPrice?.let { ChipTitle.MaxPrice(it) } ?: ChipTitle.Plain(R.string.price)
        add(FilterChipModel(BurgerFilterId.Price, priceTitle, isSelected = maxPrice != null, hasOptions = true))
        add(
            optionsChip(
                BurgerFilterId.BeerMatches,
                R.string.beers,
                selectedFilters.selectedFilter<BeerMatchesFilter>()?.beerMatches,
            ),
        )
        add(
            FilterChipModel(
                BurgerFilterId.SidesIncluded,
                ChipTitle.Plain(R.string.with_sides_2),
                isSelected(BurgerFilterId.SidesIncluded),
                hasOptions = false,
            ),
        )
    }
}

/** Port of iOS `BurgerListViewModel`. */
class BurgerListViewModel(
    private val repository: BurgerRepository,
    private val actionsManager: BurgerActionsManager,
    private val locationProvider: LocationProvider,
    private val distanceCalculator: DistanceCalculator,
    private val minimumLoadingDuration: Duration = MINIMUM_LOADING_DURATION,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val _uiState = MutableStateFlow(BurgerListUiState(searchText = savedStateHandle[SEARCH_TEXT_KEY] ?: ""))
    val uiState: StateFlow<BurgerListUiState> = _uiState.asStateFlow()

    private val searchText = MutableStateFlow(_uiState.value.searchText)
    private var allBurgers: List<BurgerModel> = emptyList()
    private var feedFilters: BurgerFilters? = null
    private var fetchJob: Job? = null
    private var distanceJob: Job? = null

    init {
        viewModelScope.launch {
            searchText.debouncedSearch().collect(::didTypeSearch)
        }
        launchFetch(isRefresh = false, CachePolicy.UseCacheIfFresh)
    }

    /** Pull to refresh: fetches from the network even with today's cache, under the refresh indicator. */
    fun refresh() = launchFetch(isRefresh = true, CachePolicy.ReloadIgnoringCache)

    /** Tries the first load again after it failed. */
    fun retry() = launchFetch(isRefresh = false, CachePolicy.UseCacheIfFresh)

    fun onSearchTextChanged(text: String) {
        savedStateHandle[SEARCH_TEXT_KEY] = text
        _uiState.update { it.copy(searchText = text) }
        searchText.value = text
    }

    /** Toggles the favourites filter with a snapshot of the current favourites. */
    fun didTapFavouritesFilter() {
        val favouriteIds = actionsManager.favourites.value.mapTo(HashSet()) { it.id }
        applyFilters(_uiState.value.selectedFilters.toggling(BurgerFavouritesFilter(favouriteIds)))
    }

    /** With Sides toggles; the other chips open their sheet. */
    fun onChipTapped(id: BurgerFilterId) {
        when (id) {
            BurgerFilterId.SidesIncluded -> applyFilters(_uiState.value.selectedFilters.toggling(SidesFilter))
            BurgerFilterId.DietaryRestrictions -> expandFilter(id, feedFilters?.dietaryRequirements.orEmpty())
            BurgerFilterId.Protein -> expandFilter(id, feedFilters?.proteins.orEmpty())
            BurgerFilterId.BeerMatches -> expandFilter(id, feedFilters?.beerMatch.orEmpty())
            BurgerFilterId.Distance -> showDistanceSelector()
            BurgerFilterId.Price -> showPriceSelector()
            BurgerFilterId.Favorited, BurgerFilterId.Search -> Unit
        }
    }

    /** Replaces the restrictions, proteins or beers filter with [values]. */
    fun didSelectFilterValues(values: List<String>, id: BurgerFilterId) {
        val filter = when (id) {
            BurgerFilterId.DietaryRestrictions -> DietaryRestrictionsFilter(values)
            BurgerFilterId.BeerMatches -> BeerMatchesFilter(values)
            BurgerFilterId.Protein -> ProteinFilter(values)
            else -> return
        }
        applyFilters(_uiState.value.selectedFilters.replacing(filter))
    }

    /** Applies the distance from where the user is now; with no location the filter matches nothing, as on iOS. */
    fun didSelectDistance(distanceKm: Double) {
        resetRoute()
        distanceJob?.cancel()
        // Lazy, so distanceJob is this job before its body runs: the main dispatcher can run it inline.
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            _uiState.update { it.copy(isLocating = true) }
            try {
                val filter = BurgerDistanceFilter(distanceKm, locationProvider.currentLocation(), distanceCalculator)
                applyFilters(_uiState.value.selectedFilters.replacing(filter))
            } finally {
                if (distanceJob == coroutineContext[Job]) _uiState.update { it.copy(isLocating = false) }
            }
        }
        distanceJob = job
        job.start()
    }

    fun didSelectPrice(maxPrice: Double) {
        resetRoute()
        applyFilters(_uiState.value.selectedFilters.replacing(PriceFilter(maxPrice)))
    }

    fun clearFilters(ids: Collection<BurgerFilterId>) {
        if (BurgerFilterId.Distance in ids) distanceJob?.cancel()
        applyFilters(_uiState.value.selectedFilters.filterNot { it.id in ids })
    }

    fun onFavouriteTapped(burger: BurgerModel) {
        viewModelScope.launch {
            actionsManager.toggleFavourite(burger, ::showAlert)
            didFavoriteBurger()
        }
    }

    /** iOS `presentEditCalendar`: opens the calendar app on the burger's event, or on a new one. */
    fun onCalendarTapped(burger: BurgerModel) {
        viewModelScope.launch {
            route(BurgerListDestination.EditCalendar(BurgerCalendarEdit(burger, actionsManager.calendarEditRequest(burger))))
        }
    }

    /** Calendar access was just granted: marks the burgers that are already in the calendar. */
    fun calendarAccessGranted() {
        viewModelScope.launch { actionsManager.refreshCalendar(allBurgers) }
    }

    fun didLaunchCalendar() {
        val current = _uiState.value.route as? BurgerListDestination.EditCalendar ?: return
        route(current.copy(edit = current.edit.copy(launched = true)))
    }

    fun calendarLaunchFailed() = showAlert(AlertMessage.EditCalendarFailed)

    fun locationAccessDenied() = showAlert(AlertMessage.LocationDenied)

    /** Back from the calendar app: searches again and shows what changed. */
    fun onCalendarEditorClosed() {
        val edit = (_uiState.value.route as? BurgerListDestination.EditCalendar)?.edit ?: return
        if (!edit.launched) return
        viewModelScope.launch {
            val message = actionsManager.calendarEditFinished(edit.burger, edit.request)
            if (message != null) showAlert(message) else resetRoute()
        }
    }

    /** The feed's burger [id], for the details screen; null when it isn't loaded. */
    fun burger(id: String): BurgerModel? = allBurgers.firstOrNull { it.id == id }

    fun resetRoute() {
        _uiState.update { it.copy(route = null) }
    }

    private fun launchFetch(isRefresh: Boolean, cachePolicy: CachePolicy) {
        if (fetchJob?.isActive == true) return
        fetchJob = viewModelScope.launch { fetchBurgers(isRefresh, cachePolicy) }
    }

    /**
     * The selected filters stay on and are applied to the fetched burgers. A failed fetch keeps the burgers
     * shown and offers a retry, or marks the load as failed when there are none.
     */
    private suspend fun fetchBurgers(isRefresh: Boolean, cachePolicy: CachePolicy) = coroutineScope {
        _uiState.update { if (isRefresh) it.copy(isRefreshing = true) else it.copy(isLoading = true) }
        val minimumLoading = if (isRefresh) null else launch { delay(minimumLoadingDuration) }
        try {
            val response = repository.fetchBurgers(cachePolicy)
            allBurgers = response.burgers.distinctBy { it.id }
            feedFilters = response.filters
            _uiState.update { it.copy(burgers = allBurgers.applying(it.selectedFilters), loadFailed = false) }
        } catch (_: BurgerRepositoryError) {
            if (allBurgers.isEmpty()) _uiState.update { it.copy(loadFailed = true) } else showRefreshFailed()
        }
        actionsManager.loadFavourites()
        actionsManager.refreshCalendar(allBurgers)
        minimumLoading?.join()
        _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
    }

    /** iOS `expandFilter`: no sheet when the feed has no values for [id]. */
    private fun expandFilter(id: BurgerFilterId, options: List<String>) {
        if (options.isEmpty()) return
        val selected = when (id) {
            BurgerFilterId.DietaryRestrictions -> _uiState.value.selectedFilters.selectedFilter<DietaryRestrictionsFilter>()?.restrictions
            BurgerFilterId.BeerMatches -> _uiState.value.selectedFilters.selectedFilter<BeerMatchesFilter>()?.beerMatches
            BurgerFilterId.Protein -> _uiState.value.selectedFilters.selectedFilter<ProteinFilter>()?.proteins
            else -> null
        }
        route(BurgerListDestination.FilterOptions(id, options.distinct(), selected.orEmpty()))
    }

    private fun showDistanceSelector() {
        val distance = _uiState.value.selectedFilters.selectedFilter<BurgerDistanceFilter>()?.distanceKm
        route(BurgerListDestination.Distance(distance ?: 0.0))
    }

    /** Opens on the applied maximum, else the feed's highest price; 0 to 0 without a feed, as on iOS. */
    private fun showPriceSelector() {
        val range = feedFilters?.priceRange
        val applied = _uiState.value.selectedFilters.selectedFilter<PriceFilter>()?.maxPrice
        route(BurgerListDestination.Price(selectedPrice = applied ?: range?.max ?: 0.0, min = range?.min ?: 0.0, max = range?.max ?: 0.0))
    }

    private fun didTypeSearch(text: String) =
        applyFilters(_uiState.value.selectedFilters.withSearch(text, BurgerFilterId.Search, ::BurgerSearchFilter))

    /**
     * With the favourites filter on, removes burgers that were just un-favourited and renews the filter's
     * snapshot, so a later search, chip or refresh doesn't bring them back.
     */
    private fun didFavoriteBurger() {
        if (!_uiState.value.isFavouritesFilterOn) return
        val filter = BurgerFavouritesFilter(actionsManager.favourites.value.mapTo(HashSet()) { it.id })
        _uiState.update { state ->
            state.copy(
                selectedFilters = state.selectedFilters.replacing(filter),
                burgers = state.burgers.filter(filter::matches),
            )
        }
    }

    private fun applyFilters(selected: List<BurgerFilter>) {
        _uiState.update {
            it.copy(
                selectedFilters = selected,
                burgers = allBurgers.applying(selected),
                scrollToTopRequests = it.scrollToTopRequests + 1,
            )
        }
    }

    private fun showAlert(message: AlertMessage) = route(BurgerListDestination.Alert(message))

    /** Offers a retry, unless a sheet or another message is up: a background refetch must not close it. */
    private fun showRefreshFailed() {
        _uiState.update { if (it.route == null) it.copy(route = BurgerListDestination.Alert(AlertMessage.RefreshFailed)) else it }
    }

    private fun route(destination: BurgerListDestination) {
        _uiState.update { it.copy(route = destination) }
    }

    companion object {
        /** The first-load screen stays at least this long, so a fetch from the cache doesn't flash it. */
        val MINIMUM_LOADING_DURATION = 500.milliseconds
    }
}
