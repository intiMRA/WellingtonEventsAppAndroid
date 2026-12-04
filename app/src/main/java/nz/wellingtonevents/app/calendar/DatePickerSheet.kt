package nz.wellingtonevents.app.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.designsystem.Spacing
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme
import nz.wellingtonevents.app.filters.FilterSheet
import nz.wellingtonevents.app.utils.DateFormats
import nz.wellingtonevents.app.utils.displayAsAllDay
import java.time.LocalDateTime
import java.util.Locale

/** One month heading of the date picker and its dates. */
data class MonthDates(val month: String, val dates: List<LocalDateTime>)

/**
 * iOS `datesByMonth`: [dates] sorted, grouped by their `MMM` name in first-seen order. The key has no year,
 * so the same month of different years shares a heading, as on iOS.
 */
fun datesByMonth(dates: List<LocalDateTime>, locale: Locale = Locale.getDefault()): List<MonthDates> {
    val formatter = DateFormats.month(locale)
    return dates.sorted()
        .groupBy { it.format(formatter) }
        .map { (month, monthDates) -> MonthDates(month, monthDates) }
}

/**
 * Port of iOS `DatePickerView`: the event's dates by month; one can be picked. "Add To Calendar" is disabled
 * until a date is picked.
 */
@Composable
fun DatePickerSheet(
    dates: List<LocalDateTime>,
    onAddToCalendar: (LocalDateTime) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableStateOf<LocalDateTime?>(null) }
    val months = remember(dates) { datesByMonth(dates) }
    FilterSheet(
        onDismiss = onDismiss,
        onApply = { selected?.let(onAddToCalendar) },
        modifier = modifier,
        applyEnabled = selected != null,
        applyText = stringResource(R.string.add_to_calendar),
    ) {
        DatesByMonth(months = months, selected = selected, onDateTapped = { selected = it })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DatesByMonth(months: List<MonthDates>, selected: LocalDateTime?, onDateTapped: (LocalDateTime) -> Unit) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Spacing.medium),
    ) {
        months.forEach { month ->
            Text(text = month.month, style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.small),
                verticalArrangement = Arrangement.spacedBy(Spacing.small),
            ) {
                month.dates.forEach { date ->
                    DateOption(date = date, isSelected = date == selected, onClick = { onDateTapped(date) })
                }
            }
        }
    }
}

@Composable
private fun DateOption(date: LocalDateTime, isSelected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier
            .sizeIn(minWidth = MIN_OPTION_SIZE, minHeight = MIN_OPTION_SIZE)
            .semantics { this.selected = isSelected },
        colors = if (isSelected) {
            CardDefaults.outlinedCardColors(containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer)
        } else {
            CardDefaults.outlinedCardColors()
        },
    ) {
        Column(
            modifier = Modifier
                .sizeIn(minWidth = MIN_OPTION_SIZE, minHeight = MIN_OPTION_SIZE)
                .padding(Spacing.small),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(text = date.format(DateFormats.day), style = MaterialTheme.typography.titleMedium)
            if (!date.displayAsAllDay) {
                Text(text = date.format(DateFormats.time()), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** Material's minimum touch target. */
private val MIN_OPTION_SIZE = 48.dp

@Preview(name = "Date picker light", widthDp = 360)
@Preview(name = "Date picker dark", widthDp = 360, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DatesByMonthPreview() {
    WellingtonEventsTheme {
        DatesByMonth(
            months = datesByMonth(
                listOf(
                    LocalDateTime.of(2026, 12, 5, 19, 30),
                    LocalDateTime.of(2026, 12, 6, 1, 1),
                    LocalDateTime.of(2027, 1, 9, 14, 0),
                ),
            ),
            selected = LocalDateTime.of(2026, 12, 5, 19, 30),
            onDateTapped = {},
        )
    }
}
