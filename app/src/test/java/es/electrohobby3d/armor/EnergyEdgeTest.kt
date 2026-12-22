// ARMOR-ANDROID-CONTROL - the exact limits and the failures of the energy accounting: figures at the edge of a unit, missing and wrong figures, answers that are not what they should be.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>. GPL-3.0-or-later.
package es.electrohobby3d.armor

import es.electrohobby3d.armor.model.EnergyBucket
import es.electrohobby3d.armor.model.EnergyMath
import es.electrohobby3d.armor.model.EnergyParser
import es.electrohobby3d.armor.model.EnergySubject
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

class EnergyEdgeTest {
    @Before fun spanish() { Tr.useTable("es", emptyMap()) }

    private fun bucket(values: Map<String, Double?>) = EnergyBucket("2030-01-01T00:00:00.000Z", "2030-01-01T01:00:00.000Z", 100.0, false, values)

    @Test fun wattHoursChangeUnitAtExactlyOneThousandAndLoseTheDecimalsAtOneHundredThousand() {
        assertEquals("999 Wh", EnergyMath.format(999.4, "Wh"))
        assertEquals("1.00 kWh", EnergyMath.format(1000.0, "Wh"))
        assertEquals("99.99 kWh", EnergyMath.format(99_990.0, "Wh"))
        assertEquals("100 kWh", EnergyMath.format(100_000.0, "Wh"))
        assertEquals("-1.50 kWh", EnergyMath.format(-1500.0, "Wh"))
        assertEquals("0 Wh", EnergyMath.format(0.0, "Wh"))
    }

    @Test fun aFigureThatIsNotFiniteIsADashWhateverTheUnit() {
        for (unit in listOf("Wh", "s", "C", "n", "%", "V", "mV", "A", "Ah", "")) {
            assertEquals(unit, "–", EnergyMath.format(Double.NaN, unit))
            assertEquals(unit, "–", EnergyMath.format(Double.POSITIVE_INFINITY, unit))
            assertEquals(unit, "–", EnergyMath.format(Double.NEGATIVE_INFINITY, unit))
            assertEquals(unit, "–", EnergyMath.format(null, unit))
        }
    }

    @Test fun secondsAreRoundedToTheNearestMinute() {
        assertEquals("0 h 00 min", EnergyMath.format(0.0, "s"))
        assertEquals("0 h 00 min", EnergyMath.format(29.0, "s"))
        assertEquals("0 h 01 min", EnergyMath.format(30.0, "s"))
        assertEquals("1 h 00 min", EnergyMath.format(3599.0, "s"))
        assertEquals("1 h 30 min", EnergyMath.format(5400.0, "s"))
        assertEquals("24 h 00 min", EnergyMath.format(86_400.0, "s"))
    }

    @Test fun eachOtherUnitHasItsOwnDecimalsAndAnUnknownUnitIsWrittenAfterTheFigure() {
        assertEquals("21.5 °C", EnergyMath.format(21.5, "C"))
        assertEquals("2.00", EnergyMath.format(2.0, "n"))
        assertEquals("12.3 %", EnergyMath.format(12.34, "%"))
        assertEquals("52.13 V", EnergyMath.format(52.126, "V"))
        assertEquals("12 mV", EnergyMath.format(12.4, "mV"))
        assertEquals("0.0 A", EnergyMath.format(0.0, "A"))
        assertEquals("2.0 widgets", EnergyMath.format(2.0, "widgets"))
        assertEquals("2.0 ", EnergyMath.format(2.0, ""))
    }

    @Test fun theFiguresAreWrittenWithADotWhateverTheLanguageOfThePhone() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertEquals("1.50 kWh", EnergyMath.format(1500.0, "Wh"))
            assertEquals("12.3 %", EnergyMath.format(12.34, "%"))
            assertEquals("3.30 V", EnergyMath.format(3.3, "V"))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test fun theChangeAgainstTheBeforeNeedsBothFiguresAndAnythingToCompare() {
        assertEquals(-50, EnergyMath.changePct(50.0, 100.0))
        assertEquals(1, EnergyMath.changePct(101.0, 100.0))
        assertEquals(-100, EnergyMath.changePct(0.0, 100.0))
        assertEquals(-67, EnergyMath.changePct(1.0, 3.0))
        assertEquals(50, EnergyMath.changePct(-50.0, -100.0))
        assertEquals(0, EnergyMath.changePct(100.0, 100.0))
        assertNull(EnergyMath.changePct(5.0, null))
        assertNull(EnergyMath.changePct(null, null))
        assertNull(EnergyMath.changePct(0.0, 0.0))
    }

