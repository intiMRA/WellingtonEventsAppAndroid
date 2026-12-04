# What's on Welly — Android port plan

Goal: an Android app that behaves like the iOS app (`~/projects/ios/personal/WellingtonEventsApp`).
It should have the same screens, data, filters, persistence rules and copy.
Every tool, library and service it uses must be free. No paid APIs, no billing accounts.

**Rule of thumb:** behaviour, data and copy follow iOS; when you're unsure how something should *work*, copy what iOS does.
Visual design does **not** copy iOS: it follows Android conventions and Material 3 (§4), keeping only the brand (accent colour, logo, fountain animation).
Every deviation is recorded in the "Deliberate differences" section at the end.

---

## 1. Architecture (mirrors iOS)

| iOS | Android |
|---|---|
| SwiftUI views | Jetpack Compose + Material 3 |
| `ObservableObject` ViewModels | `androidx.lifecycle.ViewModel` exposing `StateFlow<UiState>` |
| `route: Destination?` + `@CasePathable enum Destination` | `sealed interface Destination`; `route: StateFlow<Destination?>`; the screen shows a `ModalBottomSheet`/dialog per case |
| `Navigator` + `NavigationStack([StackDestination])` per tab | One `NavHost` per tab, using type-safe `@Serializable` routes: `EventDetails(id)`, `BurgerDetails(id)`, `Burgers`, `FestivalListing(url, id)` |
| `TabView` (Events / Map / Festivals) | `NavigationSuiteScaffold` or `NavigationBar` with the same 3 tabs. Festivals is shown only when `currentFestivals.json` is non-empty |
| `ActionsManager` / `BurgerActionsManager` (EnvironmentObject) | Plain classes provided through `CompositionLocal`. The Festivals tab gets its own instances, as on iOS |
| `EventsRepository` actor protocol | `interface EventsRepository` with `suspend` funs, backed by `DefaultEventsRepository` and `FestivalEventsRepository` |
| No DI framework | No DI framework: constructor injection plus a small `AppContainer` |
| Swift Testing + stub/fake repos | JUnit4 + `kotlinx-coroutines-test` + Turbine, with the same `StubEventsRepository` / `FakeEventsRepository` fakes |

Package layout follows the iOS folder names:
```
nz.wellingtonevents.app
├─ actions/      ActionsManager, BurgerActionsManager
├─ alerts/       AlertMessages
├─ burger/       list, details, BurgerRepository, BurgerModel
├─ calendar/     CalendarManager, DatePicker
├─ cards/        EventsCard, BurgerCard
├─ designsystem/ Material 3 theme with the brand scheme, spacing, LottieView
├─ events/       list, details
├─ festivals/
├─ filters/      FilterIds, BurgerFilterIds, quick dates, distance, map
├─ network/      repositories, models, Secrets (BuildConfig)
├─ report/
├─ utils/        date formatting, MapPreview, AddressView, extensions
└─ webview/
```

## 2. Libraries (all free and open source)

| Need | Library | Replaces |
|---|---|---|
| HTTP | Retrofit 3 + kotlinx.serialization converter | NetworkLayerSPM |
| JSON | kotlinx.serialization | Codable |
| Images | Coil 3 (`AsyncImage`) | AsyncImage |
| Animations | `lottie-compose`, reusing the same `fountain` and `standardLoading` JSON files | Lottie |
| Map | MapLibre Compose with **OpenFreeMap** tiles (no key, no billing) | MapKit `Map` |
| Location | Framework `LocationManager`. This avoids Play Services, which keeps F-Droid and sideloading possible | CLLocationManager |
| Geocoding | `android.location.Geocoder`, built into Android. When it isn't available, show no map | CLGeocoder |
| Persistence | Jetpack DataStore (Preferences) storing JSON strings under the **same keys as iOS** | UserDefaults |
| Calendar | `CalendarContract` provider, with `READ_CALENDAR`/`WRITE_CALENDAR` permissions | EventKit |
| Web | `WebView` via `AndroidView`, and Custom Tabs for "Open In Browser" | WKWebView / UIApplication.open |
| Pull to refresh | Material3 `PullToRefreshBox` with the stock indicator | PullToRefreshView |
| Colour scheme | MaterialKolor (MIT): a Material 3 scheme generated from the brand accent | Asset-catalog colours |
| Icons | `material-icons-core` (Apache 2.0) for actions and navigation | SF Symbols and asset icons |
| Tests | JUnit4, kotlinx-coroutines-test, Turbine | Swift Testing |

