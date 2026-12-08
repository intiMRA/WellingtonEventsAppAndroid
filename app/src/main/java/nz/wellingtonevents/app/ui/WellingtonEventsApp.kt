package nz.wellingtonevents.app.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable
import nz.wellingtonevents.app.AppContainer
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.actions.ActionsManager
import nz.wellingtonevents.app.actions.LocalActionsManager
import nz.wellingtonevents.app.actions.LocalBurgerActionsManager
import nz.wellingtonevents.app.burger.BurgerModel
import nz.wellingtonevents.app.burger.details.BurgerDetailsRoute
import nz.wellingtonevents.app.burger.details.BurgerDetailsViewModel
import nz.wellingtonevents.app.burger.list.BurgerListRoute
import nz.wellingtonevents.app.burger.list.BurgerListViewModel
import nz.wellingtonevents.app.events.details.EventDetailsRoute
import nz.wellingtonevents.app.events.details.EventDetailsViewModel
import nz.wellingtonevents.app.events.list.ListRoute
import nz.wellingtonevents.app.events.list.ListViewModel
import nz.wellingtonevents.app.festivals.FestivalRow
import nz.wellingtonevents.app.festivals.FestivalsRoute
import nz.wellingtonevents.app.festivals.FestivalsViewModel
import nz.wellingtonevents.app.filters.map.MapRoute
import nz.wellingtonevents.app.filters.map.MapViewModel
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.network.EventsRepository

/** The Events tab's list. */
@Serializable
data object EventsList

/** An event's details, looked up by [id] in the Events tab's feed. */
@Serializable
data class EventDetails(val id: String)

@Serializable
data object EventsMap

/** An event's details, looked up by [id] in the Map tab's feed. */
@Serializable
data class MapEventDetails(val id: String)

@Serializable
data object FestivalsList

/** A festival's events list, titled [name]: its feed is at [url], stored under [festivalId] (`"$id$name"`). */
@Serializable
data class FestivalListing(val url: String, val festivalId: String, val name: String)

/** An event's details, looked up by [id] in the festival listing below it on the stack. */
@Serializable
data class FestivalEventDetails(val id: String)

/** The Burger Wellington list. */
@Serializable
data object Burgers

/** A burger's details, looked up by [id] in the burger list below it on the stack. */
@Serializable
data class BurgerDetails(val id: String)

/** The app's tabs, in iOS order; Festivals shows only while festivals are running. */
enum class AppTab(@param:StringRes val title: Int, @param:DrawableRes val icon: Int) {
    Events(R.string.events, R.drawable.ic_event),
    Map(R.string.map, R.drawable.ic_map),
    Festivals(R.string.festivals, R.drawable.ic_festival),
}

/**
 * The app shell: one navigation stack per tab, as iOS has a `NavigationStack` per tab, under a navigation bar
 * on phones and beside a navigation rail on wider windows.
 * Switching tabs keeps each tab's stack and screen state; Back on another tab's root returns to Events. Tapping
 * the current tab goes back to its root, and on the Events root scrolls the list to the top.
 */
@Composable
fun WellingtonEventsApp(container: AppContainer) {
    val contentViewModel: ContentViewModel = viewModel(
        factory = viewModelFactory { initializer { ContentViewModel(container.festivalsRepository, container.clock) } },
    )
    val tabs by contentViewModel.tabs.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.Events) }
    val eventsNavController = rememberNavController()
    val mapNavController = rememberNavController()
    val festivalsNavController = rememberNavController()
    val shownTab = selectedTab.takeIf { it in tabs } ?: AppTab.Events
    val tabStates = rememberSaveableStateHolder()
    var eventsScrollToTopRequests by rememberSaveable { mutableIntStateOf(0) }
    LifecycleResumeEffect(contentViewModel) {
        contentViewModel.appBecameActive()
        onPauseOrDispose {}
    }
    CompositionLocalProvider(LocalActionsManager provides container.actionsManager) {
        NavigationSuiteScaffold(
            navigationSuiteItems = {
                tabs.forEach { tab ->
                    item(
                        selected = tab == shownTab,
                        onClick = {
                            if (tab != shownTab) {
                                selectedTab = tab
                            } else {
                                val wasPopped = when (tab) {
                                    AppTab.Events -> eventsNavController.popBackStack<EventsList>(inclusive = false)
                                    AppTab.Map -> mapNavController.popBackStack<EventsMap>(inclusive = false)
                                    AppTab.Festivals -> festivalsNavController.popBackStack<FestivalsList>(inclusive = false)
                                }
                                if (!wasPopped && tab == AppTab.Events) eventsScrollToTopRequests++
                            }
                        },
                        icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                        label = { Text(stringResource(tab.title)) },
                    )
                }
            },
        ) {
            BackHandler(enabled = shownTab != AppTab.Events) { selectedTab = AppTab.Events }
            tabStates.SaveableStateProvider(shownTab) {
                when (shownTab) {
                    AppTab.Events -> EventsTab(eventsNavController, container, eventsScrollToTopRequests)
                    AppTab.Map -> MapTab(mapNavController, container)
                    AppTab.Festivals -> FestivalsTab(festivalsNavController, container)
                }
            }
        }
    }
}

