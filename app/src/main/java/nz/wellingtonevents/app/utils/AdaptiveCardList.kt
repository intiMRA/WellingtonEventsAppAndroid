package nz.wellingtonevents.app.utils

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.designsystem.DesignAnimation
import nz.wellingtonevents.app.designsystem.LottieView
import nz.wellingtonevents.app.designsystem.Spacing

/** Runs [scrollToTop] each time [requests] changes from the count last handled, which is saved with the screen. */
@Composable
private fun ScrollToTopEffect(requests: Int, scrollToTop: suspend () -> Unit) {
    var handledRequests by rememberSaveable { mutableIntStateOf(requests) }
    LaunchedEffect(requests) {
        if (requests == handledRequests) return@LaunchedEffect
        scrollToTop()
        handledRequests = requests
    }
}

/** Padding around a list of cards, inside the screen margins. */
val CardListPadding = PaddingValues(horizontal = Spacing.large, vertical = Spacing.small)

/**
 * Cards in one column, or on wide screens in as many columns as fit. The list
 * scrolls to the top whenever [scrollToTopRequests] grows, but not when it comes back on screen with a
 * count it has already scrolled for.
 */
@Composable
fun <T> AdaptiveCardList(
    items: List<T>,
    key: (T) -> Any,
    scrollToTopRequests: Int,
    modifier: Modifier = Modifier,
    card: @Composable (T) -> Unit,
) {
    val isWide = currentWindowAdaptiveInfo().windowSizeClass
        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    if (isWide) {
        val gridState = rememberLazyGridState()
        ScrollToTopEffect(scrollToTopRequests) { gridState.scrollToItem(0) }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = CARD_MIN_WIDTH),
            state = gridState,
            modifier = modifier.fillMaxSize(),
            contentPadding = CardListPadding,
            verticalArrangement = Arrangement.spacedBy(Spacing.large),
            horizontalArrangement = Arrangement.spacedBy(Spacing.large),
        ) {
            items(items, key = key) { card(it) }
        }
    } else {
        val listState = rememberLazyListState()
        ScrollToTopEffect(scrollToTopRequests) { listState.scrollToItem(0) }
        LazyColumn(
            state = listState,
            modifier = modifier.fillMaxSize(),
            contentPadding = CardListPadding,
            verticalArrangement = Arrangement.spacedBy(Spacing.large),
        ) {
            items(items, key = key) { card(it) }
        }
    }
}

/** The brand fountain animation with "Loading...", shown in place of a list on its first load. */
@Composable
fun LoadingView(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        LottieView(
            animation = DesignAnimation.Fountain,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        )
        Text(
            text = stringResource(R.string.loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = Spacing.large),
        )
    }
}

/** Says the first load failed, with a button to try again. */
@Composable
fun LoadFailedView(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(Spacing.large),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.large, Alignment.CenterVertically),
    ) {
        Text(
            text = stringResource(R.string.couldn_t_load),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onRetry) { Text(stringResource(R.string.try_again)) }
    }
}

/** [text] in place of an empty list; scrollable so pull to refresh still works. */
@Composable
fun EmptyListView(text: String, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = CardListPadding) {
        item {
            Text(text = text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A card is never narrower than this, so wide screens get as many columns as fit. */
private val CARD_MIN_WIDTH = 320.dp