The Google Maps SDK and Google Places are **not used**: both need a billing account.

## 3. Data layer (port first; everything depends on it)

- **Endpoints:** keep them identical. The base URL is `https://raw.githubusercontent.com/intiMRA/Wellington-Events-Scrapper/refs/heads/main/`, with these files:
  - `events.json`
  - `burgers.json`
  - `currentFestivals.json` (`List<String>`)
  - `currentFestivalDetails.json`
  
  Each festival also has its own event list at its `url`.
- **Models:**
  - `EventsResponse`, `EventInfo`, `Location{lat,long}`. In JSON the event's location key is `coordinates`.
  - `Filters{eventTypes,sources}`, `BurgerResponse`, `BurgerModel`, `FestivalDetails{id,name,url,icon}`, `CategoryReport`.
  - Dietary requirements are an enum with the iOS raw strings. Unknown values are dropped.
- **Decoding rules** (implement them in a custom serializer, or by mapping after decoding):
  - Dates use the format `yyyy-MM-dd-HH:mm`, parsed in the **device time zone** with `java.time`. minSdk 26 has it natively.
  - Drop dates in the past and remove duplicates. Drop events left with no dates. Sort events by their first date.
  - If one date is left and `displayDate` contains `" + more"`, rebuild it as `EEE dd MMM`.
  - Missing `labels` becomes an empty list.
  - Encoding writes the same keys back, so the cached JSON round-trips.
- **Caching:**
  - Store the whole response along with a `dd-MM-yyyy` date. Use the cache when it was saved on the same calendar day.
  - On a network failure, fall back to the stale cache.
  - Refetch when the app comes to the foreground and the cache is stale, using `ProcessLifecycleOwner` / `LifecycleResumeEffect`.
- **DataStore keys, the same as iOS:**
  - Events: `favouriteEvents`, `calendar`, `eventsResponse`, `date`.
  - Festivals: `{festivalId}Response`, `{festivalId}Date`, `{festivalId}Calendar`, `{festivalId}FavoriteEvents`, where `festivalId = "$id$name"`.
  - Burgers: `favoriteBurgers`, `burgersResponseCache`, `burgersCacheDate`.
  - On setup, remove favourites and calendar entries whose events are no longer in the feed.
- **Report:**
  - POST `{token, report}` to the Apps Script URL. A response of `{ok:false}` counts as an error.
  - The URL and token come from `local.properties` (`categoryReportUrl`, `categoryReportToken`) and are exposed as `BuildConfig` fields.
  - `local.properties` is git-ignored, just as `Secrets.swift` is on iOS. Add a `secrets.example.properties` to the repo.

## 4. Design system (Material 3 with the brand)

Visual design follows Material 3 and Android conventions; the rules reviewers enforce are in the harness profile's `design/conventions.md`.

