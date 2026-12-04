package nz.wellingtonevents.app.testing

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.test.TestScope
import nz.wellingtonevents.app.network.PreferencesStore
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** 03/12/2026 13:00 in Wellington. */
val FixedClock: Clock = Clock.fixed(Instant.parse("2026-12-03T00:00:00Z"), ZoneId.of("Pacific/Auckland"))

/** A real DataStore in [folder], the test counterpart of a fresh `UserDefaults` suite. */
fun TestScope.testStore(folder: TemporaryFolder): PreferencesStore = PreferencesStore(
    PreferenceDataStoreFactory.create(
        scope = backgroundScope,
        produceFile = { File(folder.root, "test.preferences_pb") },
    ),
)

/** Returns the exception [block] throws, or null. Unlike `runCatching`, cancellation is returned, not hidden. */
suspend fun runCatchingSuspend(block: suspend () -> Unit): Throwable? = try {
    block()
    null
} catch (e: Throwable) {
    e
}
