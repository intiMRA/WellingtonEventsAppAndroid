package nz.wellingtonevents.app.filters.map

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.actions.LocalActionsManager
import nz.wellingtonevents.app.alerts.AlertSnackbarEffect
import nz.wellingtonevents.app.calendar.DatePickerSheet
import nz.wellingtonevents.app.calendar.rememberCalendarAccess
import nz.wellingtonevents.app.cards.EventsCard
import nz.wellingtonevents.app.designsystem.Spacing
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme
import nz.wellingtonevents.app.designsystem.WellingtonTheme
import nz.wellingtonevents.app.filters.DatesFilterSheet
import nz.wellingtonevents.app.filters.DistanceFilterSheet
import nz.wellingtonevents.app.filters.EventsSearchBar
import nz.wellingtonevents.app.filters.FilterChipRow
import nz.wellingtonevents.app.filters.FilterId
import nz.wellingtonevents.app.filters.QuickDateType
import nz.wellingtonevents.app.location.LocationReason
import nz.wellingtonevents.app.location.rememberHasLocationPermission
import nz.wellingtonevents.app.location.rememberLocationAccess
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.utils.OPEN_FREE_MAP_FONT
import nz.wellingtonevents.app.utils.OPEN_FREE_MAP_STYLE
import nz.wellingtonevents.app.utils.FavouritesFilterToggle
import nz.wellingtonevents.app.utils.WellingtonTopBar
import nz.wellingtonevents.app.utils.shareUrl
import nz.wellingtonevents.app.utils.zoomShowingSpan
import org.maplibre.compose.camera.CameraMoveReason
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.expressions.dsl.condition
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.convertToString
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.asBoolean
import org.maplibre.compose.expressions.dsl.not
import org.maplibre.compose.expressions.dsl.step
import org.maplibre.compose.expressions.dsl.switch
import org.maplibre.compose.expressions.dsl.textOffset
import org.maplibre.compose.expressions.dsl.zoom
import org.maplibre.compose.expressions.value.SymbolAnchor
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.LocationIndicatorLayer
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.location.rememberLocationState
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Feature
import org.maplibre.spatialk.geojson.FeatureCollection
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Position
import java.time.LocalDate
import java.time.LocalDateTime

/** The Map tab: wires [MapViewModel] and the shared favourites into [MapScreen]. */
@Composable
fun MapRoute(viewModel: MapViewModel, onEventTapped: (EventInfo) -> Unit, modifier: Modifier = Modifier) {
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
    var recentreRequests by rememberSaveable { mutableIntStateOf(0) }
    val locationAccess = rememberLocationAccess(
        onGranted = { reason ->
            when (reason) {
                LocationReason.DistanceFilter -> viewModel.onChipTapped(FilterId.Distance)
                LocationReason.MyLocation -> recentreRequests++
            }
        },
        onDeniedForGood = viewModel::locationAccessDenied,
    )
    LifecycleResumeEffect(viewModel) {
        viewModel.appBecameActive()
        onPauseOrDispose {}
    }
    MapScreen(
        state = state,
        favouriteIds = favouriteIds,
        calendarIds = calendarIds,
        isLocationAuthorised = rememberHasLocationPermission(),
        recentreRequests = recentreRequests,
        actions = MapActions(
            onEventTapped = onEventTapped,
            onGroupPinTapped = viewModel::didTapGroupPin,
            onCalendarTapped = { calendarAccess.request(it.id) },
            onCalendarDatePicked = viewModel::didPickCalendarDate,
            onSearchTextChanged = viewModel::onSearchTextChanged,
            onChipTapped = { id ->
                if (id == FilterId.Distance) locationAccess.request(LocationReason.DistanceFilter) else viewModel.onChipTapped(id)
            },
            onLocationRequested = { locationAccess.request(LocationReason.MyLocation) },
            onRetry = viewModel::retry,
            onClearFilter = { viewModel.clearFilters(listOf(it)) },
            onFavouritesFilterTapped = viewModel::didTapFavouritesFilter,
            onFavouriteTapped = viewModel::onFavouriteTapped,
            onShareTapped = context::shareUrl,
            onDatesSelected = viewModel::didSelectDates,
            onDistanceSelected = viewModel::didSelectDistance,
            onRouteFinished = viewModel::resetRoute,
        ),
        modifier = modifier,
    )
}

