package nz.wellingtonevents.app.report

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.network.EventInfo
import nz.wellingtonevents.app.testing.FakeEventsRepository
import nz.wellingtonevents.app.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Port of iOS `ReportCategoryViewModelTests`, plus the send in flight. */
class ReportCategoryViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val repository = FakeEventsRepository()

    private fun makeEvent(
        id: String = "event-1",
        name: String = "Jazz Night",
        url: String = "https://example.com/jazz",
        labels: List<String> = listOf("Music"),
    ) = EventInfo(
        id = id,
        name = name,
        description = "A description",
        imageUrl = null,
        venue = "Test Venue, Wellington",
        dates = emptyList(),
        displayDate = "Fri 10 Aug",
        url = url,
        source = "Eventfinda",
        labels = labels,
        location = null,
    )

    private fun makeViewModel(
        event: EventInfo = makeEvent(),
        eventTypes: List<String> = listOf("Music", "Theatre", "Food"),
    ) = ReportCategoryViewModel(event = event, eventTypes = eventTypes, repository = repository)

    private val ReportCategoryViewModel.state get() = uiState.value

    @Test
    fun toggleAddsAndRemovesCategory() {
        val viewModel = makeViewModel()

        viewModel.toggle("Theatre")
        assertTrue(viewModel.state.isSelected("Theatre"))

        viewModel.toggle("Theatre")
        assertFalse(viewModel.state.isSelected("Theatre"))
    }

    @Test
    fun canSubmitRequiresCategoryOrNote() {
        val viewModel = makeViewModel()
        assertFalse(viewModel.state.canSubmit)

        viewModel.onNoteChanged("   \n  ")
        assertFalse(viewModel.state.canSubmit)

        viewModel.onNoteChanged("Actually it's theatre")
        assertTrue(viewModel.state.canSubmit)

        viewModel.onNoteChanged("")
        viewModel.toggle("Theatre")
        assertTrue(viewModel.state.canSubmit)
    }

    @Test
    fun reportCapturesEventAndSelection() {
        val event = makeEvent(id = "abc", name = "Jazz Night", url = "https://example.com/jazz", labels = listOf("Music"))
        val viewModel = makeViewModel(event = event)
        viewModel.toggle("Theatre")
        viewModel.toggle("Food")
        viewModel.onNoteChanged("  Wrong genre  ")

        val report = viewModel.report
        assertEquals("abc", report.eventId)
        assertEquals("Jazz Night", report.eventName)
        assertEquals("https://example.com/jazz", report.eventURL)
        assertEquals(listOf("Music"), report.currentCategories)
        assertEquals(listOf("Food", "Theatre"), report.suggestedCategories)
        assertEquals("Wrong genre", report.note)
    }

    @Test
    fun submitSendsReportThenDismisses() = runTest(main.testDispatcher) {
        val viewModel = makeViewModel()
        viewModel.toggle("Theatre")

        viewModel.submit()
        advanceUntilIdle()

        assertTrue(viewModel.state.isSent)
        assertFalse(viewModel.state.isErrorShown)
        assertFalse(viewModel.state.isSending)
        assertEquals(listOf("Theatre"), repository.reports.single().suggestedCategories)
    }

    @Test
    fun submitDoesNothingWhenNothingSelected() = runTest(main.testDispatcher) {
        val viewModel = makeViewModel()

        viewModel.submit()
        advanceUntilIdle()

        assertFalse(viewModel.state.isSent)
        assertFalse(viewModel.state.isErrorShown)
        assertTrue(repository.reports.isEmpty())
    }

    @Test
    fun submitShowsErrorWhenSendFails() = runTest(main.testDispatcher) {
        repository.reportFails = true
        val viewModel = makeViewModel()
        viewModel.onNoteChanged("Wrong category")

        viewModel.submit()
        advanceUntilIdle()

        assertFalse(viewModel.state.isSent)
        assertTrue(viewModel.state.isErrorShown)
        assertFalse(viewModel.state.isSending)
    }

    @Test
    fun dismissingTheErrorKeepsTheFormForAnotherTry() = runTest(main.testDispatcher) {
        repository.reportFails = true
        val viewModel = makeViewModel()
        viewModel.toggle("Theatre")
        viewModel.submit()
        advanceUntilIdle()

        viewModel.dismissError()

        assertFalse(viewModel.state.isErrorShown)
        assertEquals(setOf("Theatre"), viewModel.state.selectedCategories)
        assertTrue(viewModel.state.canSubmit)
    }

    @Test
    fun submitIsIgnoredWhileSending() = runTest(main.testDispatcher) {
        val gate = CompletableDeferred<Unit>()
        repository.reportGate = gate
        val viewModel = makeViewModel()
        viewModel.toggle("Theatre")

        viewModel.submit()
        runCurrent()
        assertTrue(viewModel.state.isSending)
        viewModel.submit()
        runCurrent()

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, repository.reports.size)
        assertTrue(viewModel.state.isSent)
        assertFalse(viewModel.state.isSending)
    }
}
