package nz.wellingtonevents.app.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme

/** Brand colours that have no Material 3 colour role. Read them through [WellingtonTheme.colors]. */
@Immutable
data class WellingtonColors(
    val wellingtonYellow: Color,
    /** Text and icons on [wellingtonYellow]. */
    val onWellingtonYellow: Color,
)

/** The brand accent, the seed of the Material 3 scheme. */
private val Accent = Color(0xFF673AB7)
private val WellingtonYellow = Color(0xFFFEDB68)
private val OnWellingtonYellow = Color(0xFF231B00)

internal val LightWellingtonColors = WellingtonColors(
    wellingtonYellow = WellingtonYellow,
    onWellingtonYellow = OnWellingtonYellow,
)

internal val DarkWellingtonColors = WellingtonColors(
    wellingtonYellow = WellingtonYellow,
    onWellingtonYellow = OnWellingtonYellow,
)

internal val LocalWellingtonColors = staticCompositionLocalOf { LightWellingtonColors }

/** The Material 3 scheme generated from the brand accent; dynamic (wallpaper) colour is not used. */
internal fun brandColorScheme(darkTheme: Boolean): ColorScheme = dynamicColorScheme(
    seedColor = Accent,
    isDark = darkTheme,
    isAmoled = false,
    style = PaletteStyle.TonalSpot,
)
