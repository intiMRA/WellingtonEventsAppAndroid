package nz.wellingtonevents.app

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import nz.wellingtonevents.app.actions.ActionsManager
import nz.wellingtonevents.app.actions.BurgerActionsManager
import nz.wellingtonevents.app.burger.BurgerRepository
import nz.wellingtonevents.app.burger.DefaultBurgerRepository
import nz.wellingtonevents.app.calendar.CalendarManager
import nz.wellingtonevents.app.calendar.ContentResolverCalendarProvider
import nz.wellingtonevents.app.calendar.DefaultCalendarManager
import nz.wellingtonevents.app.festivals.DefaultFestivalsRepository
import nz.wellingtonevents.app.festivals.FestivalsRepository
import nz.wellingtonevents.app.location.DistanceCalculator
import nz.wellingtonevents.app.location.FrameworkDistanceCalculator
import nz.wellingtonevents.app.location.FrameworkLocationProvider
import nz.wellingtonevents.app.location.FrameworkVenueGeocoder
import nz.wellingtonevents.app.location.LocationProvider
import nz.wellingtonevents.app.location.VenueGeocoder
import nz.wellingtonevents.app.network.ApiEventsRemoteSource
import nz.wellingtonevents.app.network.AppJson
import nz.wellingtonevents.app.network.AppsScriptCategoryReporter
import nz.wellingtonevents.app.network.CategoryReporter
import nz.wellingtonevents.app.network.DefaultEventsRepository
import nz.wellingtonevents.app.network.EventsRepository
import nz.wellingtonevents.app.network.EventsStorageKeys
import nz.wellingtonevents.app.network.PreferencesStore
import nz.wellingtonevents.app.network.WellingtonEventsApi
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.time.Clock
import java.time.Duration
import java.time.ZoneId

/** The request timeout of the iOS app's network layer. */
private val REQUEST_TIMEOUT: Duration = Duration.ofSeconds(30)
private val WELLINGTON_ZONE: ZoneId = ZoneId.of("Pacific/Auckland")

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "wellington_events")

/** Builds the app's long-lived objects by hand (no DI framework). One per process, owned by the Application. */
class AppContainer(context: Context) {
    /** The feed's dates are Wellington wall-clock times, so the app reads the time there, wherever the device is. */
    val clock: Clock = Clock.system(WELLINGTON_ZONE)

    val locationProvider: LocationProvider = FrameworkLocationProvider(context.applicationContext)

    val distanceCalculator: DistanceCalculator = FrameworkDistanceCalculator

    private val api: WellingtonEventsApi = Retrofit.Builder()
        .baseUrl(WellingtonEventsApi.BASE_URL)
        .client(
            OkHttpClient.Builder()
                .connectTimeout(REQUEST_TIMEOUT)
                .readTimeout(REQUEST_TIMEOUT)
                .build(),
        )
        .addConverterFactory(AppJson.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(WellingtonEventsApi::class.java)

    private val store = PreferencesStore(context.applicationContext.appDataStore)

    private val reporter: CategoryReporter = AppsScriptCategoryReporter(
        api = api,
        url = BuildConfig.CATEGORY_REPORT_URL,
        token = BuildConfig.CATEGORY_REPORT_TOKEN,
    )

    val eventsRepository: EventsRepository = DefaultEventsRepository(
        remote = ApiEventsRemoteSource(api),
        store = store,
        reporter = reporter,
        clock = clock,
    )

    val calendarManager: CalendarManager = DefaultCalendarManager(
        provider = ContentResolverCalendarProvider(context.applicationContext),
        clock = clock,
    )

    val venueGeocoder: VenueGeocoder = FrameworkVenueGeocoder(context.applicationContext)

    /** Favourites and calendar state for the main feed's screens (Events and Map tabs). */
    val actionsManager = ActionsManager(eventsRepository, calendarManager, clock)

    val burgerRepository: BurgerRepository = DefaultBurgerRepository(
        remote = api::burgers,
        store = store,
        clock = clock,
    )

    /** Burger favourites and calendar state for the Burger Wellington screens. */
    val burgerActionsManager = BurgerActionsManager(burgerRepository, calendarManager)

    val festivalsRepository: FestivalsRepository = DefaultFestivalsRepository(api)

    private val festivalFeeds = HashMap<String, FestivalFeed>()

    /**
     * The feed of the festival whose events are at [url], stored under [festivalId]'s keys (`"$id$name"`).
     * One per festival per process, so its list and details screens share favourites and calendar state.
     */
    fun festivalFeed(url: String, festivalId: String): FestivalFeed = festivalFeeds.getOrPut(festivalId) {
        val repository = DefaultEventsRepository(
            remote = ApiEventsRemoteSource(api, url = url),
            store = store,
            reporter = reporter,
            clock = clock,
            keys = EventsStorageKeys.festival(festivalId),
        )
        FestivalFeed(repository, ActionsManager(repository, calendarManager, clock))
    }
}

/** A festival's events and the favourites and calendar state of its screens (iOS's festivals `ActionsManager`). */
class FestivalFeed(val repository: EventsRepository, val actionsManager: ActionsManager)