@Composable
private fun EventsTab(navController: NavHostController, container: AppContainer, scrollToTopRequests: Int) {
    NavHost(navController = navController, startDestination = EventsList) {
        composable<EventsList> {
            val viewModel: ListViewModel = viewModel(factory = listViewModelFactory(container))
            ListRoute(
                viewModel = viewModel,
                repository = container.eventsRepository,
                onEventTapped = { navController.navigate(EventDetails(it.id)) },
                scrollToTopRequests = scrollToTopRequests,
            )
        }
        composable<EventDetails> { entry ->
            val id = entry.toRoute<EventDetails>().id
            val listEntry = remember(entry) { navController.getBackStackEntry<EventsList>() }
            val listViewModel: ListViewModel = viewModel(listEntry, factory = listViewModelFactory(container))
            val listState by listViewModel.uiState.collectAsStateWithLifecycle()
            val event = remember(listState.events) { listViewModel.event(id) }
            EventDetailsEntry(event, listState.isLoading, container.actionsManager, container) { navController.popBackStack() }
        }
    }
}

@Composable
private fun MapTab(navController: NavHostController, container: AppContainer) {
    NavHost(navController = navController, startDestination = EventsMap) {
        composable<EventsMap> {
            val viewModel: MapViewModel = viewModel(factory = mapViewModelFactory(container))
            MapRoute(viewModel = viewModel, onEventTapped = { navController.navigate(MapEventDetails(it.id)) })
        }
        composable<MapEventDetails> { entry ->
            val id = entry.toRoute<MapEventDetails>().id
            val mapEntry = remember(entry) { navController.getBackStackEntry<EventsMap>() }
            val mapViewModel: MapViewModel = viewModel(mapEntry, factory = mapViewModelFactory(container))
            val mapState by mapViewModel.uiState.collectAsStateWithLifecycle()
            val event = remember(mapState.isLoading) { mapViewModel.event(id) }
            EventDetailsEntry(event, mapState.isLoading, container.actionsManager, container) { navController.popBackStack() }
        }
    }
}

/**
 * The Festivals tab. A festival's list and details use its own feed and [ActionsManager], as iOS gives the
 * Festivals tab its own `ActionsManager`; the list is the Events tab's list on that feed. Burger Wellington
 * has its own list and details, sharing the process's [AppContainer.burgerActionsManager].
 */
