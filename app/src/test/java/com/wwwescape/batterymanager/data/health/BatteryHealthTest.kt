package com.wwwescape.batterymanager.data.health

import com.wwwescape.batterymanager.data.history.BatteryNow
import com.wwwescape.batterymanager.data.history.Sample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryHealthTest {

    private val quarter = 15L * 60 * 1000
    private val now = 1_700_000_000_000

    /** Readings every 15 minutes up to [now], on a battery that holds [fullMah]. */
    private fun samples(count: Int, fullMah: Int = 3600, level: (Int) -> Int = { 60 }, charging: Boolean = false, temperature: Float = 30f) =
        (0 until count).map { i ->
            val l = level(i)
            Sample(now - (count - i) * quarter, l, fullMah * 10L * l, charging, temperature, 0)
        }

    private fun assemble(samples: List<Sample>, design: Double? = 4000.0, stated: Int? = null, learned: Double? = null) =
        HealthReader.assemble(BatteryNow(), samples, design, stated, learned, now)

    @Test
    fun `measured capacity against the capacity when new`() {
        val h = assemble(samples(60))
        assertEquals(90, h.capacityPct)
        assertEquals(3600, h.fullMah)
        assertEquals(CapacitySource.MEASURED, h.source)
        assertEquals(HealthReport.Grade.GOOD, h.grade)
    }

    @Test
    fun `better sources win`() {
        assertEquals(CapacitySource.LEARNED, assemble(samples(60), learned = 3000.0).source)
        val stated = assemble(samples(60), stated = 70, learned = 3000.0)
        assertEquals(CapacitySource.ANDROID, stated.source)
        assertEquals(2800, stated.fullMah)
        assertEquals(HealthReport.Grade.REPLACE, stated.grade)
    }

    @Test
    fun `nothing is claimed without enough to go on`() {
        assertEquals(HealthReport.Grade.UNKNOWN, assemble(samples(10)).grade)
        assertNull(assemble(samples(60), design = null).capacityPct)
        // A gauge that counts in another unit.
        assertNull(assemble(samples(60, fullMah = 36)).capacityPct)
    }

    @Test
    fun `habits need two days and then name what is wrong`() {
        assertFalse(ChargingHabits.of(samples(20, temperature = 45f), now)!!.tooHot)
        val bad = ChargingHabits.of(samples(300, level = { 100 }, charging = true, temperature = 42f), now)!!
        assertTrue(bad.tooHot)
        assertTrue(bad.tooFull)
        assertFalse(bad.tooEmpty)
        val empty = ChargingHabits.of(samples(300, level = { if (it % 50 < 5) 8 else 50 }), now)!!
        assertTrue(empty.tooEmpty)
        assertFalse(empty.tooHot)
    }
}
