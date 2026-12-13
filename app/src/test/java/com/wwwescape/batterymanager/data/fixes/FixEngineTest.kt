package com.wwwescape.batterymanager.data.fixes

import com.wwwescape.batterymanager.data.detailed.UidStats
import com.wwwescape.batterymanager.data.report.AppReport
import com.wwwescape.batterymanager.data.report.DeviceState
import com.wwwescape.batterymanager.data.report.Range
import com.wwwescape.batterymanager.data.report.RangeReport
import com.wwwescape.batterymanager.data.usage.DataUse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FixEngineTest {

    private val day = 24L * 60 * 60 * 1000
    private val hour = 60L * 60 * 1000
    private val now = 100 * day
    private val mb = 1_048_576L
    private val profile = Profile(capacityMah = 4000.0, perHour = 5.0, onPerHour = 12.0, offPerHour = 1.5)

    private fun app(pkg: String = "a", lastUsed: Long? = now - hour) =
        AppReport(pkg, pkg, 10_001, system = false, launchable = true, lastUsed = lastUsed)

    private fun report(vararg apps: AppReport) = RangeReport(Range.THREE_DAYS, now - 3 * day, now, apps.toList(), null, null, null)
    private fun kinds(app: AppReport) = FixEngine.forApp(app, 3.0, now, profile).map { it.kind }

    @Test
    fun `an app that does nothing gets no advice`() {
        assertEquals(emptyList<FixKind>(), kinds(app()))
        // Unused, but idle as well: nothing to gain.
        assertEquals(emptyList<FixKind>(), kinds(app(lastUsed = now - 40 * day)))
    }

    @Test
    fun `an unused busy app should go`() {
        val busy = app(lastUsed = now - 40 * day).copy(data = DataUse(mobile = 300 * mb, mobileBackground = 300 * mb))
        val fixes = FixEngine.forApp(busy, 3.0, now, profile)
        assertEquals(setOf(FixKind.UNUSED, FixKind.BACKGROUND_DATA), fixes.map { it.kind }.toSet())
        assertEquals(40.0, fixes.first { it.kind == FixKind.UNUSED }.value, 0.001)
    }

    @Test
    fun `permissions of system apps are left alone`() {
        val a = app().copy(locationAlways = true, unrestricted = true)
        assertEquals(setOf(FixKind.LOCATION_ALWAYS, FixKind.UNRESTRICTED), kinds(a).toSet())
        assertEquals(emptyList<FixKind>(), kinds(a.copy(system = true)))
        assertEquals(emptyList<FixKind>(), kinds(a.copy(launchable = false)))
    }

    @Test
    fun `savings never exceed what Android says the app used`() {
        val a = app().copy(
            detail = UidStats(10_001, mah = 40.0, backgroundWakeMillis = 20 * hour, gpsBackgroundMillis = 20 * hour),
            detailDays = 1.0,
        )
        assertEquals(40.0, Savings.background(a, 3.0).total, 0.001)
    }

    @Test
    fun `the total is capped by what idle time costs`() {
        val heavy = (1..20).map { Fix(FixKind.KEEPS_AWAKE, "a$it", "a$it", Saving(10.0, true)) }
        val total = Savings.total(heavy, profile)
        assertEquals((1.5 - 0.4) * profile.offHoursPerDay, total, 0.001)
        assertTrue(total < 200.0)
        // Using an app less is a choice, so it isn't promised.
        assertEquals(0.0, Savings.total(listOf(Fix(FixKind.HEAVY_USE, "a", "a", Saving(10.0, true))), profile), 0.0)
    }

    @Test
    fun `extra time follows from the lower drain`() {
        // 5% an hour is 20 h; 24% a day less is 4% an hour, 25 h.
        assertEquals(5 * hour, Savings.extraMillis(24.0, profile))
        assertNull(Savings.extraMillis(24.0, profile.copy(perHour = null)))
    }

    @Test
    fun `needed apps and hidden advice stay out of the list`() {
        val a = app().copy(locationAlways = true, unrestricted = true)
        val all = FixEngine.rank(report(a), DeviceState(), profile, emptySet(), emptySet())
        assertEquals(1, all.size)
        assertEquals(1, all.single().more)
        assertEquals(0, FixEngine.rank(report(a), DeviceState(), profile, setOf("a"), emptySet()).size)
        val hidden = setOf(Fix.key(FixKind.LOCATION_ALWAYS, "a"))
        assertEquals(FixKind.UNRESTRICTED, FixEngine.rank(report(a), DeviceState(), profile, emptySet(), hidden).single().kind)
    }

    @Test
    fun `phone settings are only raised when they are known and off the mark`() {
        assertEquals(0, FixEngine.forDevice(DeviceState(), report(), profile).size)
        val state = DeviceState(screenTimeoutMillis = 600_000, manualBrightness = 0.9f, alwaysOnDisplay = true, adaptiveBattery = false)
        assertEquals(
            setOf(FixKind.SCREEN_TIMEOUT, FixKind.BRIGHTNESS, FixKind.ALWAYS_ON_DISPLAY, FixKind.ADAPTIVE_BATTERY_OFF),
            FixEngine.forDevice(state, report(), profile).map { it.kind }.toSet(),
        )
    }

    @Test
    fun `keys can be read back`() {
        assertEquals(FixKind.UNUSED to "com.a", Fix.parseKey(Fix.key(FixKind.UNUSED, "com.a")))
        assertEquals(FixKind.BRIGHTNESS to null, Fix.parseKey(Fix.key(FixKind.BRIGHTNESS, null)))
        assertNull(Fix.parseKey("GONE:com.a"))
    }
}
