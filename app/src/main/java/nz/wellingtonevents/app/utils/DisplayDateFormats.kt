package nz.wellingtonevents.app.utils

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Dates and times written the way [locale] and the device's 12/24-hour setting write them. */
class DisplayDateFormats(private val locale: Locale, is24Hour: Boolean) {
    private val timeSkeleton = if (is24Hour) "Hm" else "hma"

    /** E.g. "Sat, 5 Dec". */
    val weekdayDayMonth: DateTimeFormatter = formatter("EEEdMMM", fallback = "EEE d MMM")

    /** E.g. "Sat, 5 Dec, 7:30 pm". */
    val weekdayDayMonthTime: DateTimeFormatter =
        formatter("EEEdMMM$timeSkeleton", fallback = if (is24Hour) "EEE d MMM HH:mm" else "EEE d MMM h:mm a")

    /** E.g. "5 Dec". */
    val dayMonth: DateTimeFormatter = formatter("dMMM", fallback = "d MMM")

    /** E.g. "5 Dec 2026". */
    val dayMonthYear: DateTimeFormatter = formatter("dMMMy", fallback = "d MMM yyyy")

    /** The platform's best pattern for [skeleton]; [fallback] when it uses a letter `java.time` can't format. */
    private fun formatter(skeleton: String, fallback: String): DateTimeFormatter = try {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
    } catch (_: IllegalArgumentException) {
        DateTimeFormatter.ofPattern(fallback, locale)
    }
}

@Composable
fun rememberDisplayDateFormats(): DisplayDateFormats {
    val locale = LocalConfiguration.current.locales[0]
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    return remember(locale, is24Hour) { DisplayDateFormats(locale, is24Hour) }
}