data class MapActions(
    val onEventTapped: (EventInfo) -> Unit,
    val onGroupPinTapped: (pinId: String) -> Unit,
    val onCalendarTapped: (EventInfo) -> Unit,
    val onCalendarDatePicked: (EventInfo, LocalDateTime) -> Unit,
    val onSearchTextChanged: (String) -> Unit,
    val onChipTapped: (FilterId) -> Unit,
    /** The recentre button was tapped without location access. */
    val onLocationRequested: () -> Unit,
    /** Fetch again after a failed fetch. */
    val onRetry: () -> Unit,
    val onClearFilter: (FilterId) -> Unit,
    val onFavouritesFilterTapped: () -> Unit,
    val onFavouriteTapped: (EventInfo) -> Unit,
    val onShareTapped: (url: String, title: String) -> Unit,
    val onDatesSelected: (LocalDate, LocalDate, QuickDateType?) -> Unit,
    val onDistanceSelected: (Double) -> Unit,
    /** The snackbar was shown or a sheet was dismissed. */
    val onRouteFinished: () -> Unit,
)

/**
 * The map of events: top app bar, then the map under the search field and the Dates (and Distance) chips.
 * A single event's pin opens it; a group's opens its cards. The map centres on the user each time
 * [recentreRequests] goes up, once there is a fix.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    state: MapUiState,
    favouriteIds: Set<String>,
    calendarIds: Set<String>,
    isLocationAuthorised: Boolean,
    recentreRequests: Int,
    actions: MapActions,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    AlertSnackbarEffect(
        alert = (state.route as? MapDestination.Alert)?.message,
        snackbarHostState = snackbarHostState,
        onFinished = actions.onRouteFinished,
        onRetry = actions.onRetry,
    )
    val focusManager = LocalFocusManager.current
    Scaffold(
        modifier = modifier,
        topBar = {
            WellingtonTopBar {
                FavouritesFilterToggle(
                    isFavouritesFilterOn = state.isFavouritesFilterOn,
                    onFavouritesFilterTapped = actions.onFavouritesFilterTapped,
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            EventsMap(
                pins = state.pins,
                isLocationAuthorised = isLocationAuthorised,
                recentreRequests = recentreRequests,
                onLocationRequested = actions.onLocationRequested,
                onPinTapped = { pin ->
                    val event = pin.events.singleOrNull()
                    if (event != null) actions.onEventTapped(event) else actions.onGroupPinTapped(pin.id)
                },
                onMapTouched = { focusManager.clearFocus() },
                modifier = Modifier.fillMaxSize(),
            )
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.small),
                verticalArrangement = Arrangement.spacedBy(Spacing.small),
            ) {
                EventsSearchBar(
                    query = state.searchText,
                    onQueryChange = actions.onSearchTextChanged,
                    modifier = Modifier.padding(horizontal = Spacing.large),
                )
                FilterChipRow(
                    chips = state.chips,
                    onChipTapped = actions.onChipTapped,
                    onClearTapped = actions.onClearFilter,
                    elevated = true,
                )
                if (state.isLoading || state.isLocating) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
    SheetFor(state = state, favouriteIds = favouriteIds, calendarIds = calendarIds, actions = actions)
}

/** The sheet the route asks for, if any. */
@Composable
private fun SheetFor(state: MapUiState, favouriteIds: Set<String>, calendarIds: Set<String>, actions: MapActions) {
    when (val route = state.route) {
        is MapDestination.Cards -> {
            val events = state.cardsEvents
            if (events == null) {
                LaunchedEffect(route) { actions.onRouteFinished() }
                return
            }
            CardsSheet(events = events, favouriteIds = favouriteIds, calendarIds = calendarIds, actions = actions)
        }
        is MapDestination.Dates -> DatesFilterSheet(
            startDate = route.selection.startDate,
            endDate = route.selection.endDate,
            quickDate = route.selection.quickDate,
            onApply = actions.onDatesSelected,
            onDismiss = actions.onRouteFinished,
        )
        is MapDestination.Distance -> DistanceFilterSheet(
            distanceKm = route.distanceKm,
            onApply = actions.onDistanceSelected,
            onDismiss = actions.onRouteFinished,
        )
        is MapDestination.CalendarDates -> DatePickerSheet(
            dates = route.event.dates,
            onAddToCalendar = { actions.onCalendarDatePicked(route.event, it) },
            onDismiss = actions.onRouteFinished,
        )
        is MapDestination.Alert, null -> Unit
    }
}