- Colour: a Material 3 scheme generated with MaterialKolor from the brand accent 673AB7 (tonal spot), light and dark. Dynamic (wallpaper) colour is not used. Brand extras without an M3 role (`wellingtonYellow` FEDB68 and its `onWellingtonYellow`) live in `WellingtonTheme.colors`.
- Typography: the Material 3 type scale (Roboto); no iOS style aliases.
- Spacing: `Spacing` tokens on the 4 dp grid; 16 dp screen margins on compact width; 48 dp touch targets.
- Components: left-aligned `TopAppBar` with the logo, `DockedSearchBar` input, `FilterChip`s, elevated cards with icon-button action rows, `Snackbar` for messages, `LottieView` for the brand fountain on first load.
- Icons: Material icons for actions and navigation. iOS assets only for content imagery: `noImageAtTime`, festival icons (burger, theater, movie, heritage) and dietary icons (plant-based, dairy-free, nut-free, gluten-free, vegetarian). The logo is a transparent PNG rendered from the iOS PDF.
- Strings: every string from `Localizable.xcstrings` is in `res/values/strings.xml` with the same English text. English only, as on iOS.

## 5. Features, in build order

Each phase ends with the app building, its tests passing, and a `/harness` review.

**Phase 0 — Foundation**
- Harness profile and Android language tier (`/harness setup`).
- Design system, theme and icons.
- Data layer with caching and DataStore.
- Port `FilterTests`-level unit tests for the decoding rules.

**Phase 1 — Events list (Events tab)**
- Loading state: the brand Lottie fountain, shown for the fetch plus 2 s.
- Pull to refresh.
- List on compact width, two-column grid on medium width and up (`WindowSizeClass`).
- Search with a 0.1 s debounce. Matches by name prefix first, then name contains, then venue contains, case-insensitive.
- Chip row: chip titles change when selected ("Sources: 3 selected", "Distance: 5 km").
- Scroll to top when the filters change.
- Top app bar: left-aligned logo, plus a favourite icon toggle for the favourites filter.
- `EventsCard` (Material card): image, source, name, displayDate, venue, labels, and an action row (favourite, share; calendar and report join in Phases 3 and 4).

**Phase 2 — Filters**
- `FilterIds`: quickDate, date, source, eventType, oneOf, multipleDates, favorited, search, distance. Selected filters are ANDed; within a multi-select filter, any value matching is enough.
- Quick dates: today, tomorrow, thisWeek, thisWeekend, nextWeek, thisMonth, nextMonth. Copy the iOS `Date+Formatting` range logic **including its quirks**: weeks start from now, and the weekend is computed from the weekday number. Lock the behaviour with tests ported from iOS.
- Distance:
  - Straight-line km (`Location.distanceBetween`).
  - Chips for 1, 2, 5, 10, 15, 20, 50, 100 and 200 km. Slider from 1 to 300 km.
  - Shown only when the location permission is granted.
- Sheets: filter options (multi-select; Apply only when at least one value is selected), dates filter, distance filter.
- Port `ListViewModelFilterTests`.
- iOS builds its quick-date ranges on `Calendar(identifier: .gregorian)`, whose week starts on Sunday; Android keeps that.
- Already in from Phase 1: the filter core (`EventFilters.kt`, `ListViewModel.didSelectFilterValues` / `clearFilters`, chip titles). This phase adds the sheets that call them, plus the date, quick-date and distance filters.

**Phase 3 — Event details + integrations**
- Image with a source overlay, name, "Happening soon!/now!", date, and the "multiple dates" label.
- Description split on `".\n"`.
- Map preview: a non-interactive MapLibre view (400×200 dp, double on wide screens) with a pin. It uses the coordinates, or geocodes the venue. Tapping it opens directions with `geo:`/`google.navigation:` intents, which open whatever maps app is installed.
- "View Event" opens a WebView sheet with Close and "Open In Browser".
- Share: `Intent.ACTION_SEND` chooser with the URL.
- Calendar via `CalendarManager`:
  - Insert into the primary calendar: title, description, venue, URL, start, end = start + 1 h. **01:01 means all-day.**
  - Find and remove search from now until the last date + 1 day, matching by title, with notes as a fallback.
  - For multi-date events, the date picker groups dates by month (`MMM`) and has "Add To Calendar".
  - Editing: Android has no `EKEventEditViewController`. Open the event in the calendar app with `ACTION_EDIT`, then re-query the provider when the user comes back, to tell saved from deleted. Show the same toasts using the `AlertMessages` copy.
