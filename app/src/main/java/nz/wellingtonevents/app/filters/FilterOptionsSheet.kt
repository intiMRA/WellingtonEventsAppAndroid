package nz.wellingtonevents.app.filters

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme

/**
 * The multi-select sheet for sources or event types (iOS `FilterOptionsView`). Values keep the order they
 * were ticked in. Apply with nothing ticked only closes the sheet, leaving the applied filter as it was.
 */
@Composable
fun FilterOptionsSheet(
    options: List<String>,
    initiallySelected: List<String>,
    onApply: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selected by rememberSaveable { mutableStateOf(initiallySelected) }
    FilterSheet(
        onDismiss = onDismiss,
        onApply = {
            if (selected.isNotEmpty()) onApply(selected)
            onDismiss()
        },
        modifier = modifier,
    ) {
        FilterOptionsList(
            options = options,
            selected = selected,
            onToggle = { option -> selected = if (option in selected) selected - option else selected + option },
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

@Composable
private fun FilterOptionsList(
    options: List<String>,
    selected: List<String>,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier = modifier) {
        items(options, key = { it }) { option ->
            SheetCheckboxItem(text = option, checked = option in selected, onToggle = { onToggle(option) })
        }
    }
}

/** A ticked-or-not row in a bottom sheet list, with a divider under it; the whole row toggles. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetCheckboxItem(text: String, checked: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        ListItem(
            headlineContent = { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingContent = { Checkbox(checked = checked, onCheckedChange = null) },
            colors = ListItemDefaults.colors(containerColor = BottomSheetDefaults.ContainerColor),
            modifier = Modifier.toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() }),
        )
        HorizontalDivider()
    }
}

@Preview(name = "FilterOptionsList light")
@Preview(name = "FilterOptionsList dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun FilterOptionsListPreview() {
    WellingtonEventsTheme {
        FilterOptionsList(options = listOf("Eventfinda", "Humanitix", "Ticketek"), selected = listOf("Humanitix"), onToggle = {})
    }
}
