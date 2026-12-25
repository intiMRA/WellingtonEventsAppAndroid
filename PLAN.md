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
| `Navigator` + `NavigationStack([StackDestination])` per tab | One `NavHost` per tab, using type-safe `@Serializable` routes: `EventDetails(id)`, `BurgerDetails(id)`, `Burgers`, `FestivalListing(url, festivalId, name)` and the filter, calendar and report sheets' own routes (see `ui/WellingtonEventsApp.kt`) |
| `TabView` (Events / Map / Festivals) | `NavigationSuiteScaffold` or `NavigationBar` with the same 3 tabs. Festivals is shown only when `currentFestivals.json` is non-empty |
| `ActionsManager` / `BurgerActionsManager` (EnvironmentObject) | Plain classes provided through `CompositionLocal`. The Festivals tab gets its own instances, as on iOS |
| `EventsRepository` actor protocol | `interface EventsRepository` with `suspend` funs, backed by `DefaultEventsRepository` and `FestivalEventsRepository` |
| No DI framework | No DI framework: constructor injection plus a small `AppContainer` |
| Swift Testing + stub/fake repos | JUnit4 + `kotlinx-coroutines-test`, with `Fake*` repositories and providers under `testing/` |

Package layout follows the iOS folder names:
```
nz.wellingtonevents.app
├─ actions/      ActionsManager, BurgerActionsManager
├─ alerts/       AlertMessages
├─ burger/       list, details, BurgerRepository, BurgerModel
├─ calendar/     CalendarManager, DatePickerSheet
├─ cards/        EventsCard, BurgerCard
├─ designsystem/ Material 3 theme with the brand scheme, spacing, LottieView
├─ events/       list, details
├─ festivals/
├─ filters/      FilterIds, BurgerFilterIds, quick dates, distance, map
├─ location/     LocationProvider, distance calculation
├─ network/      repositories, models (the report URL and token come from BuildConfig)
├─ report/
├─ ui/           WellingtonEventsApp (tabs and navigation)
└─ utils/        date formatting, MapPreview, LabelledValue, extensions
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
| Web | Custom Tabs (`androidx.browser`, Apache 2.0) | WKWebView / UIApplication.open |
| Pull to refresh | Material3 `PullToRefreshBox` with the stock indicator | PullToRefreshView |
| Colour scheme | MaterialKolor (MIT): a Material 3 scheme generated from the brand accent | Asset-catalog colours |
| Icons | `material-icons-core` (Apache 2.0) for actions and navigation | SF Symbols and asset icons |
| Licence notices | AboutLibraries Gradle plugin (Apache 2.0): writes every shipped library's licence into the APK (`res/raw/aboutlibraries.json`) at build time; the release job attaches the same file to the GitHub Release | Not needed on the App Store build |
| Tests | JUnit4, kotlinx-coroutines-test | Swift Testing |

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
  - On a network failure, fall back to the cache (events, festival feeds and burgers).
  - Pull to refresh ignores the day's cache (`CachePolicy.ReloadIgnoringCache`); every other fetch uses it.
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
- Strings: every string from `Localizable.xcstrings` is in `res/values/strings.xml` with Android wording (§7 "Copy"). English only, as on iOS.

## 5. Features, in build order

Each phase ends with the app building, its tests passing, and a `/harness` review.

**Phase 0 — Foundation**
- Harness profile and Android language tier (`/harness setup`).
- Design system, theme and icons.
- Data layer with caching and DataStore.
- Port `FilterTests`-level unit tests for the decoding rules.

**Phase 1 — Events list (Events tab)**
- Loading state: the brand Lottie fountain on a first load, for the fetch or 0.5 s, whichever is longer.
- Pull to refresh.
- List on compact width, as many 320 dp-or-wider card columns as fit on medium width and up (`WindowSizeClass`).
- Search with a 0.1 s debounce. Matches by name prefix first, then name contains, then venue contains, case-insensitive.
- Chip row: chip titles change when selected ("Sources · 3", "Within 5 km").
- Scroll to top when the filters change.
- Top app bar: left-aligned logo, plus a favourite icon toggle for the favourites filter.
- `EventsCard` (Material card): image, source, name, displayDate, venue, labels, and an action row (favourite, share; calendar and report join in Phases 3 and 4).

**Phase 2 — Filters**
- `FilterIds`: quickDate, date, source, eventType, oneOf, multipleDates, favorited, search, distance. Selected filters are ANDed; within a multi-select filter, any value matching is enough.
- Quick dates: today, tomorrow, thisWeek, thisWeekend, nextWeek, thisMonth, nextMonth. Copy the iOS `Date+Formatting` range logic **including its quirks**: weeks start from now, and the weekend is computed from the weekday number. Lock the behaviour with tests ported from iOS.
- Distance:
  - Straight-line km (`Location.distanceBetween`).
  - Chips for 1, 2, 5, 10, 15, 20, 50, 100 and 200 km. Slider from 1 to 300 km.
  - Always shown; tapping it asks for location access when needed.
- Sheets: filter options (multi-select; Apply only when at least one value is selected), dates filter, distance filter.
- Port `ListViewModelFilterTests`.
- iOS builds its quick-date ranges on `Calendar(identifier: .gregorian)`, whose week starts on Sunday; Android keeps that.
- Already in from Phase 1: the filter core (`EventFilters.kt`, `ListViewModel.didSelectFilterValues` / `clearFilters`, chip titles). This phase adds the sheets that call them, plus the date, quick-date and distance filters.

**Phase 3 — Event details + integrations**
- Image with a source overlay, name, "Happening soon!/now!", date, and the "multiple dates" label.
- Description split on `".\n"`.
- Map preview: a non-interactive MapLibre view (400×200 dp, double on wide screens) with a pin. It uses the coordinates, or geocodes the venue. Tapping it opens directions with `geo:`/`google.navigation:` intents, which open whatever maps app is installed.
- "View event" opens the event page in a Custom Tab.
- Share: `Intent.ACTION_SEND` chooser with the URL.
- Calendar via `CalendarManager`:
  - Insert into the primary calendar: title, description, venue, URL, start, end = start + 1 h. **01:01 means all-day.**
  - Find and remove search from now until the last date + 1 day, matching by title, with notes as a fallback.
  - For multi-date events, the date picker is a single-choice list of the dates (§7).
  - Editing: Android has no `EKEventEditViewController`. Open the event in the calendar app with `ACTION_EDIT`, then re-query the provider when the user comes back, to tell saved from deleted. Show the outcome in a snackbar using the `AlertMessages` copy.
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
- Start the camera on Wellington (-41.2865, 174.7762) and move to the user on the first location fix, at roughly the iOS 0.012 span.
- Dot size steps with zoom (25/20/15/10). Primary colour for a single event, wellingtonYellow with a count for a group.
- Tapping a single event opens details. Tapping a group opens a sheet with horizontally scrolling cards.
- Filters: Dates and Distance (location is asked for on tap). Search field with no cancel button. Recentre button.

**Phase 6 — Festivals + Burger Wellington**
- Festivals tab: shown only when the list is non-empty.
  - BurgerWellington opens the burgers list.
  - Any other festival opens the events list backed by `FestivalEventsRepository(url, "$id$name")`.
- Burgers list:
  - `BurgerFilterIds`: favorited, search, distance, dietary, beer match, price (max-price slider in NZD), protein (substring match), sides included.
  - `BurgerCard`: price, dietary icons, protein.
- Burger details: price in NZD (" with sides"), protein, beer match, meals available, address, map preview, web page, share.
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
  key, then publishes `welly-<version>.apk` and the third-party licence notices as a GitHub Release.
- Repository secrets for the release job: `WELLY_RELEASE_KEYSTORE_BASE64` (`base64 -i ~/.android/welly-release.jks`),
  `WELLY_RELEASE_STORE_PASSWORD`, `WELLY_RELEASE_KEY_ALIAS`, `WELLY_RELEASE_KEY_PASSWORD`,
  `CATEGORY_REPORT_URL` and `CATEGORY_REPORT_TOKEN`. All six are required: the job fails when one is missing.
- The release job also refuses a tag that isn't on `main` or whose `versionCode` isn't higher than the previous tag's.
- To release: bump `versionCode` and `versionName` in `app/build.gradle.kts`, commit, then push tag `v<versionName>`.

## 6. Permissions

- `INTERNET`
- `ACCESS_COARSE_LOCATION` + `ACCESS_FINE_LOCATION`, requested when the Distance filter or the map's recentre button is first used.
- `READ_CALENDAR` + `WRITE_CALENDAR`, requested the first time a calendar action is used.

Location and calendar are runtime-requested; the rationale says what the iOS usage description says, in Android wording.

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
| Loading and refresh | The fountain shows for the fetch plus 2 s, on first load and on pull to refresh; search and chips are disabled meanwhile; a failed burger fetch empties the list | The fountain shows only while no list is loaded, for the fetch or 0.5 s, whichever is longer; pull to refresh and a resume refetch keep the list under the Material indicator until the fetch ends; search and chips stay usable during a refresh; a failed fetch keeps what is shown | Android convention: no artificial wait; agreed with the user |
| Pull to refresh gesture | A custom scroll view that refreshes when a pull of 80 pt or more is released | Material3 `PullToRefreshBox` with its own threshold | Platform convention |
| Messages | `ToastView` pill with title and message (success/error styles) | `Snackbar` with the message only; the calendar-denied and location-denied ones carry a "Settings" action that opens the app's settings page | Platform convention |
| Icon button labels | No accessibility labels on the card, toolbar, chip and search buttons | Content descriptions from `strings.xml` (`a11y_*`) | Android accessibility convention |
| Search cancel | "Cancel" text button | Back arrow while focused; system back leaves the field too | Platform convention |
| Toolbar logo | Vector PDF (`bar-image`) | Transparent 897×132 PNG in `drawable-nodpi`, rendered from the PDF | No free PDF-to-vector converter |
| Unreadable events or burgers cache | Throws `.decoding` | Treated as no cache: refetch (events can still fail with `FailedToFetchResponse`) | A corrupt cache should not block a fresh fetch |
| Filter sheets | Cancel and Apply Filters in the toolbar plus an Apply Filters button under the content; tick-box rows | A titled `ModalBottomSheet` that opens fully, with one Cancel + Apply row at the bottom; `Checkbox` list items; quick dates and distances as `FilterChip`s | Platform convention |
| Dates sheet pickers | Inline compact `DatePicker`s for From and To, static greyed text while a quick date is on | From and To buttons that open a Material `DatePickerDialog` (To can't be before From), disabled while a quick date is on | Platform convention |
| Distance sheet | Opens at 0 ("Select a distance") even with a distance applied; Apply with 0 does nothing; quick chips read "1.0km" | Opens on the applied distance; Apply is disabled at 0; quick chips read "1 km", like the slider labels | iOS `@State` init bug and a `Double` interpolated into the copy; agreed with the user |
| Distance location | `DistanceFilter` reads the last cached `CLLocationManager` fix on every match; no fix means nothing matches | The last known fix, or else one fresh framework `LocationManager` fix (up to 8 s), taken when the distance is applied, with the refresh indicator (a progress bar on the map) showing while it waits; no fix still means nothing matches | Android often has no cached fix; agreed with the user |
| Location permission prompt | iOS asks once, when the list first loads, and hides the Distance chip until access is granted | The Distance chip always shows. Access is asked for when it is tapped, or when the map's recentre button is tapped: the usage text shows first when Android expects a rationale, and once Android stops prompting a snackbar offers Settings. The Map tab can ask too | Android asks for permissions in context; agreed with the user |
| Calendar permission prompt | iOS shows its prompt once, with the usage description | Asked on the first calendar action; after one denial the iOS usage description shows in a dialog before asking again, and cancelling it counts as denied; Android stops prompting after two denials | Android runtime-permission model |
| Storage failures | `UserDefaults` reads and writes can't fail | A DataStore I/O failure during a fetch or the resume cache check is a `Storage` error, handled like any failed fetch | DataStore can throw; a failed disk must not crash the app |
| Happening now/soon | Compares only the minutes component, so 1h05 away reads "Happening now!" and 0h45 away shows neither | Uses the whole time until the first upcoming date: now within 10 minutes, soon within 30 | iOS bug; agreed with the user |
| Multiple-dates picker | A grid of day tiles under `MMM` month headings (no year); "Add To Calendar" always enabled, and with no date picked it shows the success message and adds nothing | A titled single-choice list of the dates, soonest first, each written in full ("Sat, 5 Dec, 7:30 pm"); "Add to calendar" is disabled until one is picked | Material single-choice list; iOS bug; agreed with the user |
| Add to calendar with no upcoming date | Shows the success message and adds nothing | Adds nothing and shows nothing | No false success message |
| Calendar event URL | Set on the event's URL field | Added on its own line after the description, since `CalendarContract` has no URL column; the notes fallback match compares that same text | No URL column on Android |
| Venue geocoding | `CLGeocoder` on every iOS version | `android.location.Geocoder` from Android 13 (its asynchronous API); older devices, or no geocoder, show the placeholder with the address | The older API is blocking and deprecated |
| Map pin | `location` image asset | A primary-coloured dot with an outline (MapLibre `CircleLayer`), plus the OpenFreeMap attribution button | Map drawn live; attribution is required |
| Report category sheet | Navigation sheet with Cancel and Send in the toolbar, a spinner in place of Send while sending, rows with a trailing checkmark, and a list of sections | A `ModalBottomSheet` titled "Report category" with Cancel + Send at the bottom (the spinner shows inside the disabled Send button), `Checkbox` rows and an outlined note field | Platform convention |
| Report button | Warning asset on the card, no accessibility label | Material flag icon button labelled "Report category" | A warning triangle reads as an error on Android; Android accessibility convention |
| Closing the report sheet mid-send | The send carries on and closes the sheet when it finishes | The send is cancelled with the sheet (its ViewModel is scoped to the sheet) | A ViewModel per sheet, so each report starts empty |
| Report without a repository | The view model holds the repository weakly; with none, Send shows the error (`submitShowsErrorWhenNoRepository`) | The repository is always injected, so that case and its test don't exist | No weak references on Android |
| Event web page | An in-app `WKWebView` sheet with "Close" and "Open In Browser" | A Chrome Custom Tab over the app (`androidx.browser`), which brings the page title, progress, back within the page, the user's logins and its own "Open in browser" | The standard Android in-app browser; agreed with the user |
| Tab bar | `TabView` with custom asset icons | Material navigation bar with Material icons, or a navigation rail on wider windows (`NavigationSuiteScaffold`); each tab keeps its own stack; Back on the root of any other tab goes to Events; tapping the current tab returns to its root, and on the Events root scrolls to the top | Platform convention |
| Map loading | No loading, empty or error state | A linear progress bar under the chips during the first fetch; a failed fetch shows a snackbar with Retry | Agreed with the user |
| Map user location | A "Your Location" image drawn once from the cached fix; the camera starts on that fix | MapLibre's live location puck (framework `LocationManager`, no label); the camera starts on Wellington and moves to the first fix unless the user has moved it | Agreed with the user; iOS never updates its dot |
| Map pins | MapKit circles sized by camera distance (25/20/15/10 pt), blue for one event, yellow with a count for a group, the event name as the annotation title; pin order follows dictionary order | MapLibre dots sized by zoom steps matching those camera distances; primary colour for one event, wellingtonYellow with an on-colour count for a group, names as map labels; pins follow the feed's date order | Map drawn with MapLibre; Material colour roles; deterministic order |
| Un-favouriting on the map | With the favourites filter on, the pin stays (`didFavoriteEvent` is never called and compares pin ids) | The event leaves the map and the open cards sheet, as on the list | iOS bug; agreed with the user |
| Map recentre button | `location.app.fill` symbol, tinted when centred on the user, no accessibility label | Small FAB with the Material "my location" icon, labelled "Centre the map on your location", above the attribution; no centred tint | Platform convention; Android accessibility convention |
| Map filter chips | Plain chips over the map | Elevated filter chips, so they stay readable over the map | Material guidance for chips over content |
| Map cards sheet | Sheet with 3/6 and medium detents; cards full width, half width on regular size class | `ModalBottomSheet`; cards 90% wide on compact width so the next one peeks, half width on wide screens | Platform convention |
| Festivals list | A plain list with separators and disclosure chevrons, no title or toolbar | The logo top app bar (no favourites heart) over Material list items with the festival image; no dividers or chevrons | Every top-level Android destination gets a top app bar; Material lists have neither |
| Loading text | "Loading..." in `fountainBackground` (brand yellow FEDB68 in light, cream F4EDD4 in dark) | `onSurfaceVariant` from the brand scheme | The yellow is unreadable on the light background; Material text colour role |
| List top app bar on scroll | Inline navigation bar stays put | The top app bar on the events, festival and burger lists hides as the list scrolls down and comes back on scroll up (`enterAlwaysScrollBehavior`); search and filter chips stay | Material 3 list convention; agreed with the user |
| Festival favourites and calendar | One `ActionsManager` for the Festivals tab, its repository swapped to the tapped festival | One `ActionsManager` per festival, kept for the process | Same state per festival without swapping a shared object |
| Burger calendar editor | In-app `EKEventEditViewController` on the burger's event, or on a new one with name, description, venue and URL | Opens the calendar app: `ACTION_EDIT` on the found event, else `ACTION_INSERT` prefilled with name, description and URL (on its own line) and venue. On return an edited event is compared as for events; a new one is searched for again: found means saved ("Calendar event updated"), else cancelled | No in-app editor exists on Android, and the calendar app reports no result |
| Burger calendar access | Asks for calendar access when the burger list or details load, to mark burgers already in the calendar | Asks on the first calendar tap, like events; until then burgers show as not in the calendar. Declining still opens the new-event screen, which needs no permission, but the app can't see whether it was saved | Permissions are asked when an action needs them (§6) |
| Burger card | Action icons over the image's top corner, the price pill at its bottom, a divider under each card | An elevated card: the price pill over the image, the details, then favourite, calendar (an edit-calendar icon once added) and share in a row | Platform convention |
| Dietary icons | Images with no accessibility labels | Labelled in sentence case, e.g. "Vegan available" | Android accessibility convention |
| Price sheet without a feed | Slider from $0 to $0 | The same, with the slider disabled | A zero-width range can't be dragged |
| App icon | One 1024 px image with dark and tinted variants | Adaptive icon: the same artwork on its yellow background; no dark or themed (monochrome) variant | Adaptive icons have no dark variant, and a monochrome layer needs a separate silhouette of the artwork |
| Launch screen | None: a blank window until the first view draws | Android 12+ splash: the launcher artwork on the brand yellow (`#FEDB68`), on a yellow disc over the brand dark surface (`#151218`) in dark mode; the window behind the app follows dark mode | Android always shows a splash; this keeps it on brand instead of the system default |
| Empty description | Two dividers stacked where the description would be | No description section and no second divider | Avoids an empty double rule; about a quarter of the feed's events have no description |
| Copy | iOS wording: Title Case buttons ("Add To Calendar"), labels ending in a colon, long toast sentences, and typos ("Breer Match:", "Avaliable", "succesfully") | Material wording with the same meaning: sentence case ("Add to calendar"), no trailing colons, one-line snackbars ("Added to calendar. Check the event page for exact times."), typos fixed, "1 km" with a space, "Search burgers" on the burger list | Android copy follows Material writing guidelines; agreed with the user |
| Selected filter chips | "Sources: 3 selected", "Source: X", "Quick Dates: Today", "Distance: 5 km", "Max Price: $20.00" | The value alone ("X", "Today", "5 Dec – 12 Dec"), "Sources · 3" for several, "Within 5 km", "Up to $20.00" | Material chips show the selected value; agreed with the user |
| Calendar edit hint | "Edit" caption under the calendar icon once the event or burger is in the calendar | The icon changes to edit-calendar, labelled "Edit calendar event" | Captions under icon buttons aren't an Android pattern |
| Sheet list rows | A separator under every row | No dividers | Material 3 lists don't divide simple rows |
| Festivals tab check | The running festivals are fetched once per launch | Fetched at launch and again when the app comes back on a later day or after a failed fetch | An Android process can live for days |
| Map refetch | The feed is refetched (today's cache) every time the map appears | Fetched when the map is first shown; coming back refetches only when nothing has loaded or the cache isn't from today, as the list does | Avoids re-reading and regrouping the feed on every tab switch |
| Details screens | Favourite, calendar and share in a row under the image; "View Event" in the toolbar and again at the bottom; a rule between sections; "Label: value" rows | Favourite, calendar and share as top app bar actions; one "View event" button at the end; sections separated by spacing; a small label over each value | Material top app bar actions and one primary action per screen |
| Pushed list titles | The logo on every list | A festival's listing shows the festival name and the burger list "Burger Wellington"; the logo stays on top-level screens | Android screens below the top level are titled |
| Dates and times | Fixed patterns (`EEE dd MMM`, `dd MMMM`, `h:mm a`) | The device locale's order and its 12/24-hour setting (`DateFormat.getBestDateTimePattern`), e.g. "Sat, 5 Dec, 7:30 pm". The card's date stays the feed's own text | Android apps follow the system date and time settings |
| Failed fetch | Silent: the list stays, or reads "No events found" on a first load; the burger list goes blank | A first load that fails shows a message with "Try again"; a failed refresh keeps the list and shows a snackbar with Retry; an empty burger list reads "No burgers found" | Android apps report a failed load and offer a retry |
| Share | The URL alone | The URL, with the event or burger name as the share sheet's title and subject | The Android share sheet previews a title |
| Toggle button labels | None | Fixed labels ("Favourite", "In calendar", "Favourites only"); the toggle announces on or off | TalkBack reads a toggle's state itself |
| Map pins with TalkBack | MapKit annotations are accessibility elements titled with the event name | Pins are drawn in a MapLibre layer and have no accessibility node, so the map offers each pin as a TalkBack action (the event's name, or "3 events at <venue>") | MapLibre Compose layers expose no semantics |
| Time zone | Feed times are read in the device's zone | Read as Pacific/Auckland wherever the device is, so "today", past dates and calendar entries match Wellington | The feed's times are Wellington wall-clock times |
| Wide screens | Cards halve on a regular size class (two columns) | As many card columns as fit at 320 dp or wider each | Material adaptive layout |
| Search after process death | Not applicable | The search text is kept in saved state and applied again when Android restores the app; the other filters start cleared | Android can kill a backgrounded app and restore its screens |
| Favourites clean-up after a fetch | Stored favourites and calendar records are pruned against the list as filtered, so a pull to refresh under a filter or search deletes the ones it hides | Pruned against the whole feed | iOS bug |
| All-day event on its day | An 01:01 (all-day) date is dropped as past once 01:01 has gone, so the event disappears on the day it happens | An all-day date is kept until its day is over | iOS bug |
| Un-favouriting under the favourites filter | The filter keeps its snapshot, so the event comes back after a search, chip change or refresh | The snapshot is renewed, so it stays out | iOS bug |
| Calendar button when the calendar entry is gone | The details button does nothing and stays highlighted | The stale record is dropped, so the button goes back to "Add to calendar" | iOS bug |
| Return to the app on a later day | Each list refetches only when the shared cache isn't from today | Also refetches when its own list was loaded on an earlier day, since the other tab may already have refreshed the cache | Android keeps both tabs' view models alive overnight |
| Repeated taps | No guard | A favourite or calendar change in flight ignores a second tap, and a sheet's button works once | Avoids duplicate favourites and calendar entries |
| Burger calendar search | Looks in the default calendar, where its own editor saved the event | Looks in every visible calendar | The calendar app, not this app, chooses the calendar a new burger event goes in |
| Duplicate ids in a feed | Lists tolerate two events, burgers or festivals with the same id or name, and a filter value listed twice | The first of each is kept | A lazy list crashes on a repeated key |
| Event or burger link that isn't a web URL | "View Event" does nothing | Shows "Couldn't open the page" | A button that does nothing looks broken |
| Map recentre without location access | iOS has asked at launch, so a tap always centres | The tap asks for access; once granted the map centres on the first fix | Location is asked in context (Location permission prompt row) |
| Distribution | App Store | Signed APK on GitHub Releases, updated through Obtainium | Free; no Play Console fee |

## 8. Later (from the iOS ideas docs)

- Tappable links in descriptions, with one link policy. This is the Android equivalent of `OpenURLAction`.
- On-device models and App Intents have no free Android equivalent worth adding yet. Revisit after parity.
