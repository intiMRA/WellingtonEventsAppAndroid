package nz.wellingtonevents.app.network

import kotlinx.serialization.json.Json

/** JSON settings for the feed and the cache: unknown keys are ignored and null optionals are omitted. */
val AppJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}
