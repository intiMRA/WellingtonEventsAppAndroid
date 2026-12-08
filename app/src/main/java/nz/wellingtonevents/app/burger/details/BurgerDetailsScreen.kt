package nz.wellingtonevents.app.burger.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.actions.LocalBurgerActionsManager
import nz.wellingtonevents.app.alerts.AlertSnackbarEffect
import nz.wellingtonevents.app.burger.BurgerModel
import nz.wellingtonevents.app.burger.DietaryRequirement
import nz.wellingtonevents.app.calendar.LaunchCalendarEditor
import nz.wellingtonevents.app.calendar.rememberCalendarAccess
import nz.wellingtonevents.app.cards.DietaryIcons
import nz.wellingtonevents.app.cards.EditableActionRow
import nz.wellingtonevents.app.cards.priceLabel
import nz.wellingtonevents.app.designsystem.Spacing
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme
import nz.wellingtonevents.app.network.Location
import nz.wellingtonevents.app.utils.ContentImage
import nz.wellingtonevents.app.utils.ImagePill
import nz.wellingtonevents.app.utils.LabelledValue
import nz.wellingtonevents.app.utils.MapPreview
import nz.wellingtonevents.app.utils.OpenWebPageEffect
import nz.wellingtonevents.app.utils.WellingtonTopBar
import nz.wellingtonevents.app.utils.formatNzd
import nz.wellingtonevents.app.utils.openDirections
import nz.wellingtonevents.app.utils.shareUrl
import nz.wellingtonevents.app.utils.shareableUrl

/** Wires [BurgerDetailsViewModel], the shared favourites and calendar state, and the calendar app into [BurgerDetailsScreen]. */
@Composable
fun BurgerDetailsRoute(viewModel: BurgerDetailsViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val route by viewModel.route.collectAsStateWithLifecycle()
    val actionsManager = LocalBurgerActionsManager.current
    val favourites by actionsManager.favourites.collectAsStateWithLifecycle()
    val burgersInCalendar by actionsManager.burgersInCalendar.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Declined permissions only mean the search finds nothing, so a new event opens, as iOS reads it with `try?`.
    val calendarAccess = rememberCalendarAccess { _, _ -> viewModel.onCalendarTapped() }
    val current = route
    if (current is BurgerDetailsDestination.EditCalendar && !current.edit.launched) {
        LaunchCalendarEditor(
            request = current.edit.request,
            onLaunched = viewModel::didLaunchCalendar,
            onLaunchFailed = viewModel::calendarLaunchFailed,
        )
    }
    LifecycleResumeEffect(viewModel) {
        viewModel.onCalendarEditorClosed()
        onPauseOrDispose {}
    }
    BurgerDetailsScreen(
        burger = viewModel.burger,
        beerTopUp = viewModel.beerTopUp,
        isFavourited = favourites.any { it.id == viewModel.burger.id },
        isInCalendar = viewModel.burger.id in burgersInCalendar,
        route = route,
        actions = BurgerDetailsActions(
            onBack = onBack,
            onFavouriteTapped = viewModel::onFavouriteTapped,
            onCalendarTapped = { calendarAccess.request(viewModel.burger.id) },
            onShareTapped = { context.shareUrl(it, viewModel.burger.name) },
            onViewEventTapped = viewModel::showWebPage,
            onWebPageFinished = viewModel::webPageFinished,
            onDirectionsTapped = { context.openDirections(it, viewModel.burger.venue) },
            onRouteFinished = viewModel::resetRoute,
        ),
        modifier = modifier,
    )
}

data class BurgerDetailsActions(
    val onBack: () -> Unit,
    val onFavouriteTapped: () -> Unit,
    val onCalendarTapped: () -> Unit,
    val onShareTapped: (String) -> Unit,
    val onViewEventTapped: () -> Unit,
    val onWebPageFinished: (opened: Boolean) -> Unit,
    val onDirectionsTapped: (Location) -> Unit,
    /** The snackbar was shown. */
    val onRouteFinished: () -> Unit,
)

