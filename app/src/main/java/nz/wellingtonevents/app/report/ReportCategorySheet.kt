package nz.wellingtonevents.app.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.launch
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.designsystem.Spacing
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme
import nz.wellingtonevents.app.filters.SheetCheckboxItem
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.network.EventsRepository

/**
 * The report sheet for [event], with its own [ReportCategoryViewModel] that lives as long as the sheet is
 * shown (and across configuration changes). [onDismiss] runs once the sheet has closed.
 */
@Composable
fun ReportCategoryRoute(
    event: EventInfo,
    eventTypes: List<String>,
    repository: EventsRepository,
    onDismiss: () -> Unit,
) {
    val viewModel: ReportCategoryViewModel = viewModel(
        viewModelStoreOwner = rememberViewModelStoreOwner(),
        factory = viewModelFactory { initializer { ReportCategoryViewModel(event, eventTypes, repository) } },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ReportCategorySheet(
        event = viewModel.event,
        eventTypes = viewModel.eventTypes,
        state = state,
        actions = ReportCategoryActions(
            onToggle = viewModel::toggle,
            onNoteChanged = viewModel::onNoteChanged,
            onSend = viewModel::submit,
            onErrorDismissed = viewModel::dismissError,
            onDismiss = onDismiss,
        ),
    )
}

data class ReportCategoryActions(
    val onToggle: (String) -> Unit,
    val onNoteChanged: (String) -> Unit,
    val onSend: () -> Unit,
    val onErrorDismissed: () -> Unit,
    /** The sheet has closed: cancelled, swiped away or sent. */
    val onDismiss: () -> Unit,
)

/**
 * The current categories, a tick list of every category, and a note, above Cancel and Send. Send shows a
 * spinner while sending; a failure shows the error dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportCategorySheet(
    event: EventInfo,
    eventTypes: List<String>,
    state: ReportCategoryUiState,
    actions: ReportCategoryActions,
    modifier: Modifier = Modifier,
) {
    val sheetState = rememberModalBottomSheetState()
    val scope = rememberCoroutineScope()
    val hideThenDismiss: () -> Unit = {
        scope.launch { sheetState.hide() }.invokeOnCompletion { actions.onDismiss() }
    }
    LaunchedEffect(state.isSent) { if (state.isSent) hideThenDismiss() }
    ModalBottomSheet(onDismissRequest = actions.onDismiss, modifier = modifier, sheetState = sheetState) {
        Column(
            modifier = Modifier.padding(horizontal = Spacing.large).padding(bottom = Spacing.large),
            verticalArrangement = Arrangement.spacedBy(Spacing.large),
        ) {
            Text(text = stringResource(R.string.report_category), style = MaterialTheme.typography.titleLarge)
            ReportCategoryContent(
                event = event,
                eventTypes = eventTypes,
                state = state,
                actions = actions,
                modifier = Modifier.weight(1f, fill = false),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.small, alignment = Alignment.End),
            ) {
                TextButton(onClick = hideThenDismiss) { Text(stringResource(R.string.cancel)) }
                Button(onClick = actions.onSend, enabled = state.canSubmit && !state.isSending) {
                    if (state.isSending) {
                        CircularProgressIndicator(modifier = Modifier.size(ButtonDefaults.IconSize))
                    } else {
                        Text(stringResource(R.string.send))
                    }
                }
            }
        }
    }
    if (state.isErrorShown) {
        AlertDialog(
            onDismissRequest = actions.onErrorDismissed,
            confirmButton = { TextButton(onClick = actions.onErrorDismissed) { Text(stringResource(R.string.ok)) } },
            title = { Text(stringResource(R.string.couldn_t_send_report)) },
            text = { Text(stringResource(R.string.couldn_t_send_your_report_please_try_again)) },
        )
    }
}

@Composable
private fun ReportCategoryContent(
    event: EventInfo,
    eventTypes: List<String>,
    state: ReportCategoryUiState,
    actions: ReportCategoryActions,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.extraSmall)) {
        item { SectionHeader(stringResource(R.string.currently_categorised_as)) }
        item { Text(text = event.name, style = MaterialTheme.typography.titleMedium, color = colors.onSurface) }
        item {
            Text(
                text = event.labels.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: stringResource(R.string.no_category),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
        if (eventTypes.isNotEmpty()) {
            item { SectionHeader(stringResource(R.string.what_should_it_be)) }
            items(eventTypes, key = { it }) { category ->
                SheetCheckboxItem(text = category, checked = state.isSelected(category), onToggle = { actions.onToggle(category) })
            }
        }
        item { SectionHeader(stringResource(R.string.note)) }
        item {
            OutlinedTextField(
                value = state.note,
                onValueChange = actions.onNoteChanged,
                placeholder = { Text(stringResource(R.string.add_a_note_optional)) },
                minLines = NOTE_MIN_LINES,
                maxLines = NOTE_MAX_LINES,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = Spacing.medium),
    )
}

private const val NOTE_MIN_LINES = 3
private const val NOTE_MAX_LINES = 6

@Preview(name = "ReportCategoryContent light", widthDp = 360)
@Preview(name = "ReportCategoryContent dark", widthDp = 360, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ReportCategoryContentPreview() {
    WellingtonEventsTheme {
        ReportCategoryContent(
            event = EventInfo(
                id = "1",
                name = "Jazz Night",
                description = "",
                imageUrl = null,
                venue = "Meow",
                dates = emptyList(),
                displayDate = "Sat 14 Mar",
                url = "https://example.com",
                source = "Eventfinda",
                labels = listOf("Music"),
                location = null,
            ),
            eventTypes = listOf("Food", "Music", "Theatre"),
            state = ReportCategoryUiState(selectedCategories = setOf("Theatre")),
            actions = ReportCategoryActions({}, {}, {}, {}, {}),
        )
    }
}
