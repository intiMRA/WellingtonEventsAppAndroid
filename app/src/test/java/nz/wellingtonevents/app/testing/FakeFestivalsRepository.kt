package nz.wellingtonevents.app.testing

import nz.wellingtonevents.app.festivals.Festival
import nz.wellingtonevents.app.festivals.FestivalDetails
import nz.wellingtonevents.app.festivals.FestivalsRepository
import nz.wellingtonevents.app.festivals.FestivalsRepositoryError
import java.io.IOException

/** An in-memory [FestivalsRepository]; with [fetchFails] every call fails as the network would. */
class FakeFestivalsRepository(
    var festivals: List<Festival> = emptyList(),
    var details: List<FestivalDetails> = emptyList(),
) : FestivalsRepository {
    var fetchFails = false

    override suspend fun currentFestivals(): List<Festival> = fetching { festivals }

    override suspend fun festivalDetails(): List<FestivalDetails> = fetching { details }

    private fun <T> fetching(result: () -> T): T {
        if (fetchFails) throw FestivalsRepositoryError.FailedToFetchResponse(IOException("offline"))
        return result()
    }
}