@Composable
private fun FestivalsTab(navController: NavHostController, container: AppContainer) {
    NavHost(navController = navController, startDestination = FestivalsList) {
        composable<FestivalsList> {
            val viewModel: FestivalsViewModel = viewModel(
                factory = viewModelFactory { initializer { FestivalsViewModel(container.festivalsRepository) } },
            )
            FestivalsRoute(
                viewModel = viewModel,
                onRowTapped = { row ->
                    when (row) {
                        FestivalRow.Burgers -> navController.navigate(Burgers)
                        is FestivalRow.Listing -> navController.navigate(
                            FestivalListing(url = row.festival.url, festivalId = row.festival.storageId, name = row.festival.name),
                        )
                    }
                },
            )
        }
        composable<Burgers> {
            val viewModel: BurgerListViewModel = viewModel(factory = burgerListViewModelFactory(container))
            CompositionLocalProvider(LocalBurgerActionsManager provides container.burgerActionsManager) {
                BurgerListRoute(
                    viewModel = viewModel,
                    onBurgerTapped = { navController.navigate(BurgerDetails(it.id)) },
                    onBack = { navController.popBackStack() },
                )
            }
        }
        composable<BurgerDetails> { entry ->
            val id = entry.toRoute<BurgerDetails>().id
            val listEntry = remember(entry) { navController.getBackStackEntry<Burgers>() }
            val listViewModel: BurgerListViewModel = viewModel(listEntry, factory = burgerListViewModelFactory(container))
            val listState by listViewModel.uiState.collectAsStateWithLifecycle()
            val burger = remember(listState.burgers) { listViewModel.burger(id) }
            CompositionLocalProvider(LocalBurgerActionsManager provides container.burgerActionsManager) {
                BurgerDetailsEntry(burger, listState.isLoading, container) { navController.popBackStack() }
            }
        }
        composable<FestivalListing> { entry ->
            val route = entry.toRoute<FestivalListing>()
            val feed = remember(route) { container.festivalFeed(route.url, route.festivalId) }
            val viewModel: ListViewModel = viewModel(factory = listViewModelFactory(container, feed.repository, feed.actionsManager))
            CompositionLocalProvider(LocalActionsManager provides feed.actionsManager) {
                ListRoute(
                    viewModel = viewModel,
                    repository = feed.repository,
                    onEventTapped = { navController.navigate(FestivalEventDetails(it.id)) },
                    onBack = { navController.popBackStack() },
                    title = route.name,
                )
            }
        }
        composable<FestivalEventDetails> { entry ->
            val id = entry.toRoute<FestivalEventDetails>().id
            val listingEntry = remember(entry) { navController.getBackStackEntry<FestivalListing>() }
            val listing = listingEntry.toRoute<FestivalListing>()
            val feed = remember(listing) { container.festivalFeed(listing.url, listing.festivalId) }
            val listViewModel: ListViewModel = viewModel(
                listingEntry,
                factory = listViewModelFactory(container, feed.repository, feed.actionsManager),
            )
            val listState by listViewModel.uiState.collectAsStateWithLifecycle()
            val event = remember(listState.events) { listViewModel.event(id) }
            CompositionLocalProvider(LocalActionsManager provides feed.actionsManager) {
                EventDetailsEntry(event, listState.isLoading, feed.actionsManager, container) { navController.popBackStack() }
            }
        }
    }
}

/** [event]'s details. After process death the feed reloads; an event that's gone then closes the screen. */
@Composable
private fun EventDetailsEntry(
    event: EventInfo?,
    isFeedLoading: Boolean,
    actionsManager: ActionsManager,
    container: AppContainer,
    onClose: () -> Unit,
) {
    if (event == null) {
        if (!isFeedLoading) LaunchedEffect(Unit) { onClose() }
        return
    }
    val viewModel: EventDetailsViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                EventDetailsViewModel(
                    event = event,
                    actionsManager = actionsManager,
                    calendarManager = container.calendarManager,
                    geocoder = container.venueGeocoder,
                    clock = container.clock,
                )
            }
        },
    )
    EventDetailsRoute(viewModel = viewModel, onBack = onClose)
}

/** [burger]'s details. After process death the list reloads; a burger that's gone then closes the screen. */
@Composable
private fun BurgerDetailsEntry(burger: BurgerModel?, isListLoading: Boolean, container: AppContainer, onClose: () -> Unit) {
    if (burger == null) {
        if (!isListLoading) LaunchedEffect(Unit) { onClose() }
        return
    }
    val viewModel: BurgerDetailsViewModel = viewModel(
        factory = viewModelFactory { initializer { BurgerDetailsViewModel(burger, container.burgerActionsManager) } },
    )
    BurgerDetailsRoute(viewModel = viewModel, onBack = onClose)
}

private fun burgerListViewModelFactory(container: AppContainer) = viewModelFactory {
    initializer {
        BurgerListViewModel(
            repository = container.burgerRepository,
            actionsManager = container.burgerActionsManager,
            locationProvider = container.locationProvider,
            distanceCalculator = container.distanceCalculator,
            savedStateHandle = createSavedStateHandle(),
        )
    }
}

private fun listViewModelFactory(
    container: AppContainer,
    repository: EventsRepository = container.eventsRepository,
    actionsManager: ActionsManager = container.actionsManager,
) = viewModelFactory {
    initializer {
        ListViewModel(
            repository = repository,
            actionsManager = actionsManager,
            locationProvider = container.locationProvider,
            distanceCalculator = container.distanceCalculator,
            clock = container.clock,
            savedStateHandle = createSavedStateHandle(),
        )
    }
}

private fun mapViewModelFactory(container: AppContainer) = viewModelFactory {
    initializer {
        MapViewModel(
            repository = container.eventsRepository,
            actionsManager = container.actionsManager,
            locationProvider = container.locationProvider,
            distanceCalculator = container.distanceCalculator,
            clock = container.clock,
            savedStateHandle = createSavedStateHandle(),
        )
    }
}
