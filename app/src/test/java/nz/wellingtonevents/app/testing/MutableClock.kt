package nz.wellingtonevents.app.testing

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** A clock a test can move forward; it starts at [FixedClock]'s time and zone. */
class MutableClock(private var now: Instant = FixedClock.instant(), private val zone: ZoneId = FixedClock.zone) : Clock() {
    fun advanceBy(duration: Duration) {
        now += duration
    }

    override fun instant(): Instant = now

    override fun getZone(): ZoneId = zone

    override fun withZone(zone: ZoneId): Clock = MutableClock(now, zone)
}
