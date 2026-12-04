package nz.wellingtonevents.app.network

import kotlinx.serialization.Serializable

/** A user's suggestion that an event's categories are wrong. */
@Serializable
data class CategoryReport(
    val eventId: String,
    val eventName: String,
    val eventURL: String,
    val currentCategories: List<String>,
    val suggestedCategories: List<String>,
    val note: String,
)

@Serializable
data class CategoryReportRequest(val token: String, val report: CategoryReport)

@Serializable
data class CategoryReportResponse(val ok: Boolean)

sealed class CategoryReportError(message: String) : Exception(message) {
    /** The Apps Script answered `{ok: false}`. */
    class Failed : CategoryReportError("The report endpoint rejected the report")

    /** `categoryReportUrl` / `categoryReportToken` are missing from local.properties. */
    class NotConfigured : CategoryReportError("Category reporting is not configured")
}

fun interface CategoryReporter {
    suspend fun report(category: CategoryReport)
}

/** Posts `{token, report}` to the Google Apps Script web app. */
class AppsScriptCategoryReporter(
    private val api: WellingtonEventsApi,
    private val url: String,
    private val token: String,
) : CategoryReporter {
    override suspend fun report(category: CategoryReport) {
        if (url.isBlank() || token.isBlank()) throw CategoryReportError.NotConfigured()
        val response = api.report(url, CategoryReportRequest(token = token, report = category))
        if (!response.ok) throw CategoryReportError.Failed()
    }
}
