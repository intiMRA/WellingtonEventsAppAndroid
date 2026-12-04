package nz.wellingtonevents.app.network

import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.testing.FakeWellingtonEventsApi
import nz.wellingtonevents.app.testing.runCatchingSuspend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppsScriptCategoryReporterTest {
    private fun api(ok: Boolean) = FakeWellingtonEventsApi(reportResponse = { CategoryReportResponse(ok = ok) })

    private val report = CategoryReport(
        eventId = "abc",
        eventName = "Jazz Night",
        eventURL = "https://example.com/abc",
        currentCategories = listOf("Music"),
        suggestedCategories = listOf("Food", "Theatre"),
        note = "Wrong genre",
    )

    @Test
    fun postsTokenAndReport() = runTest {
        val api = api(ok = true)

        AppsScriptCategoryReporter(api, url = "https://script.example/exec", token = "secret").report(report)

        assertEquals("https://script.example/exec" to CategoryReportRequest("secret", report), api.sentReport)
    }

    @Test
    fun okFalseIsAnError() = runTest {
        val error = runCatchingSuspend {
            AppsScriptCategoryReporter(api(ok = false), url = "https://script.example/exec", token = "t").report(report)
        }
        assertTrue(error is CategoryReportError.Failed)
    }

    @Test
    fun missingSecretsAreAnErrorAndSendNothing() = runTest {
        val api = api(ok = true)

        val error = runCatchingSuspend { AppsScriptCategoryReporter(api, url = "", token = "").report(report) }

        assertTrue(error is CategoryReportError.NotConfigured)
        assertNull(api.sentReport)
    }

    @Test
    fun reportEncodesWithIosKeys() {
        val json = AppJson.encodeToString(CategoryReportRequest.serializer(), CategoryReportRequest("t", report))
        assertTrue(json.contains("\"eventURL\":\"https://example.com/abc\""))
        assertTrue(json.contains("\"suggestedCategories\":[\"Food\",\"Theatre\"]"))
    }
}