    @Test fun aKindThatIsNotKnownDrawsNothingAndNoPeriodsKeepTheLineInTheMiddle() {
        val unknown = EnergyMath.layout("weird", listOf(bucket(mapOf("charge_wh" to 5.0))), 100f, 60f)
        assertEquals(30f, unknown.zero, 0.001f)
        assertEquals(0.0, unknown.max, 0.001)
        assertTrue(unknown.bars.isEmpty())
        val none = EnergyMath.layout("battery", emptyList(), 100f, 80f)
        assertEquals(40f, none.zero, 0.001f)
        assertEquals(0.0, none.max, 0.001)
        assertTrue(none.bars.isEmpty())
    }

    @Test fun negativeAndZeroFiguresDrawNoSegmentButTheBarKeepsItsSlot() {
        val layout = EnergyMath.layout("battery", listOf(bucket(mapOf("discharge_wh" to -5.0, "charge_wh" to 0.0))), 100f, 80f)
        assertEquals(40f, layout.zero, 0.001f)
        assertEquals(1, layout.bars.size)
        assertTrue(layout.bars[0].segments.isEmpty())
        assertEquals(10f, layout.bars[0].x, 0.001f)
        assertEquals(80f, layout.bars[0].width, 0.001f)
        val thin = EnergyMath.layout("battery", listOf(bucket(emptyMap())), 0f, 80f)
        assertEquals(1f, thin.bars[0].width, 0.001f)
    }

    @Test fun theInverterStacksThreeSourcesAboveTheLineAndTwoUsesBelowIt() {
        val layout = EnergyMath.layout("inverter", listOf(bucket(mapOf("pv_wh" to 30.0, "grid_import_est_wh" to 10.0, "load_wh" to 20.0, "battery_charge_wh" to 20.0))), 100f, 80f)
        assertEquals(40f, layout.zero, 0.001f)
        assertEquals(40.0, layout.max, 0.001)
        val segments = layout.bars[0].segments
        assertEquals(listOf("pv_wh", "grid_import_est_wh", "load_wh", "battery_charge_wh"), segments.map { it.key })
        assertEquals(listOf(10f, 0f, 40f, 60f), segments.map { it.y })
        assertEquals(listOf(30f, 10f, 20f, 20f), segments.map { it.height })
        assertEquals(0xFFFFB020, segments[0].color)
        assertEquals(0xFF9B8CFF, segments[1].color)
    }

    @Test fun theScaleFollowsTheBiggestSideOfEveryPeriod() {
        val layout = EnergyMath.layout("grid", listOf(bucket(mapOf("import_wh" to 100.0)), bucket(mapOf("export_wh" to 300.0))), 200f, 200f)
        assertEquals(50f, layout.zero, 0.001f)
        assertEquals(300.0, layout.max, 0.001)
        assertEquals(0f, layout.bars[0].segments.first().y, 0.001f)
        assertEquals(50f, layout.bars[0].segments.first().height, 0.001f)
        assertEquals(50f, layout.bars[1].segments.first().y, 0.001f)
        assertEquals(150f, layout.bars[1].segments.first().height, 0.001f)
        assertEquals(110f, layout.bars[1].x, 0.001f)
    }

    @Test fun theStepsOfTheOtherRangesNeverGoPastTheRange() {
        fun steps(id: String) = EnergyMath.stepsFor(EnergyMath.RANGES.first { it.id == id })
        assertEquals(listOf("1h", "6h"), steps("6h"))
        assertEquals(listOf("1h", "6h", "24h"), steps("24h"))
        assertEquals(listOf("1h", "6h", "24h", "7d"), steps("7d"))
        assertEquals(listOf("1h", "6h", "24h", "7d", "month"), steps("30d"))
        assertEquals(listOf("1h", "6h", "24h", "7d", "30d", "1y"), EnergyMath.RANGES.map { it.id })
    }

