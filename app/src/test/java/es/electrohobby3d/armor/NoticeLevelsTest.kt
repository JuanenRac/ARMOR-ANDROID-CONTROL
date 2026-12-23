// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/NoticeLevelsTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the notice levels on the phone.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import es.electrohobby3d.armor.model.ArmorEvent
import es.electrohobby3d.armor.model.EventParser
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticeLevelsTest {
    private fun alarm(id: Long, level: Int?, held: String? = null, severity: String = "warning", code: String = "network_port_opened", count: Int? = null, devices: Int? = null) =
        ArmorEvent(id, "", "alarm", "network:a", null, "raised", null, null, severity, code, "network", quiet = if (held != null) "silenced" else null, level = level, held = held, count = count, devices = devices)

    private fun told(event: ArmorEvent, min: Int?) = AlarmPolicy.notices(listOf(event), armed = true, minLevel = min).size

    @Test fun anEventUnderTheMinimumOfThePersonIsNotToldButACriticalOneAndThePanicAre() {
        assertEquals(0, told(alarm(1, 3), 5))
        assertEquals(1, told(alarm(2, 6), 5))
        assertEquals(0, told(alarm(3, 6), 8))
        assertEquals(1, told(alarm(4, 6, severity = "critical"), 10))
        assertEquals(1, told(alarm(5, 2, code = "panic", severity = "high"), 10))
    }

    @Test fun whatTheServerHeldIsToldOnlyToWhoAskedForALowerMinimum() {
        assertEquals(1, told(alarm(1, 3, held = "level"), 2))
        assertEquals(0, told(alarm(2, 3, held = "level"), null))
        assertEquals(0, told(alarm(3, 9, held = "muted"), 1))
        assertEquals(0, told(alarm(4, 9, held = "grouped"), 1))
    }

    @Test fun aSummaryIsOneNoticeWithItsCounts() {
        val notices = AlarmPolicy.notices(listOf(alarm(1, 6, count = 8, devices = 5)), armed = true, minLevel = 5)
        assertEquals(1, notices.size)
        assertTrue(notices.single().text, notices.single().text.contains("8") && notices.single().text.contains("5"))
    }

    @Test fun anOldServerWithoutLevelsIsToldAsBefore() {
        assertEquals(1, told(alarm(1, null), null))
        assertEquals(1, told(alarm(2, null), 9))
    }

    @Test fun theHistoryAndThePushCarryTheLevelAndTheCounts() {
        val event = EventParser.parse(JSONObject("""{"id":7,"at":"","type":"alarm","source":"network:a","state":"raised","severity":"warning","code":"network_port_opened","source_type":"network","level":3,"held":"level","quiet":"silenced","count":4,"devices":2}"""))!!
        assertEquals(listOf(3, 4, 2), listOf(event.level, event.count, event.devices))
        assertEquals("level", event.held)
        val pushed = PushEvents.parse(mapOf("event_id" to "8", "type" to "alarm", "source" to "network:a", "to" to "raised", "level" to "6", "count" to "8", "devices" to "5"))!!
        assertEquals(listOf(6, 8, 5), listOf(pushed.level, pushed.count, pushed.devices))
    }

    @Test fun theAnswerOfTheServerSaysWhichMinimumApplies() {
        assertEquals(NoticeLevels(null, 5, 5), NoticeLevels.parse(JSONObject("""{"min_level":null,"server_min_level":5,"effective_min_level":5}""")))
        assertEquals(NoticeLevels(8, 5, 8), NoticeLevels.parse(JSONObject("""{"min_level":8,"server_min_level":5,"effective_min_level":8}""")))
        assertNull(runCatching { NoticeLevels.parse(JSONObject("{}")) }.getOrNull())
    }
}
