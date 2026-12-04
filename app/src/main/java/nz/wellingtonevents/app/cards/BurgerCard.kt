package nz.wellingtonevents.app.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.burger.BurgerModel
import nz.wellingtonevents.app.burger.DietaryRequirement
import nz.wellingtonevents.app.designsystem.Spacing
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme
import nz.wellingtonevents.app.network.Location
import nz.wellingtonevents.app.utils.ContentImage
import nz.wellingtonevents.app.utils.ImagePill
import nz.wellingtonevents.app.utils.formatNzd
import nz.wellingtonevents.app.utils.shareableUrl

/**
 * Port of iOS `BurgerCardView` as a Material card: the image with the price over it, then the name, dietary
 * options, venue and protein, and an action row with favourite, calendar and share. Share is hidden when the
 * burger's URL isn't a valid web URL, as on iOS. Tapping the card opens the burger.
 */
@Composable
fun BurgerCard(
    burger: BurgerModel,
    isFavourited: Boolean,
    isInCalendar: Boolean,
    onCardTapped: () -> Unit,
    onFavouriteTapped: () -> Unit,
    onCalendarTapped: () -> Unit,
    onShareTapped: (url: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    ElevatedCard(onClick = onCardTapped, modifier = modifier) {
        ContentImage(imageUrl = burger.image) {
            ImagePill(text = burger.priceLabel(), modifier = Modifier.align(Alignment.BottomStart))
        }
        Column(
            modifier = Modifier.padding(start = Spacing.large, end = Spacing.large, top = Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.extraSmall),
        ) {
            Text(text = burger.name, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            if (burger.dietaryRequirements.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.avaliable_dietary_options),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                DietaryIcons(requirements = burger.dietaryRequirements)
            }
            Text(text = burger.venue, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
                Text(
                    text = stringResource(R.string.protein),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurfaceVariant,
                )
                Text(text = burger.mainProtein, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        EditableActionRow(
            isFavourited = isFavourited,
            isInCalendar = isInCalendar,
            shareUrl = shareableUrl(burger.url),
            onFavouriteTapped = onFavouriteTapped,
            onCalendarTapped = onCalendarTapped,
            onShareTapped = onShareTapped,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.extraSmall),
            horizontalArrangement = Arrangement.End,
        )
    }
}

/** The price in NZD, with " with sides" when they're included, as iOS shows it over the image. */
@Composable
fun BurgerModel.priceLabel(): String {
    val price = formatNzd(price, LocalConfiguration.current.locales[0])
    return if (sidesIncluded) stringResource(R.string.price_with_sides, price) else price
}

@Preview(name = "BurgerCard light", widthDp = 360)
@Preview(name = "BurgerCard dark", widthDp = 360, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun BurgerCardPreview() {
    WellingtonEventsTheme {
        BurgerCard(
            burger = BurgerModel(
                id = "1",
                name = "Wellington Wagyu",
                image = "",
                description = "Premium wagyu burger with truffle mayo",
                price = 25.0,
                beerMatchPrice = 32.0,
                mealAvailable = "Lunch & Dinner",
                beerMatch = "Pale Ale",
                venue = "The Burger Joint, Cuba St",
                coordinates = Location(lat = -41.2865, long = 174.7762),
                sidesIncluded = true,
                mainProtein = "Beef",
                dietaryRequirements = listOf(DietaryRequirement.GlutenFree, DietaryRequirement.DairyFree),
                url = "https://example.com/burger",
            ),
            isFavourited = true,
            isInCalendar = true,
            onCardTapped = {},
            onFavouriteTapped = {},
            onCalendarTapped = {},
            onShareTapped = {},
            modifier = Modifier.padding(Spacing.large),
        )
    }
}