    @Test fun everyBarFigureIsOneOfTheFiguresOfItsKindAndEveryFigureHasWords() {
        for ((kind, sides) in EnergyMath.BARS) {
            val known = EnergyMath.FIELDS.getValue(kind).map { it.first }.toSet()
            assertFalse(kind, known.isEmpty())
            for ((key, _) in sides.first + sides.second) assertTrue("$kind $key", key in known)
        }
        val keys = EnergyMath.EXTRAS.map { it.first } + EnergyMath.FIELDS.values.flatMap { list -> list.map { it.first } }
        for (key in keys) assertNotEquals(key, key, EnergyMath.fieldLabel(key))
        assertEquals("something_new", EnergyMath.fieldLabel("something_new"))
    }

    @Test fun theLabelsOfAnUnknownRangeStepKindOrBasisFallBackToTheLastOrNothing() {
        assertEquals("Último año", EnergyMath.rangeLabel("1y"))
        assertEquals("Último año", EnergyMath.rangeLabel("zzz"))
        assertEquals("Por semana", EnergyMath.stepLabel("7d"))
        assertEquals("Por mes", EnergyMath.stepLabel("zzz"))
        assertEquals("Todos los contadores de red", EnergyMath.totalLabel("grid"))
        assertEquals("Todos los contadores de red", EnergyMath.totalLabel("weird"))
        assertEquals("estimado", EnergyMath.basisLabel("estimated"))
        assertNull(EnergyMath.basisLabel("something_new"))
        assertNull(EnergyMath.basisLabel(null))
    }

    @Test fun aChoiceIsNamedByItsDeclaredNameOrFallsBackToItsId() {
        val subjects = listOf(EnergySubject("grid", "m1", ""), EnergySubject("grid", "m2", "Meter"))
        assertEquals("Todos los contadores de red", EnergyMath.choiceLabel("grid", "total", subjects, null))
        assertEquals("Inversores sin asignar", EnergyMath.choiceLabel("grid", "@unassigned", subjects, null))
        assertEquals("Baterías sin asignar", EnergyMath.choiceLabel("battery", "@unassigned", subjects, null))
        assertEquals("Grupo: casa", EnergyMath.choiceLabel("battery", "@casa", subjects, null))
        assertEquals("Inversor: inv", EnergyMath.choiceLabel("inverter", "@inv", subjects, null))
        assertEquals("m1", EnergyMath.choiceLabel("grid", "m1", subjects, null))
        assertEquals("Meter", EnergyMath.choiceLabel("grid", "m2", subjects, null))
        assertEquals("m2", EnergyMath.choiceLabel("battery", "m2", subjects, null))
        assertEquals("nobody", EnergyMath.choiceLabel("grid", "nobody", subjects, null))
    }

    @Test fun theSelectorOffersTheKindsInItsOwnOrderAndLeavesOutTheOnesWithoutSources() {
        val subjects = listOf(EnergySubject("grid", "m", ""), EnergySubject("battery", "b2", ""), EnergySubject("battery", "b1", ""))
        val choices = EnergyMath.choices(subjects)
        assertEquals(listOf("battery:total", "battery:b2", "battery:b1", "grid:total", "grid:m"), choices.map { it.first })
        assertEquals(listOf("battery", "battery", "battery", "grid", "grid"), choices.map { it.second })
        assertEquals(listOf("total", "b2", "b1", "total", "m"), choices.map { it.third })
        assertTrue(EnergyMath.choices(emptyList()).isEmpty())
    }

    @Test fun aSubjectNeedsAKnownKindAndAnIdAndKeepsTheOrderOfTheServer() {
        val root = JSONObject("""{"subjects":[{"kind":"grid","id":"z"},{"kind":"Battery","id":"b"},{"kind":"battery","id":"   "},{"kind":"battery"},{"id":"x"},7,null,"text",{"kind":"battery","id":"a","name":"A"},{"kind":"grid","id":"z"}]}""")
        assertEquals(listOf(EnergySubject("grid", "z", ""), EnergySubject("battery", "a", "A"), EnergySubject("grid", "z", "")), EnergyParser.subjects(root))
        assertTrue(EnergyParser.subjects(JSONObject("{}")).isEmpty())
        assertTrue(EnergyParser.subjects(JSONObject("""{"subjects":{"kind":"grid","id":"z"}}""")).isEmpty())
        assertTrue(EnergyParser.subjects(JSONObject("""{"subjects":[]}""")).isEmpty())
    }

