package nz.wellingtonevents.app.network

/** Whether a fetch may answer from today's cache (iOS `CachePolicy`). */
enum class CachePolicy {
    UseCacheIfFresh,
    ReloadIgnoringCache,
}