/** A group pin's events as a horizontal row of cards; tapping one closes the sheet and opens the event. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardsSheet(events: List<EventInfo>, favouriteIds: Set<String>, calendarIds: Set<String>, actions: MapActions) {
    val isWide = currentWindowAdaptiveInfo().windowSizeClass
        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val cardWidthFraction = if (isWide) WIDE_CARD_WIDTH_FRACTION else CARD_WIDTH_FRACTION
    ModalBottomSheet(onDismissRequest = actions.onRouteFinished) {
        LazyRow(
            contentPadding = PaddingValues(start = Spacing.large, end = Spacing.large, bottom = Spacing.large),
            horizontalArrangement = Arrangement.spacedBy(Spacing.large),
        ) {
            items(events, key = { it.id }) { event ->
                EventsCard(
                    event = event,
                    isFavourited = event.id in favouriteIds,
                    isInCalendar = event.id in calendarIds,
                    onCardTapped = {
                        actions.onRouteFinished()
                        actions.onEventTapped(event)
                    },
                    onFavouriteTapped = { actions.onFavouriteTapped(event) },
                    onCalendarTapped = { actions.onCalendarTapped(event) },
                    onShareTapped = { actions.onShareTapped(it, event.name) },
                    onReportTapped = null,
                    modifier = Modifier.fillParentMaxWidth(cardWidthFraction),
                )
            }
        }
    }
}

/**
 * The OpenFreeMap map with a dot per pin and the user's live location. It starts on the user (Wellington until
 * a fix arrives, or without one) showing about [MAP_SPAN_DEGREES]; the button re-centres it there. Touching the
 * map calls [onMapTouched].
 */
