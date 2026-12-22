// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/EnergyTopologyTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
package es.electrohobby3d.armor

import es.electrohobby3d.armor.model.EnergyTopologyParser
import es.electrohobby3d.armor.model.SilencedBattery
import es.electrohobby3d.armor.model.SolarExtraParser
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The energy installation, its comparison and the silenced batteries, read as the contract of ARMOR-COMMON describes them. */
class EnergyTopologyTest {
    private val view = EnergyTopologyParser.view(JSONObject("""{"revision":2,"effective_from":"2030-01-01T10:00:00.000Z","saved_by":"admin","history":[],
        "topology":{"groups":[{"id":"g","name":"House","inverters":["i"],"members":[{"source":"n/stack","serial":"S1"}]}],
                    "inverters":[{"id":"i","name":"Hybrid","paths":[{"source":"n/inv"},{"source":"n/inv2"}],"prefer":{"pv":"n/inv2"}}]},
        "sources":[{"kind":"battery","source":"n/stack","last_seen":"x"},{"kind":"battery","source":"n/stack/2","last_seen":"x"},{"kind":"battery","source":"n/other","name":"Spare","last_seen":"x"},
                   {"kind":"inverter","source":"n/inv","name":"East","last_seen":"x"},{"kind":"inverter","source":"n/new","last_seen":"x"}],
        "warnings":[{"code":"unassigned","kind":"battery","source":"n/other"},{"code":"moved","kind":"inverter","source":"n/inv2","was":"n/old"}]}"""))!!

    @Test fun theInstallationKeepsGroupsInvertersPathsAndWarnings() {
        assertEquals("2030-01-01T10:00:00.000Z", view.effectiveFrom)
        assertEquals(listOf("n/stack"), view.groups.single().members.map { it.source })
        assertEquals("S1", view.groups.single().members.single().serial)
        assertEquals(mapOf("pv" to "n/inv2"), view.inverters.single().prefer)
        assertEquals(listOf("n/inv", "n/inv2"), view.inverters.single().paths.map { it.source })
        assertEquals("n/old", view.warnings[1].was)
        assertEquals("East · n/inv", view.nameOf("inverter", "n/inv"))
        assertEquals("n/new", view.nameOf("inverter", "n/new"))
        assertEquals("Hybrid", view.inverterName("i"))
        assertNull(EnergyTopologyParser.view(JSONObject("{}")))
        assertEquals("", EnergyTopologyParser.view(JSONObject("""{"effective_from":null,"topology":{"groups":[],"inverters":[]}}"""))!!.effectiveFrom)
    }

    @Test fun whatNobodyOwnsIsListedAndAModuleOfAnAssignedStackIsNot() {
        assertEquals(listOf("n/other", "n/new"), view.loose().map { it.source })
    }

    @Test fun theComparisonIsReadWithItsVerdictAndTheDisagreeingPaths() {
        val answer = EnergyTopologyParser.check(JSONObject("""{"from":"a","to":"b","checks":[{"groups":["g"],"inverters":["i"],"hours_compared":10,"group_charge_wh":100,"inverter_charge_wh":150,"group_discharge_wh":5,"inverter_discharge_wh":6,"verdict":"mismatch"}],
            "paths":[{"inverter":"i","hours_compared":10,"hours_disagree":3}]}"""))!!
        assertEquals("mismatch", answer.checks.single().verdict)
        assertEquals(150.0, answer.checks.single().inverterChargeWh, 0.001)
        assertEquals(3, answer.paths.single().hoursDisagree)
        assertNull(EnergyTopologyParser.check(JSONObject("{}")))
    }

    @Test fun theSilencedBatteriesAreReadAndAnEntryWithoutIdIsDropped() {
        val list = SolarExtraParser.silenced(JSONObject("""{"settings":{},"defaults":{},"silenced":[{"id":"n/b","since":"2030-01-01T10:00:00.000Z","by":"admin"},{"id":"","since":"x","by":"y"},{"id":"n/b/2","since":"x","by":"op"}]}"""))
        assertEquals(listOf("n/b", "n/b/2"), list.map { it.id })
        assertEquals(SilencedBattery("n/b", "2030-01-01T10:00:00.000Z", "admin"), list.first())
        assertTrue(SolarExtraParser.silenced(JSONObject("{}")).isEmpty())
    }
}
