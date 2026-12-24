package nz.wellingtonevents.app.filters

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.designsystem.Spacing
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme

/**
 * The Distance sheet (iOS `DistanceFilterView`): a 1–300 km slider and quick distances. 0 means none is
 * chosen yet, and Apply waits for one.
 */
@Composable
fun DistanceFilterSheet(
    distanceKm: Double,
    onApply: (Double) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableDoubleStateOf(distanceKm) }
    FilterSheet(
        title = stringResource(R.string.distance),
        onDismiss = onDismiss,
        onApply = { onApply(selected) },
        modifier = modifier,
        applyEnabled = selected > 0,
    ) {
        ScrollingSheetContent {
            DistanceFilterContent(
                distanceKm = selected,
                onDistanceChange = { selected = it },
                onQuickDistanceTapped = { km -> selected = if (selected == km.toDouble()) 0.0 else km.toDouble() },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DistanceFilterContent(
    distanceKm: Double,
    onDistanceChange: (Double) -> Unit,
    onQuickDistanceTapped: (Int) -> Unit,
) {
    Text(
        text = if (distanceKm == 0.0) {
            stringResource(R.string.select_a_distance)
        } else {
            stringResource(R.string.selected_distance_km, distanceKm)
        },
        style = MaterialTheme.typography.titleMedium,
    )
    Column {
        val sliderLabel = stringResource(R.string.distance)
        val sliderValue = stringResource(R.string.quick_distance_km, distanceKm.toInt())
        Slider(
            value = distanceKm.toFloat(),
            onValueChange = { onDistanceChange(it.toDouble()) },
            valueRange = DISTANCE_RANGE_KM,
            modifier = Modifier.semantics {
                contentDescription = sliderLabel
                stateDescription = sliderValue
            },
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.s_1km), style = MaterialTheme.typography.labelMedium)
            Text(stringResource(R.string.s_300km), style = MaterialTheme.typography.labelMedium)
        }
    }
    HorizontalDivider()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
        QUICK_DISTANCES_KM.forEach { km ->
            SheetOptionChip(
                label = stringResource(R.string.quick_distance_km, km),
                selected = distanceKm == km.toDouble(),
                onClick = { onQuickDistanceTapped(km) },
            )
        }
    }
}

@Preview(name = "DistanceFilterContent light")
@Preview(name = "DistanceFilterContent dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DistanceFilterContentPreview() {
    WellingtonEventsTheme {
        Column {
            DistanceFilterContent(distanceKm = 10.0, onDistanceChange = {}, onQuickDistanceTapped = {})
        }
    }
}
