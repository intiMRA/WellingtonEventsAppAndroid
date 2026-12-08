package nz.wellingtonevents.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import nz.wellingtonevents.app.festivals.FestivalsRepository
import nz.wellingtonevents.app.festivals.FestivalsRepositoryError
import java.time.Clock
import java.time.LocalDate

/**
 * Which tabs the app shows: the Festivals tab joins only while festivals are running. The running festivals
 * are fetched at launch and again when the app comes back on a later day or after a failed fetch.
 */
class ContentViewModel(
    private val festivalsRepository: FestivalsRepository,
    private val clock: Clock,
) : ViewModel() {
    private val _tabs = MutableStateFlow(TABS_WITHOUT_FESTIVALS)
    val tabs: StateFlow<List<AppTab>> = _tabs.asStateFlow()

    private var fetchJob: Job? = null
    private var checkedOn: LocalDate? = null

    init {
        appBecameActive()
    }

    fun appBecameActive() {
        val today = LocalDate.now(clock)
        if (fetchJob?.isActive == true || checkedOn == today) return
        fetchJob = viewModelScope.launch {
            try {
                val festivals = festivalsRepository.currentFestivals()
                _tabs.value = if (festivals.isEmpty()) TABS_WITHOUT_FESTIVALS else AppTab.entries
                checkedOn = today
            } catch (_: FestivalsRepositoryError) {
                // The tabs stay as they are; the next return to the app tries again.
            }
        }
    }

    private companion object {
        val TABS_WITHOUT_FESTIVALS = listOf(AppTab.Events, AppTab.Map)
    }
}
