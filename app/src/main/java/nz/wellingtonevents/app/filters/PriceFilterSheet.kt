package nz.wellingtonevents.app.filters

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme
import nz.wellingtonevents.app.utils.formatNzd
import kotlin.math.roundToInt

/**
 * The Price sheet (iOS `PriceFilterView`): a maximum price from [min] to [max] NZD in 50 cent steps. 0 means
 * none is chosen yet, and Apply waits for one.
 */
@Composable
fun PriceFilterSheet(
    selectedPrice: Double,
    min: Double,
    max: Double,
    onApply: (Double) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableDoubleStateOf(selectedPrice) }
    FilterSheet(
        title = stringResource(R.string.price),
        onDismiss = onDismiss,
        onApply = { onApply(selected) },
        modifier = modifier,
        applyEnabled = selected > 0,
    ) {
        PriceFilterContent(selectedPrice = selected, min = min, max = max, onPriceChange = { selected = it })
    }
}

@Composable
private fun PriceFilterContent(selectedPrice: Double, min: Double, max: Double, onPriceChange: (Double) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    Text(
        text = if (selectedPrice == 0.0) {
            stringResource(R.string.select_a_price)
        } else {
            stringResource(R.string.selected_price, formatNzd(selectedPrice, locale))
        },
        style = MaterialTheme.typography.titleMedium,
    )
    Column {
        val sliderLabel = stringResource(R.string.price)
        val sliderValue = formatNzd(selectedPrice, locale)
        Slider(
            value = selectedPrice.toFloat(),
            onValueChange = { onPriceChange(it.toDouble().toPriceStep(min, max)) },
            valueRange = min.toFloat()..maxOf(min, max).toFloat(),
            enabled = max > min,
            modifier = Modifier.semantics {
                contentDescription = sliderLabel
                stateDescription = sliderValue
            },
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatNzd(min, locale), style = MaterialTheme.typography.labelMedium)
            Text(formatNzd(max, locale), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** iOS's slider moves in 50 cent steps from [min]; Compose's `steps` would draw a tick for each, so the value is rounded. */
private fun Double.toPriceStep(min: Double, max: Double): Double =
    (min + ((this - min) / PRICE_STEP).roundToInt() * PRICE_STEP).coerceAtMost(max)

private const val PRICE_STEP = 0.5

@Preview(name = "PriceFilterContent light")
@Preview(name = "PriceFilterContent dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun PriceFilterContentPreview() {
    WellingtonEventsTheme {
        Column {
            PriceFilterContent(selectedPrice = 22.5, min = 15.0, max = 35.0, onPriceChange = {})
        }
    }
}
