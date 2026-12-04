package nz.wellingtonevents.app.report

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import nz.wellingtonevents.app.network.CategoryReport
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.network.EventsRepository

data class ReportCategoryUiState(
    val selectedCategories: Set<String> = emptySet(),
    val note: String = "",
    val isSending: Boolean = false,
    /** The send failed: the screen shows the error dialog until [ReportCategoryViewModel.dismissError]. */
    val isErrorShown: Boolean = false,
    /** The report was sent: the screen closes the sheet. */
    val isSent: Boolean = false,
) {
    val trimmedNote: String get() = note.trim()

    val canSubmit: Boolean get() = selectedCategories.isNotEmpty() || trimmedNote.isNotEmpty()

    fun isSelected(category: String): Boolean = category in selectedCategories
}

/** Port of iOS `ReportCategoryViewModel`: suggests other categories for [event] from [eventTypes]. */
class ReportCategoryViewModel(
    val event: EventInfo,
    val eventTypes: List<String>,
    private val repository: EventsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ReportCategoryUiState())
    val uiState: StateFlow<ReportCategoryUiState> = _uiState.asStateFlow()

    val report: CategoryReport
        get() {
            val state = _uiState.value
            return CategoryReport(
                eventId = event.id,
                eventName = event.name,
                eventURL = event.url,
                currentCategories = event.labels,
                suggestedCategories = state.selectedCategories.sorted(),
                note = state.trimmedNote,
            )
        }

    fun toggle(category: String) {
        _uiState.update {
            val selected = if (it.isSelected(category)) it.selectedCategories - category else it.selectedCategories + category
            it.copy(selectedCategories = selected)
        }
    }

    fun onNoteChanged(note: String) {
        _uiState.update { it.copy(note = note) }
    }

    fun submit() {
        val state = _uiState.value
        if (!state.canSubmit || state.isSending) return
        val report = report
        _uiState.update { it.copy(isSending = true) }
        viewModelScope.launch {
            try {
                repository.report(report)
                _uiState.update { it.copy(isSending = false, isSent = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(isSending = false, isErrorShown = true) }
            }
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(isErrorShown = false) }
    }
}
