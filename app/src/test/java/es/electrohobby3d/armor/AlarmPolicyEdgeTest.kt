// ARMOR-ANDROID-CONTROL - the exact limits of the notice levels, the lines of the history, the memory of the events already told and the gaps between two looks at the server.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>. GPL-3.0-or-later.
package es.electrohobby3d.armor

import es.electrohobby3d.armor.model.Alarm
import es.electrohobby3d.armor.model.ArmorEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AlarmPolicyEdgeTest {
    @Before fun spanish() { Tr.useTable("es", emptyMap()) }

    private fun ev(
        id: Long, type: String = "alarm", subject: String = "n1", from: String? = null, to: String? = null, targets: Int? = null, mode: String? = null, severity: String? = null,
        code: String? = null, source: String? = null, field: String? = null, quiet: String? = null, level: Int? = null, held: String? = null, count: Int? = null, devices: Int? = null, at: String = "",
    ) = ArmorEvent(id, at, type, subject, from, to, targets, mode, severity, code, source, field, quiet, level, held, count, devices)

    private fun raised(
        id: Long, source: String? = "device", severity: String? = null, level: Int? = null, code: String? = "something_new", held: String? = null, quiet: String? = null, count: Int? = null, devices: Int? = null,
    ) = ev(id, "alarm", to = "raised", severity = severity, code = code, source = source, quiet = quiet, level = level, held = held, count = count, devices = devices)

    @Test fun anEventAtExactlyTheMinimumIsToldAndOneBelowIsNot() {
        assertFalse(AlarmPolicy.leftOut(raised(1, level = 3), 3))
        assertTrue(AlarmPolicy.leftOut(raised(1, level = 2), 3))
        assertFalse(AlarmPolicy.leftOut(raised(1, level = null), 5))
        assertFalse(AlarmPolicy.leftOut(raised(1, level = 1), null))
    }

    @Test fun aCriticalAlarmAndThePanicButtonAreToldWhateverTheMinimum() {
        assertFalse(AlarmPolicy.leftOut(raised(1, severity = "critical", level = 1), 10))
        assertFalse(AlarmPolicy.leftOut(raised(1, severity = "high", level = 1, code = "panic"), 10))
        assertTrue(AlarmPolicy.leftOut(raised(1, severity = "high", level = 1), 10))
    }

    @Test fun mutedAndGroupedEventsAreLeftOutEvenWhenCritical() {
        assertTrue(AlarmPolicy.leftOut(raised(1, severity = "critical", held = "muted"), null))
        assertTrue(AlarmPolicy.leftOut(raised(1, severity = "critical", held = "grouped"), 1))
        assertFalse(AlarmPolicy.leftOut(raised(1, held = "something_new"), null))
    }

    @Test fun anEventHeldOnlyForItsLevelIsToldWhenThePersonAskedForALowerOne() {
        assertFalse(AlarmPolicy.leftOut(raised(1, level = 5, held = "level", quiet = "known"), 3))
        assertTrue(AlarmPolicy.leftOut(raised(1, level = 5, held = "level", quiet = "known"), null))
        assertFalse(AlarmPolicy.leftOut(raised(1, level = 5, held = "level"), null))
        assertTrue(AlarmPolicy.leftOut(raised(1, level = 1, held = "level"), 5))
    }

    @Test fun aDiscreetBatteryNoticeIsLeftOutUnlessItIsAFaultOfTheElectronics() {
        assertTrue(AlarmPolicy.leftOut(raised(1, code = "solar_battery_alarm", quiet = "known"), null))
        assertFalse(AlarmPolicy.leftOut(raised(1, code = "solar_battery_fault", quiet = "known"), null))
        assertTrue(AlarmPolicy.leftOut(raised(1, level = 1, code = "solar_battery_fault", quiet = "known"), 5))
        assertFalse(AlarmPolicy.isSilent(null))
        assertFalse(AlarmPolicy.isSilent(""))
        assertTrue(AlarmPolicy.isSilent("duress_disarm"))
        assertFalse(AlarmPolicy.isElectronicsFault(null))
        assertFalse(AlarmPolicy.isDiscreet(null, "solar_battery_alarm"))
        assertTrue(AlarmPolicy.isDiscreet("known", null))
        assertFalse(AlarmPolicy.isDiscreet("known", "solar_battery_fault"))
    }

    @Test fun theNoticesComeOldestFirstAndTheLevelFiltersThem() {
        val events = listOf(raised(5, severity = "high", level = 4), raised(2, severity = "high", level = 2), raised(9, severity = "critical", level = 1))
        assertEquals(listOf(2L, 5L, 9L), AlarmPolicy.notices(events, armed = true).map { it.id })
        assertEquals(listOf(5L, 9L), AlarmPolicy.notices(events, armed = true, minLevel = 3).map { it.id })
        assertTrue(AlarmPolicy.notices(emptyList(), armed = true).isEmpty())
    }

    @Test fun anAlarmNoticeCarriesWhereItCameFromAndItsCode() {
        val notice = AlarmPolicy.notices(listOf(raised(1, source = "solar", severity = "high")), armed = false).single()
        assertEquals("ALARMA ALTA", notice.title)
        assertEquals("something_new · n1", notice.text)
        assertEquals("high", notice.severity)
        assertEquals("alarm.solar", notice.kind)
        assertEquals("something_new", notice.code)
        assertNull(notice.alarmId)
        assertNull(notice.cameraId)
    }

    @Test fun anAlarmWithoutSeverityIsAWarningAndAGroupIsOneSummary() {
        val one = AlarmPolicy.notices(listOf(raised(1)), armed = true).single()
        assertEquals("warning", one.severity)
        assertEquals("ALARMA AVISO", one.title)
        assertEquals("AVISO", es.electrohobby3d.armor.model.DeviceText.severityLabel("weird"))
        assertEquals("weird", AlarmPolicy.notices(listOf(raised(1, severity = "weird")), armed = true).single().severity)
        assertEquals("ALARMA AVISO", AlarmPolicy.notices(listOf(raised(1, severity = "weird")), armed = true).single().title)
        assertEquals("4 avisos de 2 equipos: something_new", AlarmPolicy.notices(listOf(raised(2, count = 4, devices = 2)), armed = true).single().text)
        assertEquals("2 avisos de 1 equipos: something_new", AlarmPolicy.notices(listOf(raised(3, count = 2)), armed = true).single().text)
        assertEquals("something_new · n1", AlarmPolicy.notices(listOf(raised(4, count = 1)), armed = true).single().text)
    }

    @Test fun onlyARaisedAlarmOfAKnownSourceWakesThePerson() {
        assertTrue(AlarmPolicy.notices(listOf(raised(1, source = null)), armed = true).isEmpty())
        assertTrue(AlarmPolicy.notices(listOf(raised(1, source = "camera")), armed = true).isEmpty())
        assertTrue(AlarmPolicy.notices(listOf(ev(1, "alarm", to = "cleared", code = "something_new", source = "device")), armed = true).isEmpty())
        assertTrue(AlarmPolicy.notices(listOf(ev(1, "alarm", to = "acknowledged", code = "something_new", source = "device")), armed = true).isEmpty())
        assertTrue(AlarmPolicy.notices(listOf(ev(1, "mode", to = "armed", mode = "armed")), armed = true).isEmpty())
        assertTrue(AlarmPolicy.notices(listOf(ev(1, "alert", to = "review")), armed = true).isEmpty())
        assertTrue(AlarmPolicy.notices(listOf(ev(1, "node", to = "online")), armed = true).isEmpty())
        assertTrue(AlarmPolicy.notices(listOf(ev(1, "device", to = "true", field = "open")), armed = true).isEmpty())
        for (source in listOf("device", "solar", "electrical", "network", "alarm")) assertEquals(source, 1, AlarmPolicy.notices(listOf(raised(1, source = source)), armed = false).size)
    }

    @Test fun anAlertAtHighNamesTheTargetsAndZeroWhenTheServerGaveNone() {
        val alert = AlarmPolicy.notices(listOf(ev(1, "alert", to = "high")), armed = false).single()
        assertEquals("ALERTA ALTA", alert.title)
        assertEquals("n1: 0 objetivos", alert.text)
        assertEquals("alert", alert.kind)
        assertEquals("n1: 3 objetivos", AlarmPolicy.notices(listOf(ev(2, "alert", to = "high", targets = 3)), armed = false).single().text)
        assertTrue(AlarmPolicy.notices(listOf(ev(3, "alert", to = "high", held = "muted")), armed = false).isEmpty())
    }

    @Test fun aCameraANodeThatWentOfflineAndOneThatWentSilentHaveTheirOwnWords() {
        val camera = AlarmPolicy.notices(listOf(ev(1, "camera", subject = "cam1", to = "offline")), armed = false).single()
        assertEquals("Cámara sin respuesta", camera.title)
        assertEquals("cam1", camera.text)
        assertEquals("camera", camera.kind)
        assertEquals("high", camera.severity)
        assertEquals("Nodo fuera de línea", AlarmPolicy.notices(listOf(ev(2, "node", to = "offline")), armed = true).single().title)
        assertEquals("Nodo en silencio", AlarmPolicy.notices(listOf(ev(3, "node", to = "stale")), armed = true).single().title)
        assertEquals("node", AlarmPolicy.notices(listOf(ev(3, "node", to = "stale")), armed = true).single().kind)
        assertTrue(AlarmPolicy.notices(listOf(ev(4, "node", to = "unknown")), armed = true).isEmpty())
        assertTrue(AlarmPolicy.notices(listOf(ev(5, "camera", to = "unknown")), armed = true).isEmpty())
    }

    @Test fun theHistoryLineOfAnAlertAndOfACameraUsesTheWordsOfTheStates() {
        assertEquals("n1: normal → ALTA (2 objetivos)", AlarmPolicy.describe(ev(1, "alert", from = "normal", to = "high", targets = 2)))
        assertEquals("n1: ALTA → revisar (0 objetivos)", AlarmPolicy.describe(ev(1, "alert", from = "high", to = "review")))
        assertEquals("n1: x → y (1 objetivos)", AlarmPolicy.describe(ev(1, "alert", from = "x", to = "y", targets = 1)))
        assertEquals("n1:  → ALTA (0 objetivos)", AlarmPolicy.describe(ev(1, "alert", to = "high")))
        assertEquals("cam1: en línea → fuera de línea", AlarmPolicy.describe(ev(1, "camera", subject = "cam1", from = "online", to = "offline")))
        assertEquals("cam1: en silencio → desconocido", AlarmPolicy.describe(ev(1, "camera", subject = "cam1", from = "stale", to = "unknown")))
        assertEquals("cam1: en línea → something_new", AlarmPolicy.describe(ev(1, "camera", subject = "cam1", from = "online", to = "something_new")))
    }

    @Test fun theHistoryLineOfAnAlarmNamesItsStateOrTheSummaryOfARepeat() {
        assertEquals("something_new · n1 · generada", AlarmPolicy.describe(ev(1, "alarm", to = "raised", code = "something_new")))
        assertEquals("something_new · n1 · confirmada", AlarmPolicy.describe(ev(1, "alarm", to = "acknowledged", code = "something_new")))
        assertEquals("something_new · n1 · cerrada", AlarmPolicy.describe(ev(1, "alarm", to = "cleared", code = "something_new")))
        assertEquals("something_new · n1 · other", AlarmPolicy.describe(ev(1, "alarm", to = "other", code = "something_new")))
        assertEquals("4 avisos de 2 equipos: something_new", AlarmPolicy.describe(ev(1, "alarm", to = "raised", code = "something_new", count = 4, devices = 2)))
        assertEquals("something_new · n1 · generada", AlarmPolicy.describe(ev(1, "alarm", to = "raised", code = "something_new", count = 1)))
    }

    @Test fun theHistoryLineOfADeviceNamesTheFieldAndTheChange() {
        assertEquals("n1: abierto sí", AlarmPolicy.describe(ev(1, "device", to = "true", field = "open")))
        assertEquals("n1: abierto no → sí", AlarmPolicy.describe(ev(1, "device", from = "false", to = "true", field = "open")))
        assertEquals("n1: manipulación sí", AlarmPolicy.describe(ev(1, "device", to = "true", field = "tamper")))
        assertEquals("n1: conexión no", AlarmPolicy.describe(ev(1, "device", to = "false", field = "online")))
        assertEquals("n1: cerrada sí", AlarmPolicy.describe(ev(1, "device", to = "true", field = "locked")))
        assertEquals("n1: encendido sí", AlarmPolicy.describe(ev(1, "device", to = "true", field = "on")))
        assertEquals("n1: activado sí", AlarmPolicy.describe(ev(1, "device", to = "true", field = "triggered")))
        assertEquals("n1: something_new 7", AlarmPolicy.describe(ev(1, "device", to = "7", field = "something_new")))
    }

    @Test fun theHistoryLineOfANodeAndOfTheModeHaveTheirOwnWords() {
        assertEquals("n1: en línea", AlarmPolicy.describe(ev(1, "node", to = "online")))
        assertEquals("n1: fuera de línea → en línea", AlarmPolicy.describe(ev(1, "node", from = "offline", to = "online")))
        assertEquals("Sistema ARMADO", AlarmPolicy.describe(ev(1, "mode", subject = "", mode = "armed")))
        assertEquals("Sistema DESARMADO", AlarmPolicy.describe(ev(1, "mode", subject = "", mode = "disarmed")))
        assertEquals("Sistema DESARMADO", AlarmPolicy.describe(ev(1, "mode", subject = "", mode = null)))
        assertEquals("n1: en línea", AlarmPolicy.describe(ev(1, "weird", to = "online")))
    }

    // the memory of the events already told

    private class Memory {
        val stored = mutableMapOf<String, Long>()
        var saves = 0
        fun tracker(now: () -> Long = { 0L }, announced: AnnouncedIds? = null) = AlarmTracker({ stored[it] ?: -1L }, { origin, id -> saves++; stored[origin] = id }, now, announced)
    }

    private fun camera(id: Long, at: String = "") = ev(id, "camera", subject = "cam1", from = "online", to = "offline", at = at)

    @Test fun nothingIsAskedOrSavedWhenTheNewestIsTheOneAlreadyTold() {
        val memory = Memory()
        memory.stored["s"] = 5
        assertTrue(memory.tracker().claim("s", listOf(camera(5), camera(4)), armed = true).isEmpty())
        assertEquals(0, memory.saves)
        assertEquals(5L, memory.stored["s"])
        assertEquals(5L, memory.tracker().last("s"))
        assertEquals(-1L, memory.tracker().last("other"))
    }

    @Test fun aServerThatStartedItsNumberingAgainIsReadOnceAndThenItIsNotNewsAgain() {
        val memory = Memory()
        memory.stored["s"] = 900
        val tracker = memory.tracker()
        assertEquals(listOf(2L, 1L), tracker.claim("s", listOf(camera(2), camera(1)), armed = true).map { it.id }.sortedDescending())
        assertEquals(2L, memory.stored["s"])
        assertTrue(tracker.claim("s", listOf(camera(2), camera(1)), armed = true).isEmpty())
        assertEquals(1, memory.saves)
    }

    @Test fun anEventIsNewsUntilExactlyFifteenMinutesAndHistoryAfterThat() {
        val memory = Memory()
        memory.stored["s"] = 1
        val now = java.time.Instant.parse("2026-01-01T12:00:00Z").toEpochMilli()
        val tracker = memory.tracker({ now })
        val news = tracker.claim("s", listOf(camera(2, "2026-01-01T11:45:00Z"), camera(3, "2026-01-01T11:44:59.999Z"), camera(4, "2026-01-01T11:45:00.001Z")), armed = true)
        assertEquals(listOf(2L, 4L), news.map { it.id })
        assertEquals(15 * 60_000L, AlarmTracker.MAX_AGE_MS)
        assertEquals(4L, memory.stored["s"])
    }

    private fun smoke(id: Long, at: String, alarm: String? = "alm-1") =
        ArmorEvent(id, at, "alarm", "smoke-1", null, "raised", null, null, severity = "critical", code = "smoke", sourceType = "device", alarmId = alarm)

    private fun open(id: String = "alm-1", by: String? = null, cleared: Boolean = false) = Alarm(id, "device", "smoke-1", "critical", "smoke", "2026-01-01T11:40:00Z", by, cleared)

    private val noon = java.time.Instant.parse("2026-01-01T12:00:00Z").toEpochMilli()

    @Test fun anAlarmRaisedTwentyMinutesAgoAndStillWaitingIsToldOnceWithItsTime() {
        val memory = Memory()
        memory.stored["s"] = 1
        val tracker = memory.tracker({ noon })
        val news = tracker.claim("s", listOf(smoke(2, "2026-01-01T11:40:00Z")), armed = false) { listOf(open()) }
        assertEquals(listOf(2L), news.map { it.id })
        val time = Friendly.clock("2026-01-01T11:40:00Z")
        assertTrue(news[0].text, news[0].text.endsWith(" · $time"))
        assertTrue(tracker.claim("s", listOf(smoke(2, "2026-01-01T11:40:00Z")), armed = false) { listOf(open()) }.isEmpty())
    }

    @Test fun anOldAlarmThatWasSeenOrIsOverIsNotTold() {
        for (active in listOf(emptyList(), listOf(open(by = "ana")), listOf(open(cleared = true)), listOf(open("alm-2")))) {
            val memory = Memory()
            memory.stored["s"] = 1
            assertTrue(memory.tracker({ noon }).claim("s", listOf(smoke(2, "2026-01-01T11:40:00Z")), armed = true) { active }.isEmpty())
            assertEquals(2L, memory.stored["s"])
        }
    }

    @Test fun whenTheActiveAlarmsCannotBeReadTheOldAlarmIsToldRatherThanLost() {
        val memory = Memory()
        memory.stored["s"] = 1
        assertEquals(listOf(2L), memory.tracker({ noon }).claim("s", listOf(smoke(2, "2026-01-01T11:40:00Z")), armed = true) { null }.map { it.id })
    }

    @Test fun anAlarmRaisedSeveralTimesIsToldOnceWithTheNewestTime() {
        val memory = Memory()
        memory.stored["s"] = 1
        val events = listOf(smoke(2, "2026-01-01T10:00:00Z", null), smoke(3, "2026-01-01T11:00:00Z", null))
        assertEquals(listOf(3L), memory.tracker({ noon }).claim("s", events, armed = true) { listOf(open()) }.map { it.id })
    }

    @Test fun theActiveAlarmsAreAskedOnlyWhenAnOldAlarmTurnsUp() {
        val memory = Memory()
        memory.stored["s"] = 1
        var asked = 0
        val tracker = memory.tracker({ noon })
        tracker.claim("s", listOf(smoke(2, "2026-01-01T11:59:00Z"), camera(3, "2026-01-01T10:00:00Z")), armed = true) { asked++; emptyList() }
        assertEquals(0, asked)
        tracker.claim("s", listOf(smoke(4, "2026-01-01T10:00:00Z")), armed = true) { asked++; emptyList() }
        assertEquals(1, asked)
    }

    @Test fun theTimeOfAnotherDayCarriesTheDay() {
        val notice = AlarmNotice(1, "t", "x")
        val utc = java.time.ZoneId.of("UTC")
        assertEquals("x · 11:40", AlarmTracker.stamped(notice, "2026-01-01T11:40:00Z", noon, utc).text)
        assertEquals("x · 31/12 23:50", AlarmTracker.stamped(notice, "2025-12-31T23:50:00Z", noon, utc).text)
        assertEquals("x", AlarmTracker.stamped(notice, "yesterday", noon, utc).text)
    }

    @Test fun anEventWithoutAReadableTimeOrFromTheFutureIsTreatedAsNews() {
        val memory = Memory()
        memory.stored["s"] = 1
        val now = java.time.Instant.parse("2026-01-01T12:00:00Z").toEpochMilli()
        val news = memory.tracker({ now }).claim("s", listOf(camera(2, ""), camera(3, "yesterday"), camera(4, "2026-01-01T13:00:00Z")), armed = true)
        assertEquals(listOf(2L, 3L, 4L), news.map { it.id })
    }

    @Test fun aNodeThatWentSilentIsNewsOnlyWhileTheSystemIsArmed() {
        val memory = Memory()
        memory.stored["s"] = 1
        val tracker = memory.tracker()
        assertTrue(tracker.claim("s", listOf(ev(2, "node", to = "stale")), armed = false).isEmpty())
        assertEquals(2L, memory.stored["s"])
        assertEquals(listOf(3L), tracker.claim("s", listOf(ev(3, "node", to = "stale")), armed = true).map { it.id })
    }

    @Test fun whatTheWatchOrAPushAlreadyToldIsNotToldAgainButTheOtherServerStillGetsIt() {
        val kept = mutableMapOf<String, String>()
        val announced = AnnouncedIds({ kept[it] }, { key, value -> kept[key] = value })
        assertTrue(announced.firstTime("a", 2))
        val memory = Memory()
        memory.stored["a"] = 1
        memory.stored["b"] = 1
        val tracker = memory.tracker(announced = announced)
        assertTrue(tracker.claim("a", listOf(camera(2)), armed = true).isEmpty())
        assertEquals(listOf(2L), tracker.claim("b", listOf(camera(2)), armed = true).map { it.id })
    }

    @Test fun theIdsToldAreKeptUpToTheCapacityAndTheOldestIsForgottenFirst() {
        val kept = mutableMapOf<String, String>()
        val announced = AnnouncedIds({ kept[it] }, { key, value -> kept[key] = value }, 3)
        for (id in 1L..4L) assertTrue(announced.firstTime("s", id))
        assertFalse(announced.firstTime("s", 4))
        assertFalse(announced.seen("s", 1))
        assertTrue(announced.seen("s", 2))
        assertTrue(announced.firstTime("s", 1))
        assertFalse(announced.seen("s", 2))
        assertFalse(announced.seen("other", 4))
    }

    @Test fun theMemoryOfTheIdsToldIgnoresWhatIsNotANumber() {
        val kept = mutableMapOf("announced|s" to "x,,5,abc, 7,9")
        val announced = AnnouncedIds({ kept[it] }, { key, value -> kept[key] = value })
        assertTrue(announced.seen("s", 5))
        assertTrue(announced.seen("s", 9))
        assertFalse(announced.seen("s", 7))
        assertFalse(announced.firstTime("s", 5))
        assertTrue(announced.firstTime("s", 6))
        assertEquals("5,9,6", kept["announced|s"])
    }

    // the gap between two looks at the server

    private fun page(from: Long, to: Long) = (from..to).map { camera(it) }

    @Test fun nothingIsAskedWhenThereIsNoMemoryNoNewestOrNoGap() {
        var asked = 0
        val after = { _: Long -> asked++; emptyList<ArmorEvent>() }
        val newest = page(50, 59).reversed()
        assertSame(newest, freshEvents(-1, newest, after))
        assertTrue(freshEvents(10, emptyList(), after).isEmpty())
        assertSame(newest, freshEvents(100, newest, after))
        assertSame(newest, freshEvents(49, newest, after))
        assertSame(newest, freshEvents(59, newest, after))
        assertEquals(0, asked)
    }

    @Test fun aGapOfExactlyOneEventIsAskedFor() {
        val asked = mutableListOf<Long>()
        val newest = page(50, 59).reversed()
        val result = freshEvents(48, newest, { cursor -> asked += cursor; listOf(camera(49)) })
        assertEquals(listOf(48L), asked)
        assertEquals((49L..59L).toSet(), result.map { it.id }.toSet())
        assertEquals(49L, result.first().id)
    }

    @Test fun theSearchStopsAtTheNumberOfPagesAndKeepsWhatItGot() {
        val asked = mutableListOf<Long>()
        val newest = page(100, 109).reversed()
        val result = freshEvents(0, newest, { cursor -> asked += cursor; listOf(camera(cursor + 1)) }, maxPages = 3)
        assertEquals(listOf(0L, 1L, 2L), asked)
        assertEquals(listOf(1L, 2L, 3L) + (109L downTo 100L), result.map { it.id })
    }

    @Test fun theSearchStopsAsSoonAsAPageReachesTheEventJustBelowTheWindow() {
        val asked = mutableListOf<Long>()
        val newest = page(4, 6).reversed()
        val result = freshEvents(0, newest, { cursor -> asked += cursor; if (cursor == 0L) listOf(camera(1), camera(2)) else listOf(camera(3), camera(2)) })
        assertEquals(listOf(0L, 2L), asked)
        assertEquals(listOf(1L, 2L, 3L, 6L, 5L, 4L), result.map { it.id })
    }

    @Test fun theOlderEventsOfAPollAreKeptOnlyBelowTheNewWindowAndTheLimitCutsTheOldest() {
        val fresh = listOf(ev(10, "alert", to = "high"), ev(12, "alert", to = "high"), ev(11, "alert", to = "high"))
        val previous = listOf(camera(13), camera(10), camera(9), camera(8))
        val merged = mergeEvents(fresh, previous)
        assertEquals(listOf(12L, 11L, 10L, 9L, 8L), merged.map { it.id })
        assertEquals("alert", merged.single { it.id == 10L }.type)
        assertEquals(listOf(12L, 11L, 10L), mergeEvents(fresh, previous, keep = 3).map { it.id })
        assertSame(previous, mergeEvents(emptyList(), previous))
    }
}
