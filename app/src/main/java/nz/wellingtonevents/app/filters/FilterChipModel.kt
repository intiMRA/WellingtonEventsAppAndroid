package nz.wellingtonevents.app.filters

import androidx.annotation.StringRes
import java.time.LocalDate

/** A chip in the filter row, for a filter identified by [Id]. Chips with options show a chevron, or a clear button when selected. */
data class FilterChipModel<Id>(
    val id: Id,
    val title: ChipTitle,
    val isSelected: Boolean,
    val hasOptions: Boolean,
)

/** A chip title, resolved to text by the composable, e.g. "Sources", "Eventfinda" or "Sources · 3". */
sealed interface ChipTitle {
    data class Plain(@param:StringRes val text: Int) : ChipTitle
    data class Single(val value: String) : ChipTitle

    data class Count(@param:StringRes val name: Int, val count: Int) : ChipTitle

    /** "Within 37 km"; the distance is truncated to whole km. */
    data class Distance(val km: Int) : ChipTitle

    /** "Up to $18.00", in NZD. */
    data class MaxPrice(val price: Double) : ChipTitle

    /** The quick date's name, e.g. "This weekend". */
    data class QuickDate(val type: QuickDateType) : ChipTitle

    /** The range, e.g. "5 Dec – 12 Dec", or the single day when [end] is null. */
    data class Dates(val start: LocalDate, val end: LocalDate?) : ChipTitle
}
