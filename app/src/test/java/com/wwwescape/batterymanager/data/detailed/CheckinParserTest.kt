package com.wwwescape.batterymanager.data.detailed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckinParserTest {

    private val lines = """
        9,0,i,vers,36,200,BUILD,BUILD
        9,0,i,uid,10123,com.example.maps
        9,h,123:TIME:1700000000000
        9,0,l,bt,0,36000000,30000000,36000000,30000000,1700000000000,28800000,0,4500,4100000,4150000,4200000,0
        9,0,l,dc,40,42,30,11,1890,0,0
        9,0,l,pws,4500,1850,1800,1900
        9,0,l,pwi,scrn,700,0,0,0
        9,0,l,pwi,cell,300,0,0,0
        9,0,l,pwi,wifi,0,0,0,0
        9,0,l,sgt,600000,1200000,600000,600000,3000000
        9,10123,l,pwi,uid,450,0,0,0
        9,10123,l,awl,5000000,3600000
        9,10123,l,wl,LocationLock,0,f,0,0,0,0,60000,p,3,0,0,60000,40000,bp,2,0,0,40000,0,w,0,0,0,0
        9,10123,l,sr,-10000,7200000,4,3600000,7200000,1800000
        9,10123,l,wua,*walarm*:one,12
        9,10123,l,wua,*walarm*:two,30
        9,10123,l,cpu,60000,20000,0
        9,10123,l,new-line-of-a-later-android,1,2,3
        garbage
    """.trimIndent().lineSequence()

    @Test
    fun `reads the totals`() {
        val s = CheckinParser.parse(lines)
        assertNotNull(s)
        assertEquals(1_700_000_000_000, s!!.startedAt)
        assertEquals(36_000_000L, s.onBatteryMillis)
        assertEquals(28_800_000L, s.screenOffMillis)
        assertEquals(4500.0, s.capacityMah, 0.0)
        assertEquals(1890.0, s.drainedMah, 0.0)
        assertEquals(30.0, s.screenOnPct, 0.0)
        assertEquals(11.0, s.screenOffPct, 0.0)
        assertEquals(mapOf("scrn" to 700.0, "cell" to 300.0), s.components)
        assertEquals(0.3, s.poorSignalShare!!, 0.001)
    }

    @Test
    fun `reads one app`() {
        val app = CheckinParser.parse(lines)!!.uids.single { it.uid == 10123 }
        assertEquals(listOf("com.example.maps"), app.packages)
        assertEquals(450.0, app.mah, 0.0)
        assertEquals(3_600_000L, app.backgroundWakeMillis)
        assertEquals("LocationLock", app.topWakeLock)
        assertEquals(42, app.wakeups)
        assertEquals(80_000L, app.cpuMillis)
        assertEquals(1_800_000L, app.gpsBackgroundMillis)
    }

    @Test
    fun `right after charging there is a report, but not enough of one`() {
        // As a Pixel 8 gives it two minutes after the figures were reset.
        val s = CheckinParser.parse(
            sequenceOf(
                "9,0,l,bt,0,51280,51280,124477,124477,1797149675478,0,0,3898,3908000,3908000,0",
                "9,0,l,dc,0,0,0,0,8,0,0,0,0,0",
                "9,0,l,pws,3898,0,0,0",
                "9,1000,l,pwi,uid,1.07,1,0,0",
            ),
        )
        assertNotNull(s)
        assertEquals(3908.0, s!!.learnedMah!!, 0.001)
        assertFalse(s.enough)
        assertTrue(CheckinParser.parse(lines)!!.enough)
    }

    @Test
    fun `anything else is not a report`() {
        assertNull(CheckinParser.parse(sequenceOf("Permission Denial: can't dump BatteryStats", "")))
        assertNull(CheckinParser.parse(emptySequence()))
    }
}