@Composable
private fun EventsMap(
    pins: List<MapPin>,
    isLocationAuthorised: Boolean,
    recentreRequests: Int,
    onLocationRequested: () -> Unit,
    onPinTapped: (MapPin) -> Unit,
    onMapTouched: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val zoom = zoomShowingSpan(minOf(maxWidth, maxHeight), MAP_SPAN_DEGREES)
        val locationState = rememberLocationState(enabled = isLocationAuthorised)
        val pinsById = remember(pins) { pins.associateBy { it.id } }
        val features = remember(pins) { pins.toFeatureCollection() }
        val currentOnPinTapped by rememberUpdatedState(onPinTapped)
        val colors = MaterialTheme.colorScheme
        val brandColors = WellingtonTheme.colors
        val typography = MaterialTheme.typography
        val mapState = rememberMapState(
            baseStyle = BaseStyle.Uri(OPEN_FREE_MAP_STYLE),
            initialCameraPosition = CameraPosition(center = WELLINGTON, zoom = zoom),
        ) {
            val source = rememberGeoJsonSource(GeoJsonData.Features(features))
            val isGroup = feature[PROPERTY_IS_GROUP].asBoolean()
            CircleLayer(
                id = PINS_LAYER_ID,
                source = source,
                radius = step(
                    zoom(),
                    const(SMALLEST_DOT_RADIUS),
                    SMALL_DOT_ZOOM to const(SMALL_DOT_RADIUS),
                    MEDIUM_DOT_ZOOM to const(MEDIUM_DOT_RADIUS),
                    LARGE_DOT_ZOOM to const(LARGE_DOT_RADIUS),
                ),
                color = switch(condition(isGroup, const(brandColors.wellingtonYellow)), fallback = const(colors.primary)),
                strokeColor = const(colors.surface),
                strokeWidth = const(DOT_STROKE_WIDTH),
                onClick = { clicked ->
                    val id = clicked.firstOrNull()?.properties?.get(PROPERTY_ID)?.jsonPrimitive?.content
                    val pin = pinsById[id] ?: return@CircleLayer ClickResult.Pass
                    currentOnPinTapped(pin)
                    ClickResult.Consume
                },
            )
            SymbolLayer(
                id = COUNTS_LAYER_ID,
                source = source,
                minZoom = SMALL_DOT_ZOOM,
                filter = isGroup,
                textField = feature[PROPERTY_COUNT].convertToString(),
                textFont = const(listOf(OPEN_FREE_MAP_FONT)),
                textSize = const(typography.labelMedium.fontSize),
                textColor = const(brandColors.onWellingtonYellow),
                textAllowOverlap = const(true),
                textIgnorePlacement = const(true),
            )
            SymbolLayer(
                id = NAMES_LAYER_ID,
                source = source,
                minZoom = MEDIUM_DOT_ZOOM,
                filter = !isGroup,
                textField = feature[PROPERTY_NAME].convertToString(),
                textFont = const(listOf(OPEN_FREE_MAP_FONT)),
                textSize = const(typography.labelSmall.fontSize),
                textColor = const(colors.onSurface),
                textHaloColor = const(colors.surface),
                textHaloWidth = const(NAME_HALO_WIDTH),
                textAnchor = const(SymbolAnchor.Top),
                textOffset = textOffset(0.em, NAME_OFFSET),
            )
            if (isLocationAuthorised) LocationIndicatorLayer(id = USER_LOCATION_LAYER_ID, locationState = locationState)
        }
        val userPosition = locationState.lastLocation?.position
        var hasStartedOnUser by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(userPosition != null) {
            if (userPosition == null || hasStartedOnUser) return@LaunchedEffect
            hasStartedOnUser = true
            if (mapState.cameraMoveReason != CameraMoveReason.Gesture) {
                mapState.setCameraPosition(CameraPosition(center = userPosition, zoom = zoom))
            }
        }
        var handledRecentreRequests by rememberSaveable { mutableIntStateOf(recentreRequests) }
        LaunchedEffect(recentreRequests, userPosition != null) {
            if (recentreRequests == handledRecentreRequests || userPosition == null) return@LaunchedEffect
            handledRecentreRequests = recentreRequests
            mapState.animateCamera(CameraUpdate(center = userPosition, zoom = zoom))
        }
        val currentOnMapTouched by rememberUpdatedState(onMapTouched)
        LaunchedEffect(mapState.cameraMoveReason) {
            if (mapState.cameraMoveReason == CameraMoveReason.Gesture) currentOnMapTouched()
        }
        // The dots are drawn by the map and have no accessibility nodes, so TalkBack opens them as actions.
        val mapDescription = stringResource(R.string.a11y_events_map)
        val resources = LocalResources.current
        val pinActions = remember(pins, resources) {
            pins.map { pin ->
                CustomAccessibilityAction(pin.accessibilityLabel(resources)) {
                    currentOnPinTapped(pin)
                    true
                }
            }
        }
        MaplibreMap(
            modifier = Modifier.fillMaxSize().semantics {
                contentDescription = mapDescription
                customActions = pinActions
            },
            state = mapState,
            interactions = MapInteractions {
                callbacks {
                    click {
                        onUnhandled {
                            currentOnMapTouched()
                            ClickResult.Pass
                        }
                    }
                }
            },
        )
        val scope = rememberCoroutineScope()
        SmallFloatingActionButton(
            onClick = {
                if (isLocationAuthorised) {
                    scope.launch { mapState.animateCamera(CameraUpdate(center = userPosition ?: WELLINGTON, zoom = zoom)) }
                } else {
                    onLocationRequested()
                }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = Spacing.large, bottom = Spacing.large + ATTRIBUTION_CLEARANCE),
        ) {
            Icon(painterResource(R.drawable.ic_my_location), contentDescription = stringResource(R.string.a11y_recentre_map))
        }
    }
}

