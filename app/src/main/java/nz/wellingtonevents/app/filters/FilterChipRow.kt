package nz.wellingtonevents.app.filters

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ElevatedFilterChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.designsystem.Spacing
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme
import nz.wellingtonevents.app.utils.DateFormats
import nz.wellingtonevents.app.utils.formatNzd

/** The filter chips, scrolling horizontally inside the screen margins. [elevated] chips stand out over a map. */
@Composable
fun <Id : Any> FilterChipRow(
    chips: List<FilterChipModel<Id>>,
    onChipTapped: (Id) -> Unit,
    onClearTapped: (Id) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    elevated: Boolean = false,
) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = Spacing.large),
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        items(chips, key = { it.id }) { chip ->
            ListFilterChip(
                chip = chip,
                onTap = { onChipTapped(chip.id) },
                onClear = { onClearTapped(chip.id) },
                enabled = enabled,
                elevated = elevated,
            )
        }
    }
}

/**
 * A Material filter chip, or an elevated one when [elevated]: a check when selected. Chips with options show
 * a dropdown arrow, and once selected an X that clears them.
 */
@Composable
fun ListFilterChip(
    chip: FilterChipModel<*>,
    onTap: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    elevated: Boolean = false,
) {
    val iconModifier = Modifier.size(FilterChipDefaults.IconSize)
    val label: @Composable () -> Unit = { Text(chip.title.text()) }
    val leadingIcon: (@Composable () -> Unit)? = if (chip.isSelected) {
        { Icon(Icons.Filled.Check, contentDescription = null, modifier = iconModifier) }
    } else {
        null
    }
    val trailingIcon: (@Composable () -> Unit)? = when {
        !chip.hasOptions -> null
        chip.isSelected -> {
            {
                // The chip keeps its 32 dp height; Compose still extends this button's touch area.
                CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                    IconButton(onClick = onClear, enabled = enabled, modifier = iconModifier) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.a11y_clear_filter))
                    }
                }
            }
        }
        else -> {
            { Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = iconModifier) }
        }
    }
    if (elevated) {
        ElevatedFilterChip(
            selected = chip.isSelected,
            onClick = onTap,
            label = label,
            modifier = modifier,
            enabled = enabled,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
        )
    } else {
        FilterChip(
            selected = chip.isSelected,
            onClick = onTap,
            label = label,
            modifier = modifier,
            enabled = enabled,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
        )
    }
}

@Composable
private fun ChipTitle.text(): String = when (this) {
    is ChipTitle.Plain -> stringResource(text)
    is ChipTitle.Single -> stringResource(format, value)
    is ChipTitle.Count -> stringResource(format, count)
    is ChipTitle.Distance -> stringResource(R.string.chip_distance_value, km)
    is ChipTitle.MaxPrice -> stringResource(R.string.chip_max_price_value, formatNzd(price, LocalConfiguration.current.locales[0]))
    is ChipTitle.QuickDate -> stringResource(R.string.chip_quick_date_value, stringResource(type.title))
    is ChipTitle.Dates -> {
        val formatter = DateFormats.dayMonth(LocalConfiguration.current.locales[0])
        if (end == null) {
            stringResource(R.string.chip_date_value, start.format(formatter))
        } else {
            stringResource(R.string.chip_dates_value, start.format(formatter), end.format(formatter))
        }
    }
}

@Preview(name = "FilterChipRow light")
@Preview(name = "FilterChipRow dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun FilterChipRowPreview() {
    WellingtonEventsTheme {
        FilterChipRow(
            chips = listOf(
                FilterChipModel(FilterId.Date, ChipTitle.Plain(R.string.dates), isSelected = false, hasOptions = true),
                FilterChipModel(FilterId.Source, ChipTitle.Count(R.string.chip_sources_selected, 3), isSelected = true, hasOptions = true),
                FilterChipModel(FilterId.OneOf, ChipTitle.Plain(R.string.happening_once), isSelected = true, hasOptions = false),
            ),
            onChipTapped = {},
            onClearTapped = {},
        )
    }
}