- Port `EventDetailsViewModelTests` and `CalendarManagerTests`.
- Already in from Phase 1: `ActionsManager` loads the saved calendar events (`eventsInCalendar`, `isEventInCalendar`). This phase adds the calendar actions that use them.

**Phase 4 — Report category**
- Sections: the current categories, toggles for all categories (event labels plus `filters.eventTypes`, sorted), and a note (3–6 lines).
- Send is enabled when at least one category is selected or the note isn't empty. Show a spinner while sending, dismiss on success, and show an error dialog on failure.
- Port `ReportCategoryViewModelTests`.

**Phase 5 — Map tab**
- MapLibre with OpenFreeMap.
- Group events by identical coordinates and skip events with none.
- Default filter is quick date Today.
- Start the camera on the user, falling back to Wellington (-41.2865, 174.7762) at roughly the iOS 0.012 span.
- Dot size steps with zoom (25/20/15/10). Blue for a single event, wellingtonYellow with a count for a group.
- Tapping a single event opens details. Tapping a group opens a sheet with horizontally scrolling cards.
- Filters: Dates, plus Distance when location is authorised. Search field with no cancel button. Recentre button.

**Phase 6 — Festivals + Burger Wellington**
- Festivals tab: shown only when the list is non-empty.
  - BurgerWellington opens the burgers list.
  - Any other festival opens the events list backed by `FestivalEventsRepository(url, "$id$name")`.
- Burgers list:
  - `BurgerFilterIds`: favorited, search, distance, dietary, beer match, price (max-price slider in NZD), protein (substring match), sides included.
  - `BurgerCard`: price, dietary icons, protein.
- Burger details: price in NZD (" with sides"), protein, beer match, meals available, address, map preview, WebView, share.
- Calendar, as iOS: when the burger is already in the calendar (matched by title, else by notes, from now to 2 months ahead) open that event to edit (`ACTION_EDIT`); otherwise open the insert intent prefilled with name, description, venue and URL. On return, search again to update `isInCalendar`.
- Port `BurgerListViewModelFilterTests`.

**Phase 7 — Release (free)**
- Signing: generate a release keystore with `keytool`. Keep it out of git and back it up; losing it means you can't ship updates.
- R8 minify plus a ProGuard keep rule for the serialization models.
- Distribute through GitHub Releases (APK), with Obtainium for updates. Optionally also the Samsung Galaxy Store, Huawei AppGallery and F-Droid. Free Google developer verification once it applies in NZ.
- Free CI: a GitHub Actions workflow that runs `./gradlew assembleRelease testDebugUnitTest lint`.
- Launcher icon: adaptive icon from the iOS app icon (`mipmap-*/ic_launcher_foreground.png` on `#FEDA68`).

**Releasing**
- Signing values are Gradle properties `wellyReleaseStoreFile`, `wellyReleaseStorePassword`, `wellyReleaseKeyAlias`
  and `wellyReleaseKeyPassword`. Locally they live in `~/.gradle/gradle.properties` (keystore
  `~/.android/welly-release.jks`, alias `welly`); back up both. Without them `assembleRelease` builds
  `app-release-unsigned.apk`, which is what CI (`ci.yml`) builds.
- `categoryReportUrl` and `categoryReportToken` are read from `local.properties`, else from Gradle properties.
- `.github/workflows/ci.yml` runs on pushes to `main` and on pull requests. `.github/workflows/release.yml` runs on a
  `v*` tag that must equal `v` + `versionName`: it builds, tests and lints, checks the APK is signed with the release
  key, then publishes `welly-<version>.apk` as a GitHub Release.
