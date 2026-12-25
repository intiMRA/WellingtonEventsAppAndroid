package nz.wellingtonevents.app.events.list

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
import nz.wellingtonevents.app.actions.ActionsManager
import nz.wellingtonevents.app.actions.CalendarToggleResult
import nz.wellingtonevents.app.alerts.AlertMessage
import nz.wellingtonevents.app.filters.ChipTitle
import nz.wellingtonevents.app.filters.DatesSelection
import nz.wellingtonevents.app.filters.DistanceFilter
import nz.wellingtonevents.app.filters.EventFilter
import nz.wellingtonevents.app.filters.EventTypesFilter
import nz.wellingtonevents.app.filters.FavouritesFilter
import nz.wellingtonevents.app.filters.FilterChipModel
import nz.wellingtonevents.app.filters.FilterId
import nz.wellingtonevents.app.filters.MultipleDatesFilter
import nz.wellingtonevents.app.filters.OneOfFilter
import nz.wellingtonevents.app.filters.SEARCH_TEXT_KEY
import nz.wellingtonevents.app.filters.optionsChip
import nz.wellingtonevents.app.filters.QuickDateType
import nz.wellingtonevents.app.filters.SourcesFilter
import nz.wellingtonevents.app.filters.applying
import nz.wellingtonevents.app.filters.clearing
import nz.wellingtonevents.app.filters.datesChip
import nz.wellingtonevents.app.filters.datesSelection
import nz.wellingtonevents.app.filters.debouncedSearch
import nz.wellingtonevents.app.filters.distanceChip
import nz.wellingtonevents.app.filters.distanceKm
import nz.wellingtonevents.app.filters.replacing
import nz.wellingtonevents.app.filters.selectedFilter
import nz.wellingtonevents.app.filters.toggling
import nz.wellingtonevents.app.filters.withDates
import nz.wellingtonevents.app.filters.withSearch
import nz.wellingtonevents.app.location.DistanceCalculator
import nz.wellingtonevents.app.location.LocationProvider
import nz.wellingtonevents.app.network.CachePolicy
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.network.EventsRepository
import nz.wellingtonevents.app.network.EventsRepositoryError
import nz.wellingtonevents.app.network.Filters
import nz.wellingtonevents.app.network.upcomingSorted
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** What the events list presents on top of itself (iOS `ListViewModel.Destination`). */
sealed interface ListDestination {
    /** A snackbar message; the screen calls [ListViewModel.resetRoute] once it has been shown. */
    data class Alert(val message: AlertMessage) : ListDestination

    /** The multi-select sheet for [id] (sources or event types), with the feed's [options] in feed order. */
    data class FilterOptions(val id: FilterId, val options: List<String>, val selected: List<String>) : ListDestination

    /** The Dates sheet, opened on the applied range (today when none) and quick date. */
    data class Dates(val selection: DatesSelection) : ListDestination

    /** The Distance sheet, opened on the applied distance (0 when none). */
    data class Distance(val distanceKm: Double) : ListDestination

    /** The date picker for adding [event], which has several dates, to the calendar. */
    data class CalendarDates(val event: EventInfo) : ListDestination

    /** The report sheet for [event], offering [eventTypes]: every category in the feed, sorted. */
    data class ReportCategory(val event: EventInfo, val eventTypes: List<String>) : ListDestination
}