    @Test fun aFigureThatIsNotANumberIsMissingButKeepsItsPlace() {
        val root = JSONObject("""{"kind":"grid","totals":{"a":"5","b":true,"c":{"x":1},"d":[1],"e":7,"f":null,"g":-2.5},"buckets":[]}""")
        val totals = EnergyParser.answer(root)!!.series.totals
        assertEquals(setOf("a", "b", "c", "d", "e", "f", "g"), totals.keys)
        assertEquals(mapOf("a" to null, "b" to null, "c" to null, "d" to null, "e" to 7.0, "f" to null, "g" to -2.5), totals)
    }

    @Test fun anAnswerNeedsAKnownKindAndAListOfPeriods() {
        assertNull(EnergyParser.answer(JSONObject("""{"buckets":[]}""")))
        assertNull(EnergyParser.answer(JSONObject("""{"kind":"Battery","buckets":[]}""")))
        assertNull(EnergyParser.answer(JSONObject("""{"kind":"grid","buckets":{"start":"a"}}""")))
        assertNull(EnergyParser.answer(JSONObject("""{"kind":"grid","buckets":"none"}""")))
        assertNull(EnergyParser.answer(JSONObject("{}")))
        val empty = EnergyParser.answer(JSONObject("""{"kind":"inverter","buckets":[]}"""))!!
        assertEquals("", empty.subject)
        assertEquals("", empty.step)
        assertTrue(empty.basis.isEmpty())
        assertTrue(empty.extras.isEmpty())
        assertTrue(empty.series.totals.isEmpty())
        assertTrue(empty.series.buckets.isEmpty())
        assertEquals(0.0, empty.series.coveragePct, 0.0)
        assertFalse(empty.series.partial)
        assertNull(empty.previous)
    }

    @Test fun aPeriodWithoutAStartIsDroppedAndTheMissingFieldsTakeTheirDefaults() {
        val root = JSONObject("""{"kind":"battery","buckets":[1,null,"x",{"start":""},{"start":"   "},{"end":"e"},{"start":"2030-01-01T00:00:00.000Z"},{"start":"s2","end":"e2","coverage_pct":"abc","partial":true,"values":{"charge_wh":3}}]}""")
        val buckets = EnergyParser.answer(root)!!.series.buckets
        assertEquals(listOf("2030-01-01T00:00:00.000Z", "s2"), buckets.map { it.start })
        assertEquals("", buckets[0].end)
        assertEquals(0.0, buckets[0].coveragePct, 0.0)
        assertFalse(buckets[0].partial)
        assertTrue(buckets[0].values.isEmpty())
        assertEquals("e2", buckets[1].end)
        assertEquals(0.0, buckets[1].coveragePct, 0.0)
        assertTrue(buckets[1].partial)
        assertEquals(mapOf("charge_wh" to 3.0), buckets[1].values)
    }

    @Test fun thePreviousPeriodIsOnlyKeptWhenItIsAnObjectWithAListOfPeriods() {
        assertNull(EnergyParser.answer(JSONObject("""{"kind":"grid","buckets":[],"previous":{}}"""))!!.previous)
        assertNull(EnergyParser.answer(JSONObject("""{"kind":"grid","buckets":[],"previous":"none"}"""))!!.previous)
        assertNull(EnergyParser.answer(JSONObject("""{"kind":"grid","buckets":[],"previous":null}"""))!!.previous)
        assertNull(EnergyParser.answer(JSONObject("""{"kind":"grid","buckets":[],"previous":{"buckets":"x"}}"""))!!.previous)
        val kept = EnergyParser.answer(JSONObject("""{"kind":"grid","buckets":[],"previous":{"from":"a","to":"b","coverage_pct":40,"buckets":[]}}"""))!!.previous
        assertNotNull(kept)
        assertEquals("a", kept!!.from)
        assertEquals(40.0, kept.coveragePct, 0.0)
    }

    @Test fun theBasisIsAMapOfTextsAndAnythingElseIsEmpty() {
        assertEquals(mapOf("import_wh" to "device_counter", "export_wh" to "estimated"), EnergyParser.answer(JSONObject("""{"kind":"grid","buckets":[],"basis":{"import_wh":"device_counter","export_wh":"estimated"}}"""))!!.basis)
        assertTrue(EnergyParser.answer(JSONObject("""{"kind":"grid","buckets":[],"basis":["a"]}"""))!!.basis.isEmpty())
        assertTrue(EnergyParser.answer(JSONObject("""{"kind":"grid","buckets":[],"basis":"integrated"}"""))!!.basis.isEmpty())
    }
}
