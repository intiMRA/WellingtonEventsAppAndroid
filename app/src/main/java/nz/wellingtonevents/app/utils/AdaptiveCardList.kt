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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.window.core.layout.WindowSizeClass
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.designsystem.DesignAnimation
import nz.wellingtonevents.app.designsystem.LottieView
import nz.wellingtonevents.app.designsystem.Spacing

/** Padding around a list of cards, inside the screen margins. */
val CardListPadding = PaddingValues(horizontal = Spacing.large, vertical = Spacing.small)

/**
 * Cards in one column, or two on wide screens as iOS halves the cards on a regular size class. The list
 * scrolls to the top whenever [scrollToTopRequests] grows.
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
        LaunchedEffect(scrollToTopRequests) { if (scrollToTopRequests > 0) gridState.scrollToItem(0) }
        LazyVerticalGrid(
            columns = GridCells.Fixed(GRID_COLUMNS),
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
        LaunchedEffect(scrollToTopRequests) { if (scrollToTopRequests > 0) listState.scrollToItem(0) }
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

private const val GRID_COLUMNS = 2