/** The event's name, or how many events share the pin and where. */
private fun MapPin.accessibilityLabel(resources: Resources): String {
    val first = events.first()
    return if (isOneEvent) {
        first.name
    } else {
        resources.getQuantityString(R.plurals.a11y_events_at_venue, events.size, events.size, first.venue)
    }
}

private fun List<MapPin>.toFeatureCollection() = FeatureCollection(
    map { pin ->
        Feature(
            geometry = Point(Position(latitude = pin.location.lat, longitude = pin.location.long)),
            properties = buildJsonObject {
                put(PROPERTY_ID, pin.id)
                put(PROPERTY_IS_GROUP, !pin.isOneEvent)
                put(PROPERTY_COUNT, pin.events.size)
                put(PROPERTY_NAME, pin.events.first().name)
            },
        )
    },
)

/** iOS `wellingtonRegion`'s centre. */
private val WELLINGTON = Position(latitude = -41.2865, longitude = 174.7762)

/** iOS shows a 0.012° span around the user, or around Wellington. */
private const val MAP_SPAN_DEGREES = 0.012

/*
 * iOS sizes dots by camera distance: 25 pt under 500 m, 20 under 4 km, 15 under 5 km, else 10; groups show their
 * count above 10 pt and single events their name above 15 pt. At Wellington's latitude, on a phone-height map,
 * those camera distances are about zoom 17.4, 14.4 and 14.1. The radii are half the iOS diameters.
 */
private const val SMALL_DOT_ZOOM = 14.1f
private const val MEDIUM_DOT_ZOOM = 14.4f
private const val LARGE_DOT_ZOOM = 17.4f
private val SMALLEST_DOT_RADIUS = 5.dp
private val SMALL_DOT_RADIUS = 7.5.dp
private val MEDIUM_DOT_RADIUS = 10.dp
private val LARGE_DOT_RADIUS = 12.5.dp
private val DOT_STROKE_WIDTH = 1.dp

/** The recentre button sits above the attribution line along the map's bottom edge. */
private val ATTRIBUTION_CLEARANCE = 32.dp
private val NAME_HALO_WIDTH = 1.dp

/** The name sits just under its dot. */
private val NAME_OFFSET = 1.em

private const val CARD_WIDTH_FRACTION = 0.9f
private const val WIDE_CARD_WIDTH_FRACTION = 0.5f

private const val PINS_LAYER_ID = "pins"
private const val COUNTS_LAYER_ID = "pin-counts"
private const val NAMES_LAYER_ID = "pin-names"
private const val USER_LOCATION_LAYER_ID = "user-location"
private const val PROPERTY_ID = "id"
private const val PROPERTY_IS_GROUP = "isGroup"
private const val PROPERTY_COUNT = "count"
private const val PROPERTY_NAME = "name"

@Preview(name = "MapScreen light")
@Preview(name = "MapScreen dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MapScreenPreview() {
    WellingtonEventsTheme {
        MapScreen(
            state = MapUiState(isLoading = true),
            recentreRequests = 0,
            favouriteIds = emptySet(),
            calendarIds = emptySet(),
            isLocationAuthorised = true,
            actions = MapActions({}, {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }, { _, _, _ -> }, {}, {}),
        )
    }
}
