package nz.wellingtonevents.app.burger

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import nz.wellingtonevents.app.network.AppJson
import nz.wellingtonevents.app.network.PreferencesStore
import nz.wellingtonevents.app.utils.cacheDayString
import nz.wellingtonevents.app.utils.isCacheDayToday
import java.io.IOException
import java.time.Clock
import kotlin.coroutines.cancellation.CancellationException

/** Burger Wellington burgers and favourites. */
interface BurgerRepository {
    /** Today's cached burgers if there are any, else the network list; no stale-cache fallback. */
    suspend fun fetchBurgers(): BurgerResponse

    suspend fun getFavoriteBurgers(): List<BurgerModel>

    suspend fun addFavoriteBurger(burger: BurgerModel)

    suspend fun removeFavoriteBurger(burger: BurgerModel)
}

fun interface BurgerRemoteSource {
    suspend fun fetchBurgers(): BurgerResponse
}

sealed class BurgerRepositoryError(message: String, cause: Throwable) : Exception(message, cause) {
    /** The network or the feed's decoding failed. */
    class FailedToFetchResponse(cause: Throwable) : BurgerRepositoryError("Couldn't fetch burgers", cause)

    /** The device storage failed while reading or writing the cached burgers. */
    class Storage(cause: Throwable) : BurgerRepositoryError("Couldn't access stored burgers", cause)
}

/**
 * Port of iOS `BurgerRepository`. Unlike the events repository it has no stale-cache fallback:
 * fetch failures reach the caller as [BurgerRepositoryError.FailedToFetchResponse], as on iOS, and
 * storage failures as [BurgerRepositoryError.Storage].
 */
class DefaultBurgerRepository(
    private val remote: BurgerRemoteSource,
    private val store: PreferencesStore,
    private val clock: Clock,
    private val json: Json = AppJson,
) : BurgerRepository {
    private val burgerListSerializer = ListSerializer(BurgerModel.serializer())

    override suspend fun fetchBurgers(): BurgerResponse = try {
        fetchCachingBurgers()
    } catch (e: IOException) {
        throw BurgerRepositoryError.Storage(e)
    }

    private suspend fun fetchCachingBurgers(): BurgerResponse {
        if (isCacheDayToday(store.getString(CACHE_DATE_KEY), clock)) cachedResponse()?.let { return it }
        val response = try {
            remote.fetchBurgers()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw BurgerRepositoryError.FailedToFetchResponse(e)
        }
        store.putStrings(
            RESPONSE_KEY to json.encodeToString(BurgerResponse.serializer(), response),
            CACHE_DATE_KEY to cacheDayString(clock),
        )
        return response
    }

    /** Unreadable favourites read as none, as on iOS. */
    override suspend fun getFavoriteBurgers(): List<BurgerModel> =
        store.getString(FAVOURITES_KEY)?.let(::decodeFavourites).orEmpty()

    override suspend fun addFavoriteBurger(burger: BurgerModel) {
        store.update(FAVOURITES_KEY) { stored ->
            json.encodeToString(burgerListSerializer, stored?.let(::decodeFavourites).orEmpty() + burger)
        }
    }

    override suspend fun removeFavoriteBurger(burger: BurgerModel) {
        store.update(FAVOURITES_KEY) { stored ->
            val remaining = stored?.let(::decodeFavourites).orEmpty().filterNot { it.id == burger.id }
            json.encodeToString(burgerListSerializer, remaining)
        }
    }

    /** The cached list, or null when it can't be read (a fresh fetch replaces it). */
    private suspend fun cachedResponse(): BurgerResponse? {
        val cached = store.getString(RESPONSE_KEY) ?: return null
        return try {
            json.decodeFromString(BurgerResponse.serializer(), cached)
        } catch (_: IllegalArgumentException) { // SerializationException is one
            null
        }
    }

    private fun decodeFavourites(stored: String): List<BurgerModel>? = try {
        json.decodeFromString(burgerListSerializer, stored)
    } catch (_: IllegalArgumentException) { // SerializationException is one
        null
    }

    private companion object {
        const val FAVOURITES_KEY = "favoriteBurgers"
        const val RESPONSE_KEY = "burgersResponseCache"
        const val CACHE_DATE_KEY = "burgersCacheDate"
    }
}
