package nz.wellingtonevents.app.calendar

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import java.time.LocalDateTime
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme
import nz.wellingtonevents.app.filters.FilterSheet
import nz.wellingtonevents.app.utils.displayAsAllDay
import nz.wellingtonevents.app.utils.rememberDisplayDateFormats

/**
 * The event's dates, soonest first, as a single-choice list; "Add to calendar" is disabled until one is
 * picked.
 */
@Composable
fun DatePickerSheet(
    dates: List<LocalDateTime>,
    onAddToCalendar: (LocalDateTime) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableStateOf<LocalDateTime?>(null) }
    val sortedDates = remember(dates) { dates.sorted() }
    FilterSheet(
        title = stringResource(R.string.choose_a_date),
        onDismiss = onDismiss,
        onApply = { selected?.let(onAddToCalendar) },
        modifier = modifier,
        applyEnabled = selected != null,
        applyText = stringResource(R.string.add_to_calendar),
    ) {
        DateOptions(
            dates = sortedDates,
            selected = selected,
            onDateTapped = { selected = it },
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateOptions(
    dates: List<LocalDateTime>,
    selected: LocalDateTime?,
    onDateTapped: (LocalDateTime) -> Unit,
    modifier: Modifier = Modifier,
) {
    val formats = rememberDisplayDateFormats()
    LazyColumn(modifier = modifier.selectableGroup()) {
        items(dates, key = { it.toString() }) { date ->
            val formatter = if (date.displayAsAllDay) formats.weekdayDayMonth else formats.weekdayDayMonthTime
            ListItem(
                headlineContent = { Text(date.format(formatter)) },
                leadingContent = { RadioButton(selected = date == selected, onClick = null) },
                colors = ListItemDefaults.colors(containerColor = BottomSheetDefaults.ContainerColor),
                modifier = Modifier.selectable(selected = date == selected, role = Role.RadioButton, onClick = { onDateTapped(date) }),
            )
        }
    }
}

@Preview(name = "Date picker light", widthDp = 360)
@Preview(name = "Date picker dark", widthDp = 360, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DateOptionsPreview() {
    val date = LocalDateTime.of(2026, 12, 5, 19, 30)
    WellingtonEventsTheme {
        DateOptions(dates = listOf(date, date.plusDays(1), date.plusDays(7)), selected = date, onDateTapped = {})
    }
}
