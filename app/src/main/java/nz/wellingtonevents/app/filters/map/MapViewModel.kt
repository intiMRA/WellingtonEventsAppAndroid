package nz.wellingtonevents.app.filters.map

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import nz.wellingtonevents.app.actions.ActionsManager
import nz.wellingtonevents.app.actions.CalendarToggleResult
import nz.wellingtonevents.app.alerts.AlertMessage
import nz.wellingtonevents.app.filters.DatesSelection
import nz.wellingtonevents.app.filters.DistanceFilter
import nz.wellingtonevents.app.filters.EventFilter
import nz.wellingtonevents.app.filters.FavouritesFilter
import nz.wellingtonevents.app.filters.FilterChipModel
import nz.wellingtonevents.app.filters.FilterId
import nz.wellingtonevents.app.filters.QuickDateFilter
import nz.wellingtonevents.app.filters.QuickDateType
import nz.wellingtonevents.app.filters.SEARCH_TEXT_KEY
import nz.wellingtonevents.app.filters.applying
import nz.wellingtonevents.app.filters.clearing
import nz.wellingtonevents.app.filters.datesChip
import nz.wellingtonevents.app.filters.datesSelection
import nz.wellingtonevents.app.filters.debouncedSearch
import nz.wellingtonevents.app.filters.distanceChip
import nz.wellingtonevents.app.filters.distanceKm
import nz.wellingtonevents.app.filters.replacing
import nz.wellingtonevents.app.filters.toggling
import nz.wellingtonevents.app.filters.withDates
import nz.wellingtonevents.app.filters.withSearch
import nz.wellingtonevents.app.location.DistanceCalculator
import nz.wellingtonevents.app.location.LocationProvider
import nz.wellingtonevents.app.network.CachePolicy
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.network.EventsRepository
import nz.wellingtonevents.app.network.EventsRepositoryError
import nz.wellingtonevents.app.network.Location
import nz.wellingtonevents.app.network.upcomingSorted
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime

/** The events at one location: one pin on the map (iOS `MapEventtModel`). [id] is the location. */
data class MapPin(val id: String, val location: Location, val events: List<EventInfo>) {
    val isOneEvent: Boolean get() = events.size == 1
}

/** What the map presents on top of itself (iOS `MapViewModel.Destination`). */
sealed interface MapDestination {
    /** A snackbar message; the screen calls [MapViewModel.resetRoute] once it has been shown. */
    data class Alert(val message: AlertMessage) : MapDestination

    /** The cards sheet for the group pin [pinId]; it shows the pin's events as they are now. */
    data class Cards(val pinId: String) : MapDestination

    data class Dates(val selection: DatesSelection) : MapDestination

    /** The Distance sheet, opened on the applied distance (0 when none). */
    data class Distance(val distanceKm: Double) : MapDestination

    /** The date picker for adding [event], which has several dates, to the calendar. */
    data class CalendarDates(val event: EventInfo) : MapDestination
}

data class MapUiState(
    /** The first fetch is running. */
    val isLoading: Boolean = true,
    /** A distance was applied and the app is waiting for the user's location. */
    val isLocating: Boolean = false,
    val pins: List<MapPin> = emptyList(),
    val searchText: String = "",
    val selectedFilters: List<EventFilter> = emptyList(),
    val route: MapDestination? = null,
) {
    val isFavouritesFilterOn: Boolean get() = selectedFilters.any { it.id == FilterId.Favorited }

    /** The cards sheet's events, or null when it isn't open or its pin has gone. */
    val cardsEvents: List<EventInfo>?
        get() = (route as? MapDestination.Cards)?.let { cards -> pins.firstOrNull { it.id == cards.pinId }?.events }

    /** Dates, then Distance. */
    val chips: List<FilterChipModel<FilterId>> get() = listOf(selectedFilters.datesChip(), selectedFilters.distanceChip())
}

