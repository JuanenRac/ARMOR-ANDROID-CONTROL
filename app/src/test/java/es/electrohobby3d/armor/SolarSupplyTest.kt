package es.electrohobby3d.armor

import es.electrohobby3d.armor.model.HouseSupply
import es.electrohobby3d.armor.model.PvField
import es.electrohobby3d.armor.model.SolarInverterReading
import es.electrohobby3d.armor.model.SolarSupply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where the house is fed from and the panel fields, as derived from an inverter reading. */
class SolarSupplyTest {
    private val base = SolarInverterReading(
        mode = "line", gridV = 231.0, gridHz = 50.0, outV = 230.0, outHz = 50.0, outVa = null, outW = 500.0, loadPercent = 10.0,
        batteryV = 52.0, batteryA = 2.0, batteryPercent = 80.0, pvV = 150.0, pvA = 4.0, pvW = 600.0, heatsinkC = 40.0,
        acCharging = false, pvCharging = true, loadOn = true, warnings = emptyList(),
    )

    @Test fun everyRuleOfTheSupplyInOrder() {
        val cases = listOf(
            base to HouseSupply.GRID,
            base.copy(mode = "fault") to HouseSupply.UNKNOWN,
            base.copy(mode = "unknown") to HouseSupply.UNKNOWN,
            base.copy(mode = "standby") to HouseSupply.OFF,
            base.copy(mode = "power_on") to HouseSupply.OFF,
            base.copy(loadOn = false) to HouseSupply.OFF,
            base.copy(gridV = 0.0, gridHz = 0.0, outV = 0.0, outHz = 0.0) to HouseSupply.UNKNOWN,
            base.copy(mode = "battery", outV = 12.0) to HouseSupply.OFF,
            base.copy(mode = "battery") to HouseSupply.SOLAR,
            base.copy(mode = "battery", batteryA = -8.0) to HouseSupply.SOLAR_BATTERY,
            base.copy(mode = "power_saving", pvW = 0.0, batteryA = -8.0) to HouseSupply.BATTERY,
        )
        for ((reading, wanted) in cases) assertEquals(reading.toString(), wanted, SolarSupply.house(reading, false))
        assertEquals(HouseSupply.UNKNOWN, SolarSupply.house(base, true))
    }

    @Test fun theSecondFieldIsTakenOutOfTheTotalAndOnlyExistsWhenTold() {
        assertEquals(listOf(PvField(1, 150.0, 4.0, 600.0)), SolarSupply.pvFields(base))
        assertEquals(listOf(PvField(1, 150.0, 4.0, 400.0), PvField(2, 130.0, 1.5, 200.0)), SolarSupply.pvFields(base.copy(pv2V = 130.0, pv2A = 1.5, pv2W = 200.0)))
        assertEquals(0.0, SolarSupply.pvFields(base.copy(pvW = 100.0, pv2V = 130.0, pv2W = 200.0))[0].watts)
    }

    @Test fun theModeWalksThroughWhatTheInverterReportsAndKeepsTheCommonOneWithout() {
        for (mode in listOf("bypass", "charging", "hybrid", "eco", "battery_test")) assertEquals(mode, SolarSupply.shownMode(base.copy(reportedMode = mode)))
        assertEquals("line", SolarSupply.shownMode(base))
        assertEquals("line", SolarSupply.shownMode(base.copy(reportedMode = "something_new")))
    }

    @Test fun theOutputCurrentIsTheUnitsOwnOrApproximateOrNotTold() {
        assertEquals(3.2 to false, SolarSupply.outputAmps(base.copy(outA = 3.2, outVa = 900.0)))
        assertEquals(5.0 to true, SolarSupply.outputAmps(base.copy(outVa = 1150.0)))
        assertNull(SolarSupply.outputAmps(base))
        assertNull(SolarSupply.outputAmps(base.copy(outVa = 0.0)))
        assertNull(SolarSupply.outputAmps(base.copy(outV = 12.0, outVa = 100.0)))
        assertEquals("—", SolarSupply.outputText(base.copy(gridV = 0.0, gridHz = 0.0, outV = 0.0, outHz = 0.0, outA = 1.0)))
        assertTrue(SolarSupply.outputText(base.copy(outVa = 1150.0)).contains("≈ "))
    }
}

/** The very short view of the watch: a message of the contract, only of what is being read now. */
class WatchSolarMessageTest {
    private fun overview(extra: String) = es.electrohobby3d.armor.model.SolarParser.overview(org.json.JSONObject(
        """{"devices":[{"node_id":"a","device":"b","kind":"inverter",$extra"reading":{"mode":"line","grid_v":230,"load_on":true,"pv_w":900,"battery_percent":81}}],"waiting":[]}"""))

    @Test fun theViewOfOneInverterFitsTheLimitsAndAnExampleIsNotSent() {
        val message = org.json.JSONObject(WatchRelay.solarMessage(overview(""))!!)
        assertEquals("solar", message.getString("type"))
        assertTrue(message.getString("text").length in 1..WatchRelay.TEXT_MAX)
        assertTrue(message.getString("title").length in 1..WatchRelay.TITLE_MAX)
        assertNull(WatchRelay.solarMessage(overview(""""example":true,""")))
        assertNull(WatchRelay.solarMessage(overview(""""stale":true,""")))
        // the background read: at once the first time, then only when half of the life of the view has gone
        assertTrue(WatchRelay.solarDue(null, 0))
        assertTrue(!WatchRelay.solarDue(1_000, 1_000 + WatchRelay.SOLAR_EVERY_MS - 1))
        assertTrue(WatchRelay.solarDue(1_000, 1_000 + WatchRelay.SOLAR_EVERY_MS))
        assertTrue(WatchRelay.SOLAR_EVERY_MS < WatchRelay.CRITICAL_TTL_S * 1000L)
    }
}
