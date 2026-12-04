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

/** A chip title, resolved to text by the composable, e.g. "Sources", "Source: X" or "Sources: 3 selected". */
sealed interface ChipTitle {
    data class Plain(@param:StringRes val text: Int) : ChipTitle
    data class Single(@param:StringRes val format: Int, val value: String) : ChipTitle

    data class Count(@param:StringRes val format: Int, val count: Int) : ChipTitle

    /** "Distance: 37 km"; iOS truncates the distance to whole km. */
    data class Distance(val km: Int) : ChipTitle

    /** "Max Price: $18.00", in NZD. */
    data class MaxPrice(val price: Double) : ChipTitle

    /** "Quick Dates: This weekend". */
    data class QuickDate(val type: QuickDateType) : ChipTitle

    /** "Dates: 05 December - 12 December", or "Date: 05 December" when [end] is null. */
    data class Dates(val start: LocalDate, val end: LocalDate?) : ChipTitle
}
