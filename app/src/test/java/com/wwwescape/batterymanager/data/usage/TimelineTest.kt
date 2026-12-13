package com.wwwescape.batterymanager.data.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimelineTest {

    private fun event(at: Long, kind: EventKind, pkg: String = "", component: String = "") = UsageEvent(at, kind, pkg, component)

    @Test
    fun `foreground time is only counted while the screen is on`() {
        val t = Timeline.build(
            listOf(
                event(100, EventKind.SCREEN_ON),
                event(110, EventKind.RESUMED, "a", "Main"),
                event(200, EventKind.SCREEN_OFF),
                event(250, EventKind.PAUSED, "a", "Main"),
            ),
            start = 0, end = 1_000, screenOnNow = false,
        )
        assertEquals(listOf(Span(100, 200)), t.screenOn)
        assertEquals(90L, t.foreground.getValue("a").totalMillis())
    }

    @Test
    fun `states that began before the range are recognised by their ending`() {
        val t = Timeline.build(
            listOf(
                event(50, EventKind.PAUSED, "a", "Main"),
                event(60, EventKind.SERVICE_STOP, "b", "Svc"),
                event(80, EventKind.SCREEN_OFF),
            ),
            start = 0, end = 100, screenOnNow = false,
        )
        assertEquals(80L, t.screenOn.totalMillis())
        assertEquals(50L, t.foreground.getValue("a").totalMillis())
        assertEquals(60L, t.services.getValue("b").totalMillis())
    }

    @Test
    fun `anything still open runs to the end`() {
        val t = Timeline.build(
            listOf(
                event(10, EventKind.SCREEN_ON),
                event(20, EventKind.RESUMED, "a", "Main"),
                event(30, EventKind.SERVICE_START, "b", "Svc"),
            ),
            start = 0, end = 100, screenOnNow = true,
        )
        assertEquals(90L, t.screenOn.totalMillis())
        assertEquals(80L, t.foreground.getValue("a").totalMillis())
        assertEquals(70L, t.services.getValue("b").totalMillis())
    }

    @Test
    fun `a shutdown ends everything`() {
        val t = Timeline.build(
            listOf(
                event(10, EventKind.SCREEN_ON),
                event(10, EventKind.RESUMED, "a", "Main"),
                event(10, EventKind.SERVICE_START, "b", "Svc"),
                event(40, EventKind.SHUTDOWN),
            ),
            start = 0, end = 100, screenOnNow = false,
        )
        assertEquals(30L, t.screenOn.totalMillis())
        assertEquals(30L, t.foreground.getValue("a").totalMillis())
        assertEquals(30L, t.services.getValue("b").totalMillis())
    }

    @Test
    fun `two activities of one app are not counted twice`() {
        val t = Timeline.build(
            listOf(
                event(0, EventKind.SCREEN_ON),
                event(10, EventKind.RESUMED, "a", "One"),
                event(20, EventKind.RESUMED, "a", "Two"),
                event(30, EventKind.PAUSED, "a", "One"),
                event(50, EventKind.PAUSED, "a", "Two"),
            ),
            start = 0, end = 100, screenOnNow = true,
        )
        assertEquals(40L, t.foreground.getValue("a").totalMillis())
    }

    @Test
    fun `spans merge, intersect and clip`() {
        assertEquals(listOf(Span(0, 20), Span(30, 40)), listOf(Span(30, 40), Span(10, 20), Span(0, 10)).merged())
        assertEquals(listOf(Span(5, 10), Span(20, 25)), listOf(Span(0, 10), Span(20, 30)).intersect(listOf(Span(5, 25))))
        assertNull(Span(0, 10).clip(10, 20))
    }
}