data class ListUiState(
    /** The first load: the brand fountain replaces the list. */
    val isLoading: Boolean = true,
    /** A pull to refresh or a resume refetch: the list stays, under the refresh indicator. */
    val isRefreshing: Boolean = false,
    /** The feed couldn't be fetched and there is nothing to show. */
    val loadFailed: Boolean = false,
    /** A distance was applied and the app is waiting for the user's location. */
    val isLocating: Boolean = false,
    val events: List<EventInfo> = emptyList(),
    val searchText: String = "",
    val selectedFilters: List<EventFilter> = emptyList(),
    val displayFilters: Set<FilterId> = DEFAULT_DISPLAY_FILTERS,
    val route: ListDestination? = null,
    /** Increments each time the filters are applied; the list scrolls to the top when it changes. */
    val scrollToTopRequests: Int = 0,
) {
    val isFavouritesFilterOn: Boolean get() = selectedFilters.any { it.id == FilterId.Favorited }

    fun isSelected(id: FilterId): Boolean = selectedFilters.any { it.id == id }

    /** The chip row, in iOS order. */
    val chips: List<FilterChipModel<FilterId>> get() = buildList {
        add(selectedFilters.datesChip())
        if (FilterId.EventType in displayFilters) {
            val labels = selectedFilters.selectedFilter<EventTypesFilter>()?.labels
            add(optionsChip(FilterId.EventType, R.string.event_types, labels))
        }
        add(selectedFilters.distanceChip())
        if (FilterId.Source in displayFilters) {
            val sources = selectedFilters.selectedFilter<SourcesFilter>()?.sources
            add(optionsChip(FilterId.Source, R.string.sources, sources))
        }
        add(FilterChipModel(FilterId.OneOf, ChipTitle.Plain(R.string.happening_once), isSelected(FilterId.OneOf), hasOptions = false))
        add(
            FilterChipModel(
                FilterId.MultipleDates,
                ChipTitle.Plain(R.string.multiple_dates),
                isSelected(FilterId.MultipleDates),
                hasOptions = false,
            ),
        )
    }

    companion object {
        val DEFAULT_DISPLAY_FILTERS = setOf(
            FilterId.Date,
            FilterId.Distance,
            FilterId.Favorited,
            FilterId.OneOf,
            FilterId.QuickDate,
            FilterId.Search,
            FilterId.MultipleDates,
        )
    }
}

