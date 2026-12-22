// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/SolarExtrasTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
package es.electrohobby3d.armor

import es.electrohobby3d.armor.model.SolarExtraParser
import es.electrohobby3d.armor.model.SolarParser
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The full charges, the dongle reader and the time a battery has left, read as the contract of ARMOR-COMMON describes them. */
class SolarExtrasTest {
    private fun battery(current: Double, capacity: Double?, full: Double?): es.electrohobby3d.armor.model.SolarBatteryReading = SolarParser.overview(
        JSONObject("""{"devices":[{"node_id":"n","device":"b","kind":"battery","reading":{"modules":1,"current_a":$current,${capacity?.let { "\"capacity_ah\":$it," } ?: ""}${full?.let { "\"full_capacity_ah\":$it," } ?: ""}"stack":[]}}]}"""),
    ).devices.single().battery!!

    @Test fun theLastFullChargesOfEachBatteryAreKeptOldestFirstAndABrokenOneIsLeftOut() {
        val root = JSONObject("""{"batteries":[{"id":"n/b","charges":[{"ended_ms":1000,"minutes":10,"mean_gap_mv":12,"max_gap_mv":30},{"ended_ms":2000},{"ended_ms":3000,"minutes":10,"mean_gap_mv":15,"max_gap_mv":40}]},{"id":"","charges":[]}]}""")
        val charges = SolarExtraParser.fullCharges(root).getValue("n/b")
        assertEquals(listOf(12, 15), charges.map { it.meanGapMv })
        assertEquals(1, SolarExtraParser.fullCharges(root).size)
        assertTrue(SolarExtraParser.fullCharges(JSONObject()).isEmpty())
    }

    @Test fun theReaderOfTheDongleIsReadAndAnUnknownStateIsNothing() {
        val listening = SolarExtraParser.dongle(JSONObject("""{"state":"listening","reason":"","listen":"0.0.0.0:8899","dongles":[{"address":"10.0.0.5","device":"d","connected":true,"ready":true,"heard_s_ago":3}],"refused":{"address":"10.0.0.9","seconds_ago":5}}"""))!!
        assertEquals("listening", listening.state)
        assertEquals(1, listening.dongles.count { it.connected })
        assertEquals("10.0.0.9", listening.refusedAddress)
        assertNull(SolarExtraParser.dongle(JSONObject("""{"state":"weird"}""")))
        assertNull(SolarExtraParser.dongleText(SolarExtraParser.dongle(JSONObject("""{"state":"off","reason":"","dongles":[]}"""))!!))
    }

    @Test fun theTimeLeftIsToFullWhileChargingToEmptyWhileDischargingAndNothingAtRestOrWithoutCharge() {
        assertEquals(true to 120, SolarExtraParser.timeLeft(battery(10.0, 80.0, 100.0)))
        assertEquals(false to 60, SolarExtraParser.timeLeft(battery(-20.0, 20.0, 100.0)))
        assertNull(SolarExtraParser.timeLeft(battery(0.2, 80.0, 100.0)))
        assertNull(SolarExtraParser.timeLeft(battery(5.0, null, 100.0)))
        assertNull(SolarExtraParser.timeLeft(battery(5.0, 80.0, null)))
        assertEquals("2 h 05 min", SolarExtraParser.duration(125))
    }
}
