package nz.wellingtonevents.app.festivals

import androidx.annotation.DrawableRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import nz.wellingtonevents.app.R

/** A row of the festivals list and where tapping it goes. */
sealed interface FestivalRow {
    /** Burger Wellington, whose row always reads "Burger Wellington" with the burger icon, as on iOS. */
    data object Burgers : FestivalRow

    /** Any other festival: its name and icon, opening its own events list. */
    data class Listing(val festival: FestivalDetails) : FestivalRow {
        @get:DrawableRes
        val icon: Int? get() = festivalIcon(festival.icon)
    }
}

/** The bundled image for the feed's `icon` name; null for a name the app has no image for. */
@DrawableRes
private fun festivalIcon(name: String): Int? = when (name) {
    "burger" -> R.drawable.burger
    "heritage" -> R.drawable.heritage
    "movie" -> R.drawable.movie
    "theater" -> R.drawable.theater
    else -> null
}

/** Port of iOS `FestivalsViewModel`: the festivals in `currentFestivalDetails.json`. */
class FestivalsViewModel(private val repository: FestivalsRepository) : ViewModel() {
    private val _rows = MutableStateFlow<List<FestivalRow>>(emptyList())
    val rows: StateFlow<List<FestivalRow>> = _rows.asStateFlow()

    private var fetchJob: Job? = null

    /** Fetches until festivals have loaded, then keeps them, as on iOS. A failed fetch shows no festivals. */
    fun screenAppeared() {
        if (_rows.value.isNotEmpty() || fetchJob?.isActive == true) return
        fetchJob = viewModelScope.launch {
            _rows.value = try {
                repository.festivalDetails().distinctBy { it.name }.map(::row)
            } catch (_: FestivalsRepositoryError) {
                emptyList()
            }
        }
    }

    private fun row(festival: FestivalDetails): FestivalRow =
        if (festival.name == Festival.BurgerWellington.rawValue) FestivalRow.Burgers else FestivalRow.Listing(festival)
}
