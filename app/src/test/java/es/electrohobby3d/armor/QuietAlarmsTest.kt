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
    private fun alarm(id: String, quiet: String? = null, by: String? = null) = Alarm(
        id = id, sourceType = "solar", sourceId = "solar-1/bank-1", severity = "high", code = "solar_battery_alarm", raisedAt = "2030-01-01T10:00:00Z", acknowledgedBy = by, cleared = false, quiet = quiet)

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
}
