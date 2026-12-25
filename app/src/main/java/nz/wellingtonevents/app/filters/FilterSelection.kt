package nz.wellingtonevents.app.filters

import androidx.annotation.StringRes
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flow
import nz.wellingtonevents.app.R
import java.time.Clock
import java.time.LocalDate
import kotlin.time.Duration.Companion.milliseconds

/** What the Dates sheet opens on, and what it applies: a date range and an optional quick date. */
data class DatesSelection(val startDate: LocalDate, val endDate: LocalDate, val quickDate: QuickDateType?)

/** The selection with From moved to [date]; a To before it moves with it. */
fun DatesSelection.movingStart(date: LocalDate): DatesSelection = copy(startDate = date, endDate = maxOf(endDate, date))

/** The applied date range (today when none) and quick date. */
fun List<EventFilter>.datesSelection(today: LocalDate): DatesSelection {
    val dates = selectedFilter<DateFilter>()
    return DatesSelection(
        startDate = dates?.startDate ?: today,
        endDate = dates?.endDate ?: today,
        quickDate = selectedFilter<QuickDateFilter>()?.type,
    )
}

/** Replaces the date filters with [selection]'s quick date when there is one, else its date range. */
fun List<EventFilter>.withDates(selection: DatesSelection, clock: Clock): List<EventFilter> {
    val filter = selection.quickDate?.let { QuickDateFilter(it, clock) } ?: DateFilter(selection.startDate, selection.endDate)
    return filterNot { it.id == FilterId.Date || it.id == FilterId.QuickDate } + filter
}

/** Replaces the search filter with one for [text], or removes it when [text] is empty. */
fun List<EventFilter>.withSearch(text: String): List<EventFilter> = withSearch(text, FilterId.Search, ::SearchFilter)

/** Replaces the filter with [searchId] with [searchFilter] for [text], or removes it when [text] is empty. */
fun <Id, F : SelectedFilter<Id>> List<F>.withSearch(text: String, searchId: Id, searchFilter: (String) -> F): List<F> {
    val others = filterNot { it.id == searchId }
    return if (text.isEmpty()) others else others + searchFilter(text)
}

/** A filter selected on a list; each [id] is selected at most once. */
interface SelectedFilter<Id> {
    val id: Id
}

/** The selected filter of type [T], if any. */
inline fun <reified T : SelectedFilter<*>> List<SelectedFilter<*>>.selectedFilter(): T? = filterIsInstance<T>().firstOrNull()

/** Replaces the filter with [filter]'s id, if any, with [filter]. */
fun <F : SelectedFilter<*>> List<F>.replacing(filter: F): List<F> = filterNot { it.id == filter.id } + filter

/** Removes the filter with [filter]'s id when one is selected, else adds [filter]. */
fun <F : SelectedFilter<*>> List<F>.toggling(filter: F): List<F> =
    if (any { it.id == filter.id }) filterNot { it.id == filter.id } else this + filter

/** Removes the filters with [ids]; clearing Date also clears QuickDate, as they share a chip. */
fun List<EventFilter>.clearing(ids: Collection<FilterId>): List<EventFilter> {
    val cleared = if (FilterId.Date in ids) ids + FilterId.QuickDate else ids
    return filterNot { it.id in cleared }
}

val List<EventFilter>.distanceKm: Double? get() = selectedFilter<DistanceFilter>()?.distanceKm

/** The Dates chip: the quick date's title when one is on, else the range or the single day. */
fun List<EventFilter>.datesChip(): FilterChipModel<FilterId> {
    val isSelected = any { it.id == FilterId.Date || it.id == FilterId.QuickDate }
    return FilterChipModel(FilterId.Date, datesChipTitle(), isSelected, hasOptions = true)
}

/** The Distance chip: "Within 37 km" when applied. */
fun List<EventFilter>.distanceChip(): FilterChipModel<FilterId> = distanceChip(FilterId.Distance, distanceKm)

/** A Distance chip for [id]: "Within 37 km" when [distanceKm] is applied, else "Distance". */
fun <Id> distanceChip(id: Id, distanceKm: Double?): FilterChipModel<Id> {
    val title = distanceKm?.let { ChipTitle.Distance(it.toInt()) } ?: ChipTitle.Plain(R.string.distance)
    return FilterChipModel(id, title, isSelected = distanceKm != null, hasOptions = true)
}

/**
 * A chip for a multi-value filter: its [name] when nothing is selected, the value when one is, and the
 * name with the count for several.
 */
fun <Id> optionsChip(id: Id, @StringRes name: Int, values: List<String>?): FilterChipModel<Id> {
    val title = when {
        values == null -> ChipTitle.Plain(name)
        values.size > 1 -> ChipTitle.Count(name, values.size)
        else -> ChipTitle.Single(values.firstOrNull().orEmpty())
    }
    return FilterChipModel(id, title, isSelected = values != null, hasOptions = true)
}

private fun List<EventFilter>.datesChipTitle(): ChipTitle {
    selectedFilter<QuickDateFilter>()?.let { return ChipTitle.QuickDate(it.type) }
    val dates = selectedFilter<DateFilter>() ?: return ChipTitle.Plain(R.string.dates)
    return ChipTitle.Dates(dates.startDate, dates.endDate.takeIf { it > dates.startDate })
}

/** iOS debounces the search field by 0.1 s. */
val SEARCH_DEBOUNCE = 100.milliseconds

/** Where a list's ViewModel keeps the search text in its saved state, so it survives process death. */
const val SEARCH_TEXT_KEY = "searchText"

/** The search text once typing pauses, only when it differs from the last one searched (initially empty), as on iOS. */
@OptIn(FlowPreview::class)
fun Flow<String>.debouncedSearch(): Flow<String> = flow {
    var searched = ""
    debounce(SEARCH_DEBOUNCE).collect { text ->
        if (text == searched) return@collect
        searched = text
        emit(text)
    }
}
