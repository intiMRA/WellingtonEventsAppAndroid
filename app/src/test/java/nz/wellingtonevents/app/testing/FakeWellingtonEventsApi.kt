package nz.wellingtonevents.app.testing

import nz.wellingtonevents.app.burger.BurgerResponse
import nz.wellingtonevents.app.festivals.FestivalDetails
import nz.wellingtonevents.app.network.CategoryReportRequest
import nz.wellingtonevents.app.network.CategoryReportResponse
import nz.wellingtonevents.app.network.EventsResponseDto
import nz.wellingtonevents.app.network.WellingtonEventsApi

/** A [WellingtonEventsApi] whose calls answer with the given lambdas; unset calls fail the test. */
class FakeWellingtonEventsApi(
    private val currentFestivals: suspend () -> List<String> = { error("unexpected call") },
    private val currentFestivalDetails: suspend () -> List<FestivalDetails> = { error("unexpected call") },
    private val reportResponse: suspend () -> CategoryReportResponse = { error("unexpected call") },
) : WellingtonEventsApi {
    var sentReport: Pair<String, CategoryReportRequest>? = null
        private set

    override suspend fun report(url: String, request: CategoryReportRequest): CategoryReportResponse {
        sentReport = url to request
        return reportResponse()
    }

    override suspend fun currentFestivals(): List<String> = currentFestivals.invoke()
    override suspend fun currentFestivalDetails(): List<FestivalDetails> = currentFestivalDetails.invoke()
    override suspend fun events(): EventsResponseDto = error("unexpected call")
    override suspend fun events(url: String): EventsResponseDto = error("unexpected call")
    override suspend fun burgers(): BurgerResponse = error("unexpected call")
}
