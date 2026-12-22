// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/EnergyAccountingTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
package es.electrohobby3d.armor

import es.electrohobby3d.armor.model.EnergyBucket
import es.electrohobby3d.armor.model.EnergyMath
import es.electrohobby3d.armor.model.EnergyParser
import es.electrohobby3d.armor.model.EnergySubject
import es.electrohobby3d.armor.model.EnergyTopologyView
import es.electrohobby3d.armor.model.TopologyGroup
import es.electrohobby3d.armor.model.TopologyInverter
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The energy accounting read as the contract of ARMOR-COMMON describes it: a figure nobody reported stays missing, the bars stack what was given above the line and what was taken below it. */
class EnergyAccountingTest {
    private fun bucket(vararg values: Pair<String, Double?>) = EnergyBucket("2030-01-01T00:00:00.000Z", "2030-01-01T01:00:00.000Z", 100.0, false, mapOf(*values))

    @Test fun theSubjectsKeepTheirKindAndALeftOverEntryIsDropped() {
        val root = JSONObject("""{"subjects":[{"kind":"battery","id":"n/b","name":"Bank"},{"kind":"weird","id":"x"},{"kind":"grid","id":""},{"kind":"inverter","id":"n/i"}],"retention_years":5}""")
        assertEquals(listOf(EnergySubject("battery", "n/b", "Bank"), EnergySubject("inverter", "n/i", "")), EnergyParser.subjects(root))
        val choices = EnergyMath.choices(EnergyParser.subjects(root))
        assertEquals(listOf("battery:total", "battery:n/b", "inverter:total", "inverter:n/i"), choices.map { it.first })
    }

    @Test fun theDeclaredGroupsInvertersAndWhatNobodyOwnsAreOfferedAndNamed() {
        Tr.useTable("es", emptyMap())
        val subjects = listOf(EnergySubject("battery", "n/b", "Bank"), EnergySubject("inverter", "n/i", ""), EnergySubject("grid", "m", ""))
        val topology = EnergyTopologyView("", listOf(TopologyGroup("casa-1", "Casa 1", emptyList(), emptyList())), listOf(TopologyInverter("inv-1", "Axpert", emptyList(), emptyMap())), emptyList(), emptyList())
        val choices = EnergyMath.choices(subjects, topology)
        assertEquals(
            listOf("battery:total", "battery:@casa-1", "battery:@unassigned", "battery:n/b", "inverter:total", "inverter:@inv-1", "inverter:@unassigned", "inverter:n/i", "grid:total", "grid:m"),
            choices.map { it.first },
        )
        assertEquals(
            listOf("Grupo: Casa 1", "Baterías sin asignar", "Bank", "Inversor: Axpert", "Inversores sin asignar", "n/i"),
            listOf(choices[1], choices[2], choices[3], choices[5], choices[6], choices[7]).map { (_, kind, subject) -> EnergyMath.choiceLabel(kind, subject, subjects, topology) },
        )
        val nothingDeclared = EnergyTopologyView("", emptyList(), emptyList(), emptyList(), emptyList())
        assertEquals(EnergyMath.choices(subjects).map { it.first }, EnergyMath.choices(subjects, nothingDeclared).map { it.first })
        assertTrue(EnergyMath.choices(emptyList(), topology).isEmpty())
    }

    @Test fun aFigureNobodyReportedIsNullAndNeverZero() {
        val root = JSONObject("""{"kind":"battery","subject":"total","step":"1h","basis":{"charge_wh":"integrated"},"extras":{"round_trip_pct":null},"from":"a","to":"b","coverage_pct":50,"partial":true,
            "totals":{"charge_wh":120.5,"discharge_wh":null},"buckets":[{"start":"2030-01-01T00:00:00.000Z","end":"2030-01-01T01:00:00.000Z","coverage_pct":50,"sources":1,"sources_expected":2,"partial":true,"values":{"charge_wh":120.5,"discharge_wh":null}}],
            "previous":{"from":"a","to":"b","coverage_pct":100,"partial":false,"totals":{"charge_wh":100},"buckets":[]}}""")
        val answer = EnergyParser.answer(root)!!
        assertEquals(120.5, answer.series.totals["charge_wh"]!!, 0.0001)
        assertNull(answer.series.totals["discharge_wh"])
        assertTrue(answer.series.totals.containsKey("discharge_wh"))
        assertNull(answer.extras["round_trip_pct"])
        assertTrue(answer.series.partial)
        assertEquals("integrated", answer.basis["charge_wh"])
        assertNotNull(answer.previous)
        assertEquals(50, EnergyMath.changePct(150.0, 100.0))
        assertNull(EnergyMath.changePct(150.0, 0.0))
        assertNull(EnergyMath.changePct(null, 100.0))
        assertNull(EnergyParser.answer(JSONObject("""{"kind":"weird","buckets":[]}""")))
        assertNull(EnergyParser.answer(JSONObject("""{"kind":"battery"}""")))
    }

    @Test fun theBarsStackWhatWasGivenAboveTheLineAndWhatWasTakenBelowIt() {
        val layout = EnergyMath.layout("battery", listOf(bucket("discharge_wh" to 100.0, "charge_wh" to 50.0), bucket("discharge_wh" to null, "charge_wh" to 0.0)), 200f, 150f)
        assertEquals(100f, layout.zero, 0.001f)
        val first = layout.bars[0].segments
        assertEquals(0f, first.single { it.key == "discharge_wh" }.y, 0.001f)
        assertEquals(100f, first.single { it.key == "discharge_wh" }.height, 0.001f)
        assertEquals(100f, first.single { it.key == "charge_wh" }.y, 0.001f)
        assertEquals(50f, first.single { it.key == "charge_wh" }.height, 0.001f)
        assertTrue(layout.bars[1].segments.isEmpty())
        assertEquals(10f, layout.bars[0].x, 0.001f)
        assertEquals(80f, layout.bars[0].width, 0.001f)
    }

    @Test fun theStepsOfARangeNeverAskMoreThanTheServerAnswers() {
        assertEquals(listOf("1h"), EnergyMath.stepsFor(EnergyMath.RANGES.first { it.id == "1h" }))
        assertEquals(listOf("6h", "24h", "7d", "month"), EnergyMath.stepsFor(EnergyMath.RANGES.first { it.id == "1y" }))
        assertTrue(EnergyMath.RANGES.all { it.step in EnergyMath.stepsFor(it) })
    }

    @Test fun theFiguresAreWrittenAsAPersonReadsThemAndAMissingOneIsADash() {
        assertEquals("1.50 kWh", EnergyMath.format(1500.0, "Wh"))
        assertEquals("820 Wh", EnergyMath.format(820.0, "Wh"))
        assertEquals("2 h 00 min", EnergyMath.format(7200.0, "s"))
        assertEquals("–", EnergyMath.format(null, "Wh"))
        assertEquals("53.5 Ah", EnergyMath.format(53.5, "Ah"))
    }
}
