package com.wwwescape.batterymanager.data.history

import com.wwwescape.batterymanager.data.usage.Span
import com.wwwescape.batterymanager.data.usage.Timeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE

class DrainTest {

    private fun sample(at: Long, level: Int, on: Long = 0, charging: Boolean = false, charge: Long? = null) =
        Sample(at, level, charge, charging, 30f, on)

    @Test
    fun `a sample survives being stored`() {
        val full = Sample(1_700_000_000_000, 57, 2_345_678, true, 31.5f, 12_000)
        assertEquals(full, Sample.decode(full.encode()))
        val sparse = full.copy(chargeUah = null, screenOnMillis = -1)
        assertEquals(sparse, Sample.decode(sparse.encode()))
        assertNull(Sample.decode("17000000"))
        assertNull(Sample.decode("1,200,,0,30.0,0"))
    }

    @Test
    fun `charging, rises, long gaps and unknown screen time are left out`() {
        val samples = listOf(
            sample(0, 80),
            sample(HOUR, 78),
            sample(2 * HOUR, 85),
            sample(3 * HOUR, 84, charging = true),
            sample(4 * HOUR, 83),
            sample(14 * HOUR, 60),
            sample(15 * HOUR, 59, on = -1),
        )
        assertEquals(listOf(0L), Drain.intervals(samples).map { it.start })
    }

    @Test
    fun `the fuel gauge refines whole percents`() {
        val samples = listOf(
            sample(0, 100, charge = 4_000_000),
            sample(HOUR, 99, charge = 3_940_000),
            sample(2 * HOUR, 97, charge = 3_880_000),
        )
        assertEquals(listOf(1.5, 1.5), Drain.intervals(samples).map { it.pct }.map { Math.round(it * 10) / 10.0 })
    }

    @Test
    fun `rates are recovered from mixed use`() {
        fun interval(i: Int, on: Long, off: Long) =
            DrainInterval(i * HOUR, (i + 1) * HOUR, 12.0 * on / HOUR + 1.0 * off / HOUR, on, off)
        val r = Drain.rates(listOf(interval(0, HOUR, 0), interval(1, 0, HOUR), interval(2, HOUR / 2, HOUR / 2), interval(3, 0, HOUR)))
        assertEquals(12.0, r.onPerHour, 0.01)
        assertEquals(1.0, r.offPerHour, 0.01)
    }

    @Test
    fun `screen-on loss is shared by time in front and never exceeds what was lost`() {
        val interval = DrainInterval(0, HOUR, 10.0, HOUR, 0)
        val timeline = Timeline(
            0, HOUR, listOf(Span(0, HOUR)),
            mapOf("a" to listOf(Span(0, 45 * MINUTE)), "b" to listOf(Span(45 * MINUTE, HOUR))),
            emptyMap(),
        )
        val s = Drain.summarize(listOf(interval), timeline, DrainRates(10.0, 1.0))
        assertEquals(7.5, s.perApp.getValue("a"), 0.001)
        assertEquals(2.5, s.perApp.getValue("b"), 0.001)

        val split = timeline.copy(foreground = mapOf("a" to listOf(Span(0, HOUR)), "b" to listOf(Span(0, HOUR))))
        assertEquals(10.0, Drain.summarize(listOf(interval), split, DrainRates(10.0, 1.0)).perApp.values.sum(), 0.001)
    }

    @Test
    fun `a change is judged only with enough on both sides`() {
        fun idle(from: Int, hours: Int, start: Int, perHour: Int) = (0 until hours).map { sample((from + it) * HOUR, start - it * perHour) }
        val change = 10 * HOUR
        val samples = idle(0, 11, 100, 4) + idle(11, 10, 59, 1)
        val c = HelpCheck.compare(samples, change, screenOff = true)
        assertNotNull(c)
        assertEquals(4.0, c!!.before, 0.01)
        assertEquals(1.0, c.after, 0.01)
        assertTrue(c.changePct < -70)
        assertNull(HelpCheck.compare(samples.take(14), change, screenOff = true))
    }

    @Test
    fun `only a fast fall while idle is worth a warning`() {
        fun interval(i: Int, pct: Double, on: Long = 0) =
            DrainInterval(i * 15 * MINUTE, (i + 1) * 15 * MINUTE, pct, on, 15 * MINUTE - on)
        assertNotNull(DrainAlert.unexpectedFall((0..3).map { interval(it, 2.0) }))
        assertNull(DrainAlert.unexpectedFall((0..3).map { interval(it, 0.3) }))
        assertNull(DrainAlert.unexpectedFall(listOf(interval(0, 5.0))))
        // In use a moment ago: the quiet stretch starts again.
        assertNull(DrainAlert.unexpectedFall((0..3).map { interval(it, 2.0) } + interval(4, 3.0, on = 10 * MINUTE)))
    }
}
