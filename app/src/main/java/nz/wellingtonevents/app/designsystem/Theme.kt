package nz.wellingtonevents.app.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember

object WellingtonTheme {
    val colors: WellingtonColors
        @Composable
        @ReadOnlyComposable
        get() = LocalWellingtonColors.current
}

/** Material 3 with the brand colour scheme, in light or dark following the system. */
@Composable
fun WellingtonEventsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkWellingtonColors else LightWellingtonColors
    val colorScheme = remember(darkTheme) { brandColorScheme(darkTheme) }
    CompositionLocalProvider(LocalWellingtonColors provides colors) {
        MaterialTheme(colorScheme = colorScheme, content = content)
    }
}