- Repository secrets for the release job: `WELLY_RELEASE_KEYSTORE_BASE64` (`base64 -i ~/.android/welly-release.jks`),
  `WELLY_RELEASE_STORE_PASSWORD`, `WELLY_RELEASE_KEY_ALIAS`, `WELLY_RELEASE_KEY_PASSWORD`, and optionally
  `CATEGORY_REPORT_URL` and `CATEGORY_REPORT_TOKEN` (without them the release build cannot send category reports).
- To release: bump `versionCode` and `versionName` in `app/build.gradle.kts`, commit, then push tag `v<versionName>`.

## 6. Permissions

- `INTERNET`
- `ACCESS_COARSE_LOCATION` + `ACCESS_FINE_LOCATION`, requested on first launch of the list, as iOS asks for when-in-use permission.
- `READ_CALENDAR` + `WRITE_CALENDAR`, requested the first time a calendar action is used.

Every permission is runtime-requested with the same rationale copy as the iOS usage descriptions.

## 7. Deliberate differences from iOS

| Area | iOS | Android | Why |
|---|---|---|---|
| Edit calendar event | In-app `EKEventEditViewController`, which reports saved, deleted or cancelled | Opens the event in the calendar app (`ACTION_EDIT`). On return it re-reads the event: gone means deleted, changed (title, notes, location, times, all-day) means saved, unchanged means cancelled | No in-app editor exists on Android, and the calendar app reports no result |
| Map | Apple MapKit | MapLibre + OpenFreeMap | Free, with no key or billing |
| Map snapshot | `MKMapSnapshotter` image | Non-interactive MapLibre view | No free static snapshot API; same look |
| Directions | Apple Maps, driving | Google Maps navigation (`google.navigation:`, driving) when installed, else a `geo:` intent to any maps app | Platform convention |
| Glass icons | iOS 26 "-clear" variants | Plain icons | No Liquid Glass on Android |
| Back navigation | Swipe/back button | Top app bar back arrow on pushed screens, plus system back | Platform convention |
| Visual design | iOS look: centred logo, glass/pill controls, asset icons, custom shadows | Material 3: left-aligned top app bar, Material search bar, filter chips and cards, Material icons, brand colour scheme, 4 dp grid, 48 dp targets | Android users expect platform conventions |
| Pull to refresh | Shows the full-screen fountain loading view | Keeps the list under the Material refresh indicator (same fetch, filter reset and 2 s delay); the fountain is only for the first load | Platform convention |
| Messages | `ToastView` pill with title and message (success/error styles) | `Snackbar` with the message only | Platform convention |
| Icon button labels | No accessibility labels on the card, toolbar, chip and search buttons | Content descriptions from `strings.xml` (`a11y_*`) | Android accessibility convention |
| Search cancel | "Cancel" text button | Back arrow while focused | Platform convention |
| Toolbar logo | Vector PDF (`bar-image`) | Transparent 897×132 PNG in `drawable-nodpi`, rendered from the PDF | No free PDF-to-vector converter |
| Festival feed cancellation | `FestivalEventsRepository` turns any error, cancellation included, into a stale-cache fallback | Cancellation propagates, as in `DefaultEventsRepository` | Coroutine cancellation must not be swallowed |
| Unreadable events or burgers cache | Throws `.decoding` | Treated as no cache: refetch (events can still fail with `FailedToFetchResponse`) | A corrupt cache should not block a fresh fetch |
| Filter sheets | Cancel and Apply Filters in the toolbar plus an Apply Filters button under the content; tick-box rows | A `ModalBottomSheet` with one Cancel + Apply Filters row at the bottom; `Checkbox` list items; quick dates and distances as `FilterChip`s | Platform convention |
| Dates sheet pickers | Inline compact `DatePicker`s for From and To, static greyed text while a quick date is on | From and To buttons that open a Material `DatePickerDialog` (To can't be before From), disabled while a quick date is on | Platform convention |
| Distance sheet | Opens at 0 ("Select a distance") even with a distance applied; Apply with 0 does nothing; quick chips read "1.0km" | Opens on the applied distance; Apply is disabled at 0; quick chips read "1km", like the slider labels | iOS `@State` init bug and a `Double` interpolated into the copy; agreed with the user |
| Distance location | `DistanceFilter` reads the last cached `CLLocationManager` fix on every match; no fix means nothing matches | The last known fix, or else one fresh framework `LocationManager` fix (up to 8 s), taken when the distance is applied; no fix still means nothing matches | Android often has no cached fix; agreed with the user |
| Location permission prompt | iOS shows its prompt once, with the usage description | Asked on the first list load of each launch while not granted; the iOS usage description shows in a dialog before asking again; Android stops prompting after two denials | Android runtime-permission model |
| Happening now/soon | Compares only the minutes component, so 1h05 away reads "Happening now!" and 0h45 away shows neither | Uses the whole time until the first upcoming date: now within 10 minutes, soon within 30 | iOS bug; agreed with the user |
| Multiple-dates picker | "Add To Calendar" always enabled; with no date picked it shows the success message and adds nothing | Disabled until a date is picked | iOS bug; agreed with the user |
| Add to calendar with no upcoming date | Shows the success message and adds nothing | Adds nothing and shows nothing | No false success message |
| Calendar event URL | Set on the event's URL field | Added on its own line after the description, since `CalendarContract` has no URL column; the notes fallback match compares that same text | No URL column on Android |
| Venue geocoding | `CLGeocoder` on every iOS version | `android.location.Geocoder` from Android 13 (its asynchronous API); older devices, or no geocoder, show the placeholder with the address | The older API is blocking and deprecated |
| Map pin | `location` image asset | A primary-coloured dot with an outline (MapLibre `CircleLayer`), plus the OpenFreeMap attribution button | Map drawn live; attribution is required |
| Report category sheet | Navigation sheet with Cancel and Send in the toolbar, a spinner in place of Send while sending, rows with a trailing checkmark, and a list of sections | A `ModalBottomSheet` titled "Report category" with Cancel + Send at the bottom (the spinner shows inside the disabled Send button), `Checkbox` rows and an outlined note field | Platform convention |
| Report button | Warning asset on the card, no accessibility label | Material warning icon button labelled "Report category" | Platform convention; Android accessibility convention |
| Closing the report sheet mid-send | The send carries on and closes the sheet when it finishes | The send is cancelled with the sheet (its ViewModel is scoped to the sheet) | A ViewModel per sheet, so each report starts empty |
| Report without a repository | The view model holds the repository weakly; with none, Send shows the error (`submitShowsErrorWhenNoRepository`) | The repository is always injected, so that case and its test don't exist | No weak references on Android |
| Web view sheet | Sheet with "Close" and "Open In Browser" text buttons | Full-screen dialog: close X (labelled "Close") and an "Open In Browser" text button in the top app bar | Platform convention |
| Tab bar | `TabView` with custom asset icons | Material `NavigationBar` with Material icons; each tab keeps its own stack; Back on the root of any other tab goes to Events | Platform convention |
| Map loading | No loading, empty or error state | A linear progress bar under the chips during the first fetch; still no empty or error message | Agreed with the user |
| Map user location | A "Your Location" image drawn once from the cached fix; the camera starts on that fix | MapLibre's live location puck (framework `LocationManager`, no label); the camera starts on Wellington and moves to the first fix unless the user has moved it | Agreed with the user; iOS never updates its dot |
| Map pins | MapKit circles sized by camera distance (25/20/15/10 pt), blue for one event, yellow with a count for a group, the event name as the annotation title; pin order follows dictionary order | MapLibre dots sized by zoom steps matching those camera distances; primary colour for one event, wellingtonYellow with an on-colour count for a group, names as map labels; pins follow the feed's date order | Map drawn with MapLibre; Material colour roles; deterministic order |
| Un-favouriting on the map | With the favourites filter on, the pin stays (`didFavoriteEvent` is never called and compares pin ids) | The event leaves the map and the open cards sheet, as on the list | iOS bug; agreed with the user |
| Map recentre button | `location.app.fill` symbol, tinted when centred on the user, no accessibility label | Small FAB with the Material "my location" icon, labelled "Centre the map on your location", above the attribution; no centred tint | Platform convention; Android accessibility convention |
| Map filter chips | Plain chips over the map | Elevated filter chips, so they stay readable over the map | Material guidance for chips over content |
| Map cards sheet | Sheet with 3/6 and medium detents; cards full width, half width on regular size class | `ModalBottomSheet`; cards 90% wide on compact width so the next one peeks, half width on wide screens | Platform convention |
| Festivals list | A plain list with no title or toolbar | The logo top app bar (no favourites heart) over Material list items with the festival image and a chevron | Every top-level Android destination gets a top app bar |
| Loading text | "Loading..." in `fountainBackground` (brand yellow FEDB68 in light, cream F4EDD4 in dark) | `onSurfaceVariant` from the brand scheme | The yellow is unreadable on the light background; Material text colour role |
| List top app bar on scroll | Inline navigation bar stays put | The top app bar on the events, festival and burger lists hides as the list scrolls down and comes back on scroll up (`enterAlwaysScrollBehavior`); search and filter chips stay | Material 3 list convention; agreed with the user |
| Festival favourites and calendar | One `ActionsManager` for the Festivals tab, its repository swapped to the tapped festival | One `ActionsManager` per festival, kept for the process | Same state per festival without swapping a shared object |
| Burger calendar editor | In-app `EKEventEditViewController` on the burger's event, or on a new one with name, description, venue and URL | Opens the calendar app: `ACTION_EDIT` on the found event, else `ACTION_INSERT` prefilled with name, description and URL (on its own line) and venue. On return an edited event is compared as for events; a new one is searched for again: found means saved ("Event succesfully edited"), else cancelled | No in-app editor exists on Android, and the calendar app reports no result |
| Burger calendar access | Asks for calendar access when the burger list or details load, to mark burgers already in the calendar | Asks on the first calendar tap, like events; until then burgers show as not in the calendar. Declining still opens the new-event screen, which needs no permission, but the app can't see whether it was saved | Permissions are asked when an action needs them (§6) |
| Burger list on return | Refetches (today's cache) and clears the filters each time the list appears, except coming back from a burger | Keeps the list and filters while the tab is kept; pull to refresh refetches and clears them | Each tab keeps its state (Tab bar row) |
| Burger card | Action icons over the image's top corner, the price pill at its bottom, a divider under each card | An elevated card: the price pill over the image, the details, then favourite, calendar ("Edit" under it once added) and share in a row | Platform convention |
| Dietary icons | Images with no accessibility labels | Labelled with the feed's text, e.g. "Vegan Available" | Android accessibility convention |
| Price sheet without a feed | Slider from $0 to $0 | The same, with the slider disabled | A zero-width range can't be dragged |
| App icon | One 1024 px image with dark and tinted variants | Adaptive icon: the same artwork on its yellow background; no dark or themed (monochrome) variant | Adaptive icons have no dark variant, and a monochrome layer needs a separate silhouette of the artwork |
| Launch screen | None: a blank window until the first view draws | Android 12+ splash: the launcher artwork on the brand yellow (`#FEDB68`), on a yellow disc over the brand dark surface (`#151218`) in dark mode; the window behind the app follows dark mode | Android always shows a splash; this keeps it on brand instead of the system default |
| Empty description | Two dividers stacked where the description would be | No description section and no second divider | Avoids an empty double rule; about a quarter of the feed's events have no description |
| Distribution | App Store | Signed APK on GitHub Releases, updated through Obtainium | Free; no Play Console fee |

## 8. Later (from the iOS ideas docs)

- Tappable links in descriptions, with one link policy. This is the Android equivalent of `OpenURLAction`.
- On-device models and App Intents have no free Android equivalent worth adding yet. Revisit after parity.