/** Port of iOS `MapViewModel`: the feed's events as pins, with its own filters, starting on today's events. */
class MapViewModel(
    private val repository: EventsRepository,
    private val actionsManager: ActionsManager,
    private val locationProvider: LocationProvider,
    private val distanceCalculator: DistanceCalculator,
    private val clock: Clock,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        MapUiState(
            searchText = savedStateHandle[SEARCH_TEXT_KEY] ?: "",
            selectedFilters = listOf(QuickDateFilter(QuickDateType.Today, clock)),
        ),
    )
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    private val searchText = MutableStateFlow(_uiState.value.searchText)
    private var allPins: List<MapPin> = emptyList()
    private var distanceJob: Job? = null
    private var fetchJob: Job? = null

    /** The day the pins were loaded; null until a fetch succeeds. */
    private var loadedOn: LocalDate? = null

    init {
        viewModelScope.launch { searchText.debouncedSearch().collect(::didTypeSearch) }
        launchFetch()
    }

    /** When the map comes back, refetches only if the pins or the cache aren't from today. */
    fun appBecameActive() {
        viewModelScope.launch {
            if (fetchJob?.isActive == true) return@launch
            val isCacheFromToday = try {
                repository.canFetchFromCache()
            } catch (_: EventsRepositoryError) {
                return@launch
            }
            if (loadedOn != LocalDate.now(clock) || !isCacheFromToday) launchFetch()
        }
    }

    /** Fetches again after a failed fetch. */
    fun retry() = launchFetch()

    private fun launchFetch() {
        if (fetchJob?.isActive == true) return
        fetchJob = viewModelScope.launch { fetchEvents() }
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

    /** The Dates and Distance chips open their sheets; the map shows no other chips. */
    fun onChipTapped(id: FilterId) {
        val selected = _uiState.value.selectedFilters
        when (id) {
            FilterId.Date, FilterId.QuickDate -> route(MapDestination.Dates(selected.datesSelection(LocalDate.now(clock))))
            FilterId.Distance -> route(MapDestination.Distance(selected.distanceKm ?: 0.0))
            else -> Unit
        }
    }

    /** A group pin was tapped: its events open in the cards sheet. */
    fun didTapGroupPin(pinId: String) = route(MapDestination.Cards(pinId))

    /** With the favourites filter on, an event that was just un-favourited leaves the map, as on the list. */
    fun onFavouriteTapped(event: EventInfo) {
        viewModelScope.launch {
            actionsManager.toggleFavourite(event, ::showAlert)
            didFavoriteEvent()
        }
    }

    /** Calendar permissions granted: removes [event] from the calendar when it's there, else adds it. */
    fun onCalendarTapped(event: EventInfo) {
        viewModelScope.launch {
            when (actionsManager.toggleCalendar(event, ::showAlert)) {
                CalendarToggleResult.Removed -> showAlert(AlertMessage.DeleteCalendarSuccess)
                CalendarToggleResult.Added -> showAlert(AlertMessage.AddCalendarSuccess)
                CalendarToggleResult.NeedsDate -> route(MapDestination.CalendarDates(event))
                CalendarToggleResult.Unchanged -> Unit
            }
        }
    }

    fun calendarAccessDenied() = showAlert(AlertMessage.CalendarDenied)

    fun locationAccessDenied() = showAlert(AlertMessage.LocationDenied)

    /** A date was picked for [event] in the multiple-dates picker. */
    fun didPickCalendarDate(event: EventInfo, date: LocalDateTime) {
        resetRoute()
        viewModelScope.launch {
            if (actionsManager.addToCalendar(event, date, ::showAlert)) showAlert(AlertMessage.AddCalendarSuccess)
        }
    }

    /** The feed's event [id], for the details screen; null when it isn't loaded. */
    fun event(id: String): EventInfo? = allPins.firstNotNullOfOrNull { pin -> pin.events.firstOrNull { it.id == id } }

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

    fun clearFilters(ids: Collection<FilterId>) {
        if (FilterId.Distance in ids) distanceJob?.cancel()
        applyFilters(_uiState.value.selectedFilters.clearing(ids))
    }

    fun resetRoute() {
        _uiState.update { it.copy(route = null) }
    }

    /** Events without a location or a date aren't pinned; the selected filters stay applied. */
    private suspend fun fetchEvents() {
        try {
            val events = repository.fetchEvents(CachePolicy.UseCacheIfFresh).events.upcomingSorted()
            allPins = events.groupedByLocation()
            loadedOn = LocalDate.now(clock)
            // The Events tab may not exist yet (Android restores straight to this tab), so load the saved state here too.
            actionsManager.setUp(events)
        } catch (_: EventsRepositoryError) {
            // Offers a retry, unless a sheet or another message is up: a background refetch must not close it.
            _uiState.update { if (it.route == null) it.copy(route = MapDestination.Alert(AlertMessage.RefreshFailed)) else it }
        }
        _uiState.update { it.copy(isLoading = false) }
        applyFilters(_uiState.value.selectedFilters)
    }

    private fun didTypeSearch(text: String) = applyFilters(_uiState.value.selectedFilters.withSearch(text))

    private fun didFavoriteEvent() {
        if (!_uiState.value.isFavouritesFilterOn) return
        val filter = FavouritesFilter(actionsManager.favourites.value.mapTo(HashSet()) { it.id })
        _uiState.update { state ->
            state.copy(
                selectedFilters = state.selectedFilters.replacing(filter),
                pins = state.pins.withEvents { events -> events.filter(filter::matches) },
            )
        }
    }

    private fun applyFilters(selected: List<EventFilter>) {
        _uiState.update { it.copy(selectedFilters = selected, pins = allPins.withEvents { events -> events.applying(selected) }) }
    }

    private fun route(destination: MapDestination) {
        _uiState.update { it.copy(route = destination) }
    }

    private fun showAlert(alert: AlertMessage) = route(MapDestination.Alert(alert))
}

/** iOS groups events whose coordinates are identical; pins keep the order their first event has in the feed. */
internal fun List<EventInfo>.groupedByLocation(): List<MapPin> =
    mapNotNull { event -> event.location?.let { it to event } }
        .groupBy({ (location, _) -> location }, { (_, event) -> event })
        .map { (location, events) -> MapPin(id = "${location.lat}${location.long}", location = location, events = events) }

/** Each pin with [transform]ed events; pins left with none are hidden. */
private fun List<MapPin>.withEvents(transform: (List<EventInfo>) -> List<EventInfo>): List<MapPin> =
    mapNotNull { pin -> transform(pin.events).takeIf { it.isNotEmpty() }?.let { pin.copy(events = it) } }