/** Port of iOS `ListViewModel` for the Events tab. */
class ListViewModel(
    private val repository: EventsRepository,
    private val actionsManager: ActionsManager,
    private val locationProvider: LocationProvider,
    private val distanceCalculator: DistanceCalculator,
    private val clock: Clock,
    private val minimumLoadingDuration: Duration = MINIMUM_LOADING_DURATION,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val _uiState = MutableStateFlow(ListUiState(searchText = savedStateHandle[SEARCH_TEXT_KEY] ?: ""))
    val uiState: StateFlow<ListUiState> = _uiState.asStateFlow()

    private val searchText = MutableStateFlow(_uiState.value.searchText)
    private var allEvents: List<EventInfo> = emptyList()
    private var feedFilters: Filters? = null

    /** The day the shown feed was loaded; another screen's fetch can refresh the cache without this list. */
    private var loadedOn: LocalDate? = null
    private var fetchJob: Job? = null
    private var distanceJob: Job? = null

    init {
        viewModelScope.launch {
            searchText.debouncedSearch().collect(::didTypeSearch)
        }
        setup()
    }

    /** Fetches the feed (today's cache when there is one) behind the loading screen. */
    fun setup() = launchFetch(isRefresh = false, CachePolicy.UseCacheIfFresh)

    /** Pull to refresh: fetches from the network even with today's cache, under the refresh indicator only. */
    fun refresh() = launchFetch(isRefresh = true, CachePolicy.ReloadIgnoringCache)

    /**
     * When the app comes back, refetches only if the cache or the list shown isn't from today, as a refresh when
     * a list is already loaded; an unreadable cache date keeps the list.
     */
    fun appBecameActive() {
        viewModelScope.launch {
            if (fetchJob?.isActive == true) return@launch
            val isCacheFromToday = try {
                repository.canFetchFromCache()
            } catch (_: EventsRepositoryError) {
                return@launch
            }
            if (!isCacheFromToday || loadedOn != LocalDate.now(clock)) {
                launchFetch(isRefresh = allEvents.isNotEmpty(), CachePolicy.UseCacheIfFresh)
            }
        }
    }

    fun onSearchTextChanged(text: String) {
        savedStateHandle[SEARCH_TEXT_KEY] = text
        _uiState.update { it.copy(searchText = text) }
        searchText.value = text
    }

    /** Toggles the favourites filter with a snapshot of the current favourites. */
    fun didTapFavouritesFilter() {
        val favouriteIds = actionsManager.favourites.value.mapTo(HashSet()) { it.id }
        applyFilters(_uiState.value.selectedFilters.toggling(FavouritesFilter(favouriteIds)))
    }

    /** Happening once and Multiple dates toggle; the other chips open their sheet. */
    fun onChipTapped(id: FilterId) {
        when (id) {
            FilterId.OneOf -> applyFilters(_uiState.value.selectedFilters.toggling(OneOfFilter))
            FilterId.MultipleDates -> applyFilters(_uiState.value.selectedFilters.toggling(MultipleDatesFilter))
            FilterId.Date, FilterId.QuickDate -> showDatesSelector()
            FilterId.Distance -> showDistanceSelector()
            FilterId.EventType -> expandFilter(FilterId.EventType, feedFilters?.eventTypes.orEmpty())
            FilterId.Source -> expandFilter(FilterId.Source, feedFilters?.sources.orEmpty())
            FilterId.Favorited, FilterId.Search -> Unit
        }
    }

    fun onFavouriteTapped(event: EventInfo) {
        viewModelScope.launch {
            actionsManager.toggleFavourite(event, ::showErrorAlert)
            didFavoriteEvent()
        }
    }

    /**
     * Calendar permissions granted: removes [event] from the calendar when it's there, else adds it (after
     * a date is picked when it has several), as the iOS card does.
     */
    fun onCalendarTapped(event: EventInfo) {
        viewModelScope.launch {
            when (actionsManager.toggleCalendar(event, ::showErrorAlert)) {
                CalendarToggleResult.Removed -> showAlert(AlertMessage.DeleteCalendarSuccess)
                CalendarToggleResult.Added -> showAlert(AlertMessage.AddCalendarSuccess)
                CalendarToggleResult.NeedsDate -> route(ListDestination.CalendarDates(event))
                CalendarToggleResult.Unchanged -> Unit
            }
        }
    }

    /** The user declined the calendar permissions. */
    fun calendarAccessDenied() = showErrorAlert(AlertMessage.CalendarDenied)

    fun locationAccessDenied() = showErrorAlert(AlertMessage.LocationDenied)

    /** A date was picked for [event] in the multiple-dates picker. */
    fun didPickCalendarDate(event: EventInfo, date: LocalDateTime) {
        resetRoute()
        viewModelScope.launch {
            if (actionsManager.addToCalendar(event, date, ::showErrorAlert)) showAlert(AlertMessage.AddCalendarSuccess)
        }
    }

    fun onReportTapped(event: EventInfo) = route(ListDestination.ReportCategory(event, allCategories()))

    /** The feed's event [id], for the details screen; null when it isn't loaded. */
    fun event(id: String): EventInfo? = allEvents.firstOrNull { it.id == id }

    /** Replaces the source or event type filter with [values]. An empty list matches nothing, as on iOS. */
    fun didSelectFilterValues(values: List<String>, id: FilterId) {
        val filter = when (id) {
            FilterId.Source -> SourcesFilter(values)
            FilterId.EventType -> EventTypesFilter(values)
            else -> return
        }
        applyFilters(_uiState.value.selectedFilters.replacing(filter))
    }

    /** Applies a quick date when there is one, else the date range; [endDate] before [startDate] is the caller's to fix. */
    fun didSelectDates(startDate: LocalDate, endDate: LocalDate, quickDate: QuickDateType?) {
        resetRoute()
        applyFilters(_uiState.value.selectedFilters.withDates(DatesSelection(startDate, endDate, quickDate), clock))
    }

    /** Applies the distance from where the user is now; with no location the filter matches nothing, as on iOS. */
    fun didSelectDistance(distanceKm: Double) {
        resetRoute()
        distanceJob?.cancel()
        // Lazy, so distanceJob is this job before its body runs: the main dispatcher can run it inline.
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            _uiState.update { it.copy(isLocating = true) }
            try {
                val filter = DistanceFilter(distanceKm, locationProvider.currentLocation(), distanceCalculator)
                applyFilters(_uiState.value.selectedFilters.replacing(filter))
            } finally {
                if (distanceJob == coroutineContext[Job]) _uiState.update { it.copy(isLocating = false) }
            }
        }
        distanceJob = job
        job.start()
    }

    /** Clears the given filters; clearing Date also clears QuickDate. */
    fun clearFilters(ids: Collection<FilterId>) {
        if (FilterId.Distance in ids) distanceJob?.cancel()
        applyFilters(_uiState.value.selectedFilters.clearing(ids))
    }

    fun resetRoute() {
        _uiState.update { it.copy(route = null) }
    }

    private fun launchFetch(isRefresh: Boolean, cachePolicy: CachePolicy) {
        if (fetchJob?.isActive == true) return
        fetchJob = viewModelScope.launch { fetchEvents(isRefresh, cachePolicy) }
    }

    /**
     * The selected filters stay on and are applied to the fetched events. A failed fetch keeps the events shown
     * and offers a retry, or marks the load as failed when there are none.
     */
    private suspend fun fetchEvents(isRefresh: Boolean, cachePolicy: CachePolicy) = coroutineScope {
        _uiState.update { if (isRefresh) it.copy(isRefreshing = true) else it.copy(isLoading = true) }
        val minimumLoading = if (isRefresh) null else launch { delay(minimumLoadingDuration) }
        try {
            val response = repository.fetchEvents(cachePolicy)
            allEvents = response.events.upcomingSorted()
            loadedOn = LocalDate.now(clock)
            feedFilters = response.filters
            val feedFilters = if (response.filters != null) setOf(FilterId.EventType, FilterId.Source) else emptySet()
            _uiState.update {
                it.copy(
                    events = allEvents.applying(it.selectedFilters),
                    displayFilters = it.displayFilters + feedFilters,
                    loadFailed = false,
                )
            }
        } catch (_: EventsRepositoryError) {
            if (allEvents.isEmpty()) _uiState.update { it.copy(loadFailed = true) } else showRefreshFailed()
        }
        actionsManager.setUp(allEvents)
        minimumLoading?.join()
        _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
    }

    /** iOS `expandFilter`: no sheet when the feed has no values for [id]. */
    private fun expandFilter(id: FilterId, options: List<String>) {
        if (options.isEmpty()) return
        val selected = when (id) {
            FilterId.Source -> _uiState.value.selectedFilters.selectedFilter<SourcesFilter>()?.sources
            FilterId.EventType -> _uiState.value.selectedFilters.selectedFilter<EventTypesFilter>()?.labels
            else -> null
        }
        route(ListDestination.FilterOptions(id, options.distinct(), selected.orEmpty()))
    }

    private fun showDatesSelector() =
        route(ListDestination.Dates(_uiState.value.selectedFilters.datesSelection(LocalDate.now(clock))))

    private fun showDistanceSelector() = route(ListDestination.Distance(_uiState.value.selectedFilters.distanceKm ?: 0.0))

    /** iOS `allCategories`: the events' labels and the feed's event types, once each, sorted. */
    private fun allCategories(): List<String> =
        (allEvents.flatMap { it.labels } + feedFilters?.eventTypes.orEmpty()).distinct().sorted()

    private fun route(destination: ListDestination) {
        _uiState.update { it.copy(route = destination) }
    }

    private fun didTypeSearch(text: String) = applyFilters(_uiState.value.selectedFilters.withSearch(text))

    /**
     * With the favourites filter on, removes events that were just un-favourited and renews the filter's
     * snapshot, so a later search, chip or refresh doesn't bring them back.
     */
    private fun didFavoriteEvent() {
        if (!_uiState.value.isFavouritesFilterOn) return
        val filter = FavouritesFilter(actionsManager.favourites.value.mapTo(HashSet()) { it.id })
        _uiState.update { state ->
            state.copy(
                selectedFilters = state.selectedFilters.replacing(filter),
                events = state.events.filter(filter::matches),
            )
        }
    }

    private fun applyFilters(selected: List<EventFilter>) {
        _uiState.update {
            it.copy(
                selectedFilters = selected,
                events = allEvents.applying(selected),
                scrollToTopRequests = it.scrollToTopRequests + 1,
            )
        }
    }

    /** Offers a retry, unless a sheet or another message is up: a background refetch must not close it. */
    private fun showRefreshFailed() {
        _uiState.update { if (it.route == null) it.copy(route = ListDestination.Alert(AlertMessage.RefreshFailed)) else it }
    }

    private fun showErrorAlert(alert: AlertMessage) = showAlert(alert)

    private fun showAlert(alert: AlertMessage) = route(ListDestination.Alert(alert))

    companion object {
        /** The first-load screen stays at least this long, so a fetch from the cache doesn't flash it. */
        val MINIMUM_LOADING_DURATION = 500.milliseconds
    }
}
