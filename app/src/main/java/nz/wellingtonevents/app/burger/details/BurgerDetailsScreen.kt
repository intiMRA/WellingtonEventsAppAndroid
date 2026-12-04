package nz.wellingtonevents.app.burger.details

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.actions.LocalBurgerActionsManager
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
import nz.wellingtonevents.app.utils.MapPreview
import nz.wellingtonevents.app.utils.formatNzd
import nz.wellingtonevents.app.utils.openDirections
import nz.wellingtonevents.app.utils.shareUrl
import nz.wellingtonevents.app.utils.shareableUrl
import nz.wellingtonevents.app.webview.WebViewDialog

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
            onShareTapped = context::shareUrl,
            onViewEventTapped = viewModel::showWebView,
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
    val onDirectionsTapped: (Location) -> Unit,
    /** The snackbar was shown or the web view was closed. */
    val onRouteFinished: () -> Unit,
)

/**
 * Port of iOS `BurgerDetailsView`: the image with the price and beer top-up over it, the actions, name and
 * dietary options, the burger's details, description, map and "View Event". As on the event details, the top
 * app bar has only back and "View Event".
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
    val message = (route as? BurgerDetailsDestination.Alert)?.message?.let { stringResource(it.message) }
    val onRouteFinished by rememberUpdatedState(actions.onRouteFinished)
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onRouteFinished()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.a11y_back))
                    }
                },
                actions = {
                    TextButton(onClick = actions.onViewEventTapped) {
                        Text(stringResource(R.string.view_event), fontWeight = FontWeight.Bold)
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.large),
            verticalArrangement = Arrangement.spacedBy(Spacing.medium),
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
            EditableActionRow(
                isFavourited = isFavourited,
                isInCalendar = isInCalendar,
                shareUrl = shareableUrl(burger.url),
                onFavouriteTapped = actions.onFavouriteTapped,
                onCalendarTapped = actions.onCalendarTapped,
                onShareTapped = actions.onShareTapped,
            )
            HorizontalDivider()
            Text(text = burger.name, style = MaterialTheme.typography.headlineSmall)
            DietaryIcons(requirements = burger.dietaryRequirements)
            HorizontalDivider()
            BurgerInfo(burger = burger, showsBeerMatch = beerTopUp != null)
            HorizontalDivider()
            Text(text = burger.description, style = MaterialTheme.typography.bodyLarge)
            HorizontalDivider()
            MapPreview(
                location = burger.coordinates,
                isLoading = false,
                venue = burger.venue,
                onDirectionsTapped = actions.onDirectionsTapped,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            HorizontalDivider()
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
    if (route is BurgerDetailsDestination.WebView) WebViewDialog(url = route.url, onClose = actions.onRouteFinished)
}

/** Main protein, the beer match (only when the feed prices it, as iOS), meals available and address. */
@Composable
private fun BurgerInfo(burger: BurgerModel, showsBeerMatch: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.extraSmall)) {
        InfoRow(label = R.string.main_protein, value = burger.mainProtein)
        if (showsBeerMatch) InfoRow(label = R.string.breer_match, value = burger.beerMatch)
        InfoRow(label = R.string.meals_available, value = burger.mealAvailable)
        InfoRow(label = R.string.address, value = burger.venue)
    }
}

@Composable
private fun InfoRow(@StringRes label: Int, value: String) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.extraSmall)) {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = color,
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium, color = color)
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
            actions = BurgerDetailsActions({}, {}, {}, {}, {}, {}, {}),
        )
    }
}
