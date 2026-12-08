package nz.wellingtonevents.app.filters

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DockedSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme

/**
 * The events search field: a Material search bar that filters the list in place. While focused the
 * leading search icon becomes a back arrow that leaves the field, as system back does; X clears the text.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @StringRes placeholder: Int = R.string.search_for_events_in_welly,
) {
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }
    BackHandler(enabled = isFocused) { focusManager.clearFocus() }
    DockedSearchBar(
        inputField = {
            SearchBarDefaults.InputField(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = { focusManager.clearFocus() },
                expanded = false,
                onExpandedChange = {},
                modifier = Modifier.onFocusChanged { isFocused = it.isFocused },
                enabled = enabled,
                placeholder = { Text(stringResource(placeholder)) },
                leadingIcon = {
                    if (isFocused) {
                        IconButton(onClick = { focusManager.clearFocus() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.a11y_close_search))
                        }
                    } else {
                        Icon(Icons.Filled.Search, contentDescription = null)
                    }
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Filled.Close, stringResource(R.string.a11y_clear_search))
                        }
                    }
                } else {
                    null
                },
            )
        },
        expanded = false,
        onExpandedChange = {},
        modifier = modifier.fillMaxWidth(),
    ) {}
}

@Preview(name = "EventsSearchBar light")
@Preview(name = "EventsSearchBar dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun EventsSearchBarPreview() {
    WellingtonEventsTheme {
        EventsSearchBar(query = "Jazz", onQueryChange = {})
    }
}
