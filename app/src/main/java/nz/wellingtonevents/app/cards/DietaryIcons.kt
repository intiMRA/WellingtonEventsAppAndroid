package nz.wellingtonevents.app.cards

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.burger.DietaryRequirement
import nz.wellingtonevents.app.designsystem.Spacing
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme

/** A burger's dietary options as the iOS icons, in the feed's order. */
@Composable
fun DietaryIcons(requirements: List<DietaryRequirement>, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
        requirements.forEach { requirement ->
            Image(
                painter = painterResource(requirement.icon),
                contentDescription = stringResource(requirement.label),
                modifier = Modifier.size(ICON_SIZE),
            )
        }
    }
}

@get:DrawableRes
private val DietaryRequirement.icon: Int
    get() = when (this) {
        DietaryRequirement.Vegan -> R.drawable.plant_based
        DietaryRequirement.DairyFree -> R.drawable.dairy_free
        DietaryRequirement.NutFree -> R.drawable.nut_free
        DietaryRequirement.GlutenFree -> R.drawable.gluten_free
        DietaryRequirement.Vegetarian -> R.drawable.vegetarian
    }

@get:StringRes
private val DietaryRequirement.label: Int
    get() = when (this) {
        DietaryRequirement.Vegan -> R.string.a11y_dietary_vegan
        DietaryRequirement.DairyFree -> R.string.a11y_dietary_dairy_free
        DietaryRequirement.NutFree -> R.string.a11y_dietary_nut_free
        DietaryRequirement.GlutenFree -> R.string.a11y_dietary_gluten_free
        DietaryRequirement.Vegetarian -> R.string.a11y_dietary_vegetarian
    }

/** iOS draws the dietary icons 36 pt square. */
private val ICON_SIZE = 36.dp

@Preview(name = "DietaryIcons light")
@Preview(name = "DietaryIcons dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DietaryIconsPreview() {
    WellingtonEventsTheme {
        DietaryIcons(requirements = DietaryRequirement.entries)
    }
}
