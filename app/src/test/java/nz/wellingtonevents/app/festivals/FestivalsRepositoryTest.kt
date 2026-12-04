package nz.wellingtonevents.app.festivals

import kotlinx.coroutines.test.runTest
import nz.wellingtonevents.app.testing.FakeWellingtonEventsApi
import nz.wellingtonevents.app.testing.runCatchingSuspend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class FestivalsRepositoryTest {
    @Test
    fun currentFestivalsMapsKnownNamesAndDropsUnknownOnes() = runTest {
        val api = FakeWellingtonEventsApi(currentFestivals = { listOf("BurgerWellington", "SomethingNew", "WellingtonFringe") })

        val festivals = DefaultFestivalsRepository(api).currentFestivals()

        assertEquals(listOf(Festival.BurgerWellington, Festival.Fringe), festivals)
    }

    @Test
    fun fetchFailuresAreWrappedInADomainError() = runTest {
        val api = FakeWellingtonEventsApi(currentFestivalDetails = { throw IOException("offline") })

        val error = runCatchingSuspend { DefaultFestivalsRepository(api).festivalDetails() }

        assertTrue(error is FestivalsRepositoryError.FailedToFetchResponse)
        assertTrue(error?.cause is IOException)
    }

    @Test
    fun storageIdIsIdThenName() {
        assertEquals("7Roxy", FestivalDetails(id = "7", name = "Roxy", url = "u", icon = "movie").storageId)
    }
}
