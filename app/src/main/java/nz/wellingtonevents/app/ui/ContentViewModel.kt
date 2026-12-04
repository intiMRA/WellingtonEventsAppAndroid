package nz.wellingtonevents.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import nz.wellingtonevents.app.festivals.FestivalsRepository
import nz.wellingtonevents.app.festivals.FestivalsRepositoryError

/**
 * Port of iOS `ContentViewModel`: which tabs the app shows. It fetches the running festivals once per launch;
 * the Festivals tab joins only when there are some.
 */
class ContentViewModel(private val festivalsRepository: FestivalsRepository) : ViewModel() {
    private val _tabs = MutableStateFlow(listOf(AppTab.Events, AppTab.Map))
    val tabs: StateFlow<List<AppTab>> = _tabs.asStateFlow()

    init {
        viewModelScope.launch {
            val festivals = try {
                festivalsRepository.currentFestivals()
            } catch (_: FestivalsRepositoryError) {
                emptyList()
            }
            if (festivals.isNotEmpty()) _tabs.value = AppTab.entries
        }
    }
}
