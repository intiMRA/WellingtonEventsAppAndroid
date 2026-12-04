package nz.wellingtonevents.app.festivals

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme
import nz.wellingtonevents.app.utils.WellingtonTopBar

/** The Festivals tab's root: wires [FestivalsViewModel] into [FestivalsScreen], refetching each time it appears. */
@Composable
fun FestivalsRoute(viewModel: FestivalsViewModel, onRowTapped: (FestivalRow) -> Unit, modifier: Modifier = Modifier) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.screenAppeared() }
    FestivalsScreen(rows = rows, onRowTapped = onRowTapped, modifier = modifier)
}

/** The running festivals, one row each; as on iOS, nothing shows while loading or when there are none. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FestivalsScreen(rows: List<FestivalRow>, onRowTapped: (FestivalRow) -> Unit, modifier: Modifier = Modifier) {
    Scaffold(modifier = modifier, topBar = { WellingtonTopBar() }) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            items(rows, key = { it.key }) { row ->
                FestivalListItem(row = row, onTapped = { onRowTapped(row) })
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun FestivalListItem(row: FestivalRow, onTapped: () -> Unit, modifier: Modifier = Modifier) {
    val (title, icon) = when (row) {
        FestivalRow.Burgers -> stringResource(R.string.burger_wellington) to R.drawable.burger
        is FestivalRow.Listing -> row.festival.name to row.icon
    }
    ListItem(
        modifier = modifier.clickable(onClick = onTapped),
        headlineContent = { Text(title) },
        leadingContent = icon?.let {
            { Image(painterResource(it), contentDescription = null, modifier = Modifier.size(ICON_SIZE)) }
        },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
    )
}

/** Rows are keyed by festival name, as on iOS. */
private val FestivalRow.key: String
    get() = when (this) {
        FestivalRow.Burgers -> Festival.BurgerWellington.rawValue
        is FestivalRow.Listing -> festival.name
    }

/** The festival images are drawn for a 40 dp leading slot, Material's list-item avatar size. */
private val ICON_SIZE = 40.dp

@Preview(name = "FestivalsScreen light")
@Preview(name = "FestivalsScreen dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun FestivalsScreenPreview() {
    WellingtonEventsTheme {
        FestivalsScreen(
            rows = listOf(
                FestivalRow.Burgers,
                FestivalRow.Listing(FestivalDetails(id = "1", name = "Heritage Festival", url = "", icon = "heritage")),
            ),
            onRowTapped = {},
        )
    }
}
