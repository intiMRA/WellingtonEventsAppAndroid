package nz.wellingtonevents.app.utils

import androidx.compose.ui.unit.Dp
import kotlin.math.log2

/** OpenFreeMap's free, keyless "liberty" style. */
const val OPEN_FREE_MAP_STYLE = "https://tiles.openfreemap.org/styles/liberty"

/** The font the liberty style serves glyphs for; map labels must name it or they don't draw. */
const val OPEN_FREE_MAP_FONT = "Noto Sans Regular"

/** The zoom at which [width] spans [spanDegrees] of longitude (MapLibre tiles are 512 dp at zoom 0). */
fun zoomShowingSpan(width: Dp, spanDegrees: Double): Double =
    log2(width.value * DEGREES_AROUND_WORLD / (TILE_SIZE_DP * spanDegrees))

private const val DEGREES_AROUND_WORLD = 360.0
private const val TILE_SIZE_DP = 512.0