/**
 * A burger's details: favourite, calendar and share in the top app bar, then the image with the price and
 * beer top-up over it, the name and dietary options, the burger's details, description, map and "View event".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BurgerDetailsScreen(
    burger: BurgerModel,
    beerTopUp: Double?,
    isFavourited: Boolean,
    isInCalendar: Boolean,
    route: BurgerDetailsDestination?,
    actions: BurgerDetailsActions,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    AlertSnackbarEffect((route as? BurgerDetailsDestination.Alert)?.message, snackbarHostState, actions.onRouteFinished)
    Scaffold(
        modifier = modifier,
        topBar = {
            WellingtonTopBar(onBack = actions.onBack, title = "") {
                EditableActionRow(
                    isFavourited = isFavourited,
                    isInCalendar = isInCalendar,
                    shareUrl = shareableUrl(burger.url),
                    onFavouriteTapped = actions.onFavouriteTapped,
                    onCalendarTapped = actions.onCalendarTapped,
                    onShareTapped = actions.onShareTapped,
                    horizontalArrangement = Arrangement.Start,
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.large),
            verticalArrangement = Arrangement.spacedBy(Spacing.large),
        ) {
            ContentImage(imageUrl = burger.image, clipped = true) {
                ImagePill(text = burger.priceLabel(), modifier = Modifier.align(Alignment.BottomStart))
                if (beerTopUp != null) {
                    ImagePill(
                        text = stringResource(R.string.add_beer_for, formatNzd(beerTopUp, LocalConfiguration.current.locales[0])),
                        modifier = Modifier.align(Alignment.BottomEnd),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                Text(
                    text = burger.name,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                DietaryIcons(requirements = burger.dietaryRequirements)
            }
            BurgerInfo(burger = burger, showsBeerMatch = beerTopUp != null)
            Text(text = burger.description, style = MaterialTheme.typography.bodyLarge)
            MapPreview(
                location = burger.coordinates,
                isLoading = false,
                venue = burger.venue,
                onDirectionsTapped = actions.onDirectionsTapped,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Button(
                onClick = actions.onViewEventTapped,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Spacing.large),
            ) {
                Text(stringResource(R.string.view_event))
            }
        }
    }
    if (route is BurgerDetailsDestination.WebPage) OpenWebPageEffect(url = route.url, onFinished = actions.onWebPageFinished)
}

/** Main protein, the beer match (only when the feed prices it, as iOS), meals available and address. */
@Composable
private fun BurgerInfo(burger: BurgerModel, showsBeerMatch: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.medium)) {
        LabelledValue(label = stringResource(R.string.main_protein), value = burger.mainProtein)
        if (showsBeerMatch) LabelledValue(label = stringResource(R.string.breer_match), value = burger.beerMatch)
        LabelledValue(label = stringResource(R.string.meals_available), value = burger.mealAvailable)
        LabelledValue(label = stringResource(R.string.address), value = burger.venue)
    }
}

@Preview(name = "BurgerDetailsScreen light", widthDp = 360, heightDp = 1200)
@Preview(name = "BurgerDetailsScreen dark", widthDp = 360, heightDp = 1200, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun BurgerDetailsScreenPreview() {
    WellingtonEventsTheme {
        BurgerDetailsScreen(
            burger = BurgerModel(
                id = "1",
                name = "Wellington Wagyu",
                image = "",
                description = "Premium wagyu burger with truffle mayo.",
                price = 25.0,
                beerMatchPrice = 32.0,
                mealAvailable = "Lunch & Dinner",
                beerMatch = "Pale Ale",
                venue = "The Burger Joint, Cuba St",
                coordinates = Location(lat = -41.2865, long = 174.7762),
                sidesIncluded = true,
                mainProtein = "Beef",
                dietaryRequirements = listOf(DietaryRequirement.GlutenFree),
                url = "https://example.com/burger",
            ),
            beerTopUp = 7.0,
            isFavourited = false,
            isInCalendar = true,
            route = null,
            actions = BurgerDetailsActions({}, {}, {}, {}, {}, {}, {}, {}),
        )
    }
}
