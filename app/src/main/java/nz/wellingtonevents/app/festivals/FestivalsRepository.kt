package nz.wellingtonevents.app.festivals

import kotlinx.serialization.Serializable
import nz.wellingtonevents.app.network.WellingtonEventsApi
import kotlin.coroutines.cancellation.CancellationException

/** A festival on the Festivals tab; its events are at [url]. */
@Serializable
data class FestivalDetails(
    val id: String,
    val name: String,
    val url: String,
    val icon: String,
) {
    /** The storage prefix iOS uses for this festival's events (`"$id$name"`). */
    val storageId: String get() = "$id$name"
}

/** iOS `Festivals`, with its raw values from `currentFestivals.json`. */
enum class Festival(val rawValue: String) {
    BurgerWellington("BurgerWellington"),
    Roxy("RoxyFestival"),
    Heritage("HeritageFestival"),
    Fringe("WellingtonFringe"),
    ;

    companion object {
        fun fromRawValue(value: String): Festival? = entries.firstOrNull { it.rawValue == value }
    }
}

/** Which festivals are running, for the Festivals tab. */
interface FestivalsRepository {
    /** The known festivals in `currentFestivals.json`; unknown names are dropped. Empty hides the tab. */
    suspend fun currentFestivals(): List<Festival>

    suspend fun festivalDetails(): List<FestivalDetails>
}

sealed class FestivalsRepositoryError(message: String, cause: Throwable) : Exception(message, cause) {
    /** The network or the feed's decoding failed. */
    class FailedToFetchResponse(cause: Throwable) : FestivalsRepositoryError("Couldn't fetch festivals", cause)
}

class DefaultFestivalsRepository(private val api: WellingtonEventsApi) : FestivalsRepository {
    override suspend fun currentFestivals(): List<Festival> =
        fetching { api.currentFestivals() }.mapNotNull(Festival::fromRawValue)

    override suspend fun festivalDetails(): List<FestivalDetails> = fetching { api.currentFestivalDetails() }

    private suspend fun <T> fetching(request: suspend () -> T): T = try {
        request()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw FestivalsRepositoryError.FailedToFetchResponse(e)
    }
}
