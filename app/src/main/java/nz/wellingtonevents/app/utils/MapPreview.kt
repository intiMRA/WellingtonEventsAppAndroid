package nz.wellingtonevents.app.utils

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import nz.wellingtonevents.app.R
import nz.wellingtonevents.app.designsystem.Spacing
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme
import nz.wellingtonevents.app.network.Location
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.overlay.MapOverlay
import org.maplibre.compose.overlay.include
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Position

/**
 * Port of iOS `MapSnapshotView`: a still map of [location] with a pin, above the venue's address. Tapping it
 * opens directions. Without a location (still looking it up, or not found) a placeholder takes its place,
 * with a spinner while [isLoading], and the card isn't tappable. The map is 400×200 dp, twice that on wide
 * screens, showing about 0.01° around the pin as iOS does.
 */
@Composable
fun MapPreview(
    location: Location?,
    isLoading: Boolean,
    venue: String,
    onDirectionsTapped: (Location) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isWide = currentWindowAdaptiveInfo().windowSizeClass
        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val mapWidth = if (isWide) WIDE_MAP_WIDTH else MAP_WIDTH
    val directionsLabel = stringResource(R.string.a11y_open_directions)
    ElevatedCard(modifier = modifier.widthIn(max = mapWidth)) {
        Column(
            modifier = if (location != null) {
                Modifier.clickable(onClickLabel = directionsLabel, role = Role.Button) { onDirectionsTapped(location) }
            } else {
                Modifier
            },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(MAP_ASPECT_RATIO)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    location != null -> StillMap(
                        location = location,
                        zoom = zoomShowingSpan(mapWidth, MAP_SPAN_DEGREES),
                        onTapped = { onDirectionsTapped(location) },
                    )
                    isLoading -> CircularProgressIndicator()
                }
            }
            AddressRow(venue = venue)
        }
    }
}

@Composable
private fun StillMap(location: Location, zoom: Double, onTapped: () -> Unit) {
    val position = Position(latitude = location.lat, longitude = location.long)
    val pinColor = MaterialTheme.colorScheme.primary
    val pinStrokeColor = MaterialTheme.colorScheme.onPrimary
    val state = rememberMapState(
        baseStyle = BaseStyle.Uri(OPEN_FREE_MAP_STYLE),
        initialCameraPosition = CameraPosition(center = position, zoom = zoom),
    ) {
        val pin = rememberGeoJsonSource(GeoJsonData.Features(Point(position)))
        CircleLayer(
            id = PIN_LAYER_ID,
            source = pin,
            radius = const(PIN_RADIUS),
            color = const(pinColor),
            strokeColor = const(pinStrokeColor),
            strokeWidth = const(PIN_STROKE_WIDTH),
        )
    }
    MaplibreMap(
        modifier = Modifier.fillMaxSize(),
        state = state,
        interactions = MapInteractions.None,
    ) {
        // The map takes no gestures, so this layer takes the tap; the attribution button stays on top.
        Box(Modifier.fillMaxSize().clickable(onClick = onTapped))
        include(MapOverlay.AttributionOnly)
    }
}

@Composable
private fun AddressRow(venue: String) {
    Row(
        modifier = Modifier.padding(Spacing.medium),
        horizontalArrangement = Arrangement.spacedBy(Spacing.extraSmall),
    ) {
        Text(
            text = stringResource(R.string.address),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = venue, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

private const val PIN_LAYER_ID = "pin"
private val PIN_RADIUS = 8.dp
private val PIN_STROKE_WIDTH = 2.dp
private val MAP_WIDTH = 400.dp
private val WIDE_MAP_WIDTH = 800.dp
private const val MAP_ASPECT_RATIO = 2f
private const val MAP_SPAN_DEGREES = 0.01

@Preview(name = "MapPreview light", widthDp = 360)
@Preview(name = "MapPreview dark", widthDp = 360, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MapPreviewPreview() {
    WellingtonEventsTheme {
        MapPreview(location = null, isLoading = true, venue = "Te Papa, Wellington", onDirectionsTapped = {})
    }
}
