package nz.wellingtonevents.app.network

import nz.wellingtonevents.app.burger.BurgerResponse
import nz.wellingtonevents.app.festivals.FestivalDetails
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Url

/** The scraper's JSON files on GitHub, plus the category-report endpoint. Same paths as iOS `UrlBuilder`. */
interface WellingtonEventsApi {
    @GET("events.json")
    suspend fun events(): EventsResponseDto

    /** A festival's own event list, at the `url` from its [FestivalDetails]. */
    @GET
    suspend fun events(@Url url: String): EventsResponseDto

    @GET("burgers.json")
    suspend fun burgers(): BurgerResponse

    @GET("currentFestivals.json")
    suspend fun currentFestivals(): List<String>

    @GET("currentFestivalDetails.json")
    suspend fun currentFestivalDetails(): List<FestivalDetails>

    @POST
    suspend fun report(@Url url: String, @Body request: CategoryReportRequest): CategoryReportResponse

    companion object {
        const val BASE_URL = "https://raw.githubusercontent.com/intiMRA/Wellington-Events-Scrapper/refs/heads/main/"
    }
}

fun interface EventsRemoteSource {
    suspend fun fetchEvents(): EventsResponseDto
}

/** The main feed (`events.json`), or a festival's feed when [url] is given. */
class ApiEventsRemoteSource(
    private val api: WellingtonEventsApi,
    private val url: String? = null,
) : EventsRemoteSource {
    override suspend fun fetchEvents(): EventsResponseDto = if (url == null) api.events() else api.events(url)
}
