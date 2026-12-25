package nz.wellingtonevents.app.filters

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.designsystem.Spacing
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import nz.wellingtonevents.app.utils.rememberDisplayDateFormats

/**
 * The Dates sheet (iOS `DatesFilterView`): a From/To range and the quick dates. A quick date wins over
 * the range, which is then shown greyed out; moving From past To moves To with it.
 */
@Composable
fun DatesFilterSheet(
    startDate: LocalDate,
    endDate: LocalDate,
    quickDate: QuickDateType?,
    onApply: (LocalDate, LocalDate, QuickDateType?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var start by rememberSaveable { mutableStateOf(startDate) }
    var end by rememberSaveable { mutableStateOf(endDate) }
    var quick by rememberSaveable { mutableStateOf(quickDate) }
    FilterSheet(
        title = stringResource(R.string.dates),
        onDismiss = onDismiss,
        onApply = { onApply(start, end, quick) },
        modifier = modifier,
    ) {
        ScrollingSheetContent {
            DatesFilterContent(
                start = start,
                end = end,
                quickDate = quick,
                onStartChange = {
                    val moved = DatesSelection(start, end, quick).movingStart(it)
                    start = moved.startDate
                    end = moved.endDate
                },
                onEndChange = { end = it },
                onQuickDateTapped = { quick = if (quick == it) null else it },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DatesFilterContent(
    start: LocalDate,
    end: LocalDate,
    quickDate: QuickDateType?,
    onStartChange: (LocalDate) -> Unit,
    onEndChange: (LocalDate) -> Unit,
    onQuickDateTapped: (QuickDateType) -> Unit,
) {
    DateRow(label = R.string.from, date = start, enabled = quickDate == null, onDateChange = onStartChange)
    DateRow(label = R.string.to, date = end, enabled = quickDate == null, earliest = start, onDateChange = onEndChange)
    HorizontalDivider()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
        QuickDateType.entries.forEach { type ->
            SheetOptionChip(label = stringResource(type.title), selected = quickDate == type, onClick = { onQuickDateTapped(type) })
        }
    }
}

/** "From" or "To" and a button showing the date, which opens a date picker no earlier than [earliest]. */
@Composable
private fun DateRow(
    @StringRes label: Int,
    date: LocalDate,
    enabled: Boolean,
    onDateChange: (LocalDate) -> Unit,
    earliest: LocalDate? = null,
) {
    var isPickerOpen by rememberSaveable { mutableStateOf(false) }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(onClick = { isPickerOpen = true }, enabled = enabled) {
            Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
            Text(date.format(rememberDisplayDateFormats().dayMonthYear))
        }
    }
    if (isPickerOpen) {
        DatePickerDialogFor(
            date = date,
            earliest = earliest,
            onConfirm = {
                onDateChange(it)
                isPickerOpen = false
            },
            onDismiss = { isPickerOpen = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerDialogFor(
    date: LocalDate,
    earliest: LocalDate?,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = date.toPickerMillis(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = earliest == null || utcTimeMillis >= earliest.toPickerMillis()
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { state.selectedDateMillis?.let { onConfirm(it.toPickerDate()) } ?: onDismiss() }) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DatePicker(state = state)
    }
}

/** Material's date picker works in UTC midnight milliseconds. */
private fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toPickerDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@Preview(name = "DatesFilterContent light")
@Preview(name = "DatesFilterContent dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DatesFilterContentPreview() {
    WellingtonEventsTheme {
        Column {
            DatesFilterContent(
                start = LocalDate.of(2026, 12, 5),
                end = LocalDate.of(2026, 12, 12),
                quickDate = QuickDateType.ThisWeekend,
                onStartChange = {},
                onEndChange = {},
                onQuickDateTapped = {},
            )
        }
    }
}
