// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/QuietAlarmsTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
package es.electrohobby3d.armor

import es.electrohobby3d.armor.model.Alarm
import es.electrohobby3d.armor.model.DeviceParser
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A battery alarm the server keeps discreet is a mark: no banner, no count; the rest of the alarms are as before. */
class QuietAlarmsTest {
    private fun alarm(id: String, quiet: String? = null, by: String? = null, code: String = "solar_battery_alarm") = Alarm(
        id = id, sourceType = "solar", sourceId = "solar-1/bank-1", severity = "high", code = code, raisedAt = "2030-01-01T10:00:00Z", acknowledgedBy = by, cleared = false, quiet = quiet)

    private fun json(extra: String) = JSONObject("""{"id":"a1","source":{"type":"solar","id":"solar-1/bank-1"},"severity":"high","code":"solar_battery_alarm","raised_at":"2030-01-01T10:00:00Z"$extra}""")

    @Test fun theServerSaysHowDiscreetAnAlarmIs() {
        assertEquals("silenced", DeviceParser.alarm(json(""","quiet":"silenced""""))!!.quiet)
        assertNull(DeviceParser.alarm(json(""))!!.quiet)
        assertNull(DeviceParser.alarm(json(""","quiet":null"""))!!.quiet)
    }

    @Test fun aQuietAlarmMakesNoBannerAndIsNotCounted() {
        val list = listOf(alarm("a", "new"), alarm("b", "known"), alarm("c", "silenced"))
        assertNull(AlarmBannerPolicy.from(list, null))
        assertEquals(listOf("d"), AlarmBannerPolicy.waiting(list + alarm("d")).map { it.id })
        assertEquals(1, AlarmBannerPolicy.from(list + alarm("d"), null)!!.count)
    }

    @Test fun theMarkSaysNewBeforeKnownAndNothingForSilencedOrSeen() {
        assertEquals("new", BatteryMark.of(listOf(alarm("a", "known"), alarm("b", "new"))))
        assertEquals("known", BatteryMark.of(listOf(alarm("a", "known"), alarm("b", "silenced"))))
        assertNull(BatteryMark.of(listOf(alarm("a", "silenced"), alarm("b", "new", by = "ana"), alarm("c"))))
    }

    @Test fun eachKindOfQuietHasItsOwnWords() {
        assertNotEquals(BatteryMark.text("new"), BatteryMark.text("known"))
        assertNotEquals(BatteryMark.text("known"), BatteryMark.text("silenced"))
    }

    @Test fun aFaultOfTheElectronicsOfABatteryIsNeverDiscreet() {
        val fault = "solar_battery_fault"
        val list = listOf(alarm("a", "new", code = fault), alarm("b", "known", code = fault), alarm("c", "silenced", code = fault), alarm("d", "known"))
        assertEquals(listOf("a", "b", "c"), AlarmBannerPolicy.waiting(list).map { it.id })
        assertEquals(3, AlarmBannerPolicy.from(list, null)!!.count)
        assertNull(BatteryMark.of(listOf(alarm("a", "new", code = fault))))
        assertEquals("known", BatteryMark.of(list))
    }

    @Test fun aFaultOfTheElectronicsWithoutTheMarkCountsAsBefore() {
        val list = listOf(alarm("a", code = "solar_battery_fault"))
        assertEquals(1, AlarmBannerPolicy.from(list, null)!!.count)
        assertEquals(false, AlarmPolicy.isDiscreet("known", "solar_battery_fault"))
        assertEquals(true, AlarmPolicy.isDiscreet("known", "solar_battery_alarm"))
        assertEquals(false, AlarmPolicy.isDiscreet(null, "solar_battery_alarm"))
    }
}
