package com.wwwescape.batterymanager.data.usage

/** A stretch of time, [start] inclusive to [end] exclusive, in epoch milliseconds. */
data class Span(val start: Long, val end: Long) {
    val millis: Long get() = (end - start).coerceAtLeast(0)

    fun clip(from: Long, to: Long): Span? {
        val s = maxOf(start, from)
        val e = minOf(end, to)
        return if (e > s) Span(s, e) else null
    }
}

fun List<Span>.totalMillis(): Long = sumOf { it.millis }

fun List<Span>.clip(from: Long, to: Long): List<Span> = mapNotNull { it.clip(from, to) }

/** Joins overlapping and touching spans, so time is never counted twice. */
fun List<Span>.merged(): List<Span> {
    if (size < 2) return this
    val out = ArrayList<Span>(size)
    for (span in sortedBy { it.start }) {
        val last = out.lastOrNull()
        if (last != null && span.start <= last.end) {
            if (span.end > last.end) out[out.size - 1] = Span(last.start, span.end)
        } else {
            out += span
        }
    }
    return out
}

/** The parts of these spans that also fall inside [other]. Both must be [merged]. */
fun List<Span>.intersect(other: List<Span>): List<Span> {
    val out = ArrayList<Span>()
    var i = 0
    var j = 0
    while (i < size && j < other.size) {
        val s = maxOf(this[i].start, other[j].start)
        val e = minOf(this[i].end, other[j].end)
        if (e > s) out += Span(s, e)
        if (this[i].end < other[j].end) i++ else j++
    }
    return out
}

/** What a usage event means here; [UsageReader] maps Android's event numbers onto these. */
enum class EventKind { RESUMED, PAUSED, STOPPED, SCREEN_ON, SCREEN_OFF, SERVICE_START, SERVICE_STOP, SHUTDOWN }

data class UsageEvent(val at: Long, val kind: EventKind, val pkg: String, val component: String)

/** When the screen was on, which app was in front, and which apps ran a foreground service. */
data class Timeline(
    val start: Long,
    val end: Long,
    val screenOn: List<Span>,
    val foreground: Map<String, List<Span>>,
    val services: Map<String, List<Span>>,
) {
    fun clip(from: Long, to: Long) = Timeline(
        start = maxOf(start, from),
        end = minOf(end, to),
        screenOn = screenOn.clip(from, to),
        foreground = foreground.mapValues { it.value.clip(from, to) }.filterValues { it.isNotEmpty() },
        services = services.mapValues { it.value.clip(from, to) }.filterValues { it.isNotEmpty() },
    )

    companion object {

        /** An app "in front" longer than this without any event is a lost event, not a person. */
        private const val MAX_VISIT = 4L * 60 * 60 * 1000

        /**
         * Rebuilds the timeline from raw [events] (oldest first) between [start] and [end]. States
         * that began before [start] are recognised by their first event being an ending.
         * [screenOnNow] decides the case of no screen event at all.
         */
        fun build(events: List<UsageEvent>, start: Long, end: Long, screenOnNow: Boolean): Timeline {
            val screen = ArrayList<Span>()
            val hasScreenEvents = events.any { it.kind == EventKind.SCREEN_ON || it.kind == EventKind.SCREEN_OFF }
            val firstScreen = events.firstOrNull { it.kind == EventKind.SCREEN_ON || it.kind == EventKind.SCREEN_OFF }
            var screenSince: Long? = when {
                firstScreen?.kind == EventKind.SCREEN_OFF -> start
                firstScreen == null && screenOnNow -> start
                else -> null
            }
            val open = HashMap<String, Long>()
            val seen = HashSet<String>()
            val foreground = HashMap<String, MutableList<Span>>()
            val services = HashMap<String, MutableList<Span>>()

            fun close(into: HashMap<String, MutableList<Span>>, key: String, pkg: String, at: Long, cap: Long) {
                val since = open.remove(key) ?: return
                if (at > since) into.getOrPut(pkg) { ArrayList() } += Span(since, minOf(at, since + cap))
            }

            for (e in events) {
                val key = "${if (e.kind == EventKind.SERVICE_START || e.kind == EventKind.SERVICE_STOP) "s" else "a"}|${e.pkg}|${e.component}"
                when (e.kind) {
                    EventKind.SCREEN_ON -> if (screenSince == null) screenSince = e.at
                    EventKind.SCREEN_OFF -> {
                        screenSince?.let { if (e.at > it) screen += Span(it, e.at) }
                        screenSince = null
                    }
                    EventKind.RESUMED -> {
                        seen += key
                        open.putIfAbsent(key, e.at)
                    }
                    EventKind.PAUSED, EventKind.STOPPED -> {
                        // Only a pause proves the app was in front before the first event.
                        if (e.kind == EventKind.PAUSED && seen.add(key)) open[key] = maxOf(start, e.at - MAX_VISIT)
                        close(foreground, key, e.pkg, e.at, MAX_VISIT)
                        seen += key
                    }
                    EventKind.SERVICE_START -> {
                        seen += key
                        open.putIfAbsent(key, e.at)
                    }
                    EventKind.SERVICE_STOP -> {
                        if (seen.add(key)) open[key] = start
                        close(services, key, e.pkg, e.at, Long.MAX_VALUE / 4)
                    }
                    EventKind.SHUTDOWN -> {
                        screenSince?.let { if (e.at > it) screen += Span(it, e.at) }
                        screenSince = null
                        open.keys.toList().forEach { k ->
                            val pkg = k.split('|')[1]
                            if (k.startsWith("s")) close(services, k, pkg, e.at, Long.MAX_VALUE / 4)
                            else close(foreground, k, pkg, e.at, MAX_VISIT)
                        }
                    }
                }
            }
            screenSince?.let { if (end > it) screen += Span(it, end) }
            open.keys.toList().forEach { k ->
                val pkg = k.split('|')[1]
                if (k.startsWith("s")) close(services, k, pkg, end, Long.MAX_VALUE / 4)
                else close(foreground, k, pkg, end, MAX_VISIT)
            }

            val apps = foreground.mapValues { it.value.merged() }
            // Android 8 doesn't log screen events: there, the screen was on when an app was in front.
            val screenOn = if (hasScreenEvents || events.none { it.kind == EventKind.RESUMED }) {
                screen.merged()
            } else {
                apps.values.flatten().merged()
            }
            return Timeline(
                start = start,
                end = end,
                screenOn = screenOn,
                foreground = apps.mapValues { it.value.intersect(screenOn) }.filterValues { it.isNotEmpty() },
                services = services.mapValues { it.value.merged() },
            )
        }
    }
}
