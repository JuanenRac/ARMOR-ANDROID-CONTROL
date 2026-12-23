// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/SolarDayGapTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
package es.electrohobby3d.armor

import es.electrohobby3d.armor.model.DayGap
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where today's widest gap came from and what was left out of it. */
class SolarDayGapTest {
    private val day = JSONObject(
        """{"bank":{"at":1893492000000,"low":{"module":1,"cell":3,"v":3.1},"high":{"module":2,"cell":7,"v":3.35}},
            "discarded":[{"at":1893492000000,"module":2,"cell":4,"v":9.9,"reason":"range"},{"at":1893492060000,"module":1,"delta_v":0.25,"reason":"unconfirmed"}]}""")

    @Test fun theWidestGapNamesBothEnds() {
        val line = DayGap.widestLine(DayGap.parse(day).widest!!)
        assertTrue(line.contains("3.100 V"))
        assertTrue(line.contains("3.350 V"))
        assertTrue(line.contains("7"))
    }

    @Test fun eachReadingLeftOutSaysWhyAndOnlyWhatItCarries() {
        val note = DayGap.parse(day)
        assertEquals(2, note.leftOut.size)
        assertTrue(DayGap.leftOutLine(note.leftOut[0]).contains("9.900 V"))
        assertNull(note.leftOut[1].cell)
        assertTrue(DayGap.leftOutLine(note.leftOut[1]).contains("250 mV"))
    }

    @Test fun aServerThatSaysNothingGivesNothing() {
        val note = DayGap.parse(JSONObject("""{"bank_delta_v":0.1,"bank":{"at":1,"low":{"module":1}}}"""))
        assertNull(note.widest)
        assertTrue(note.leftOut.isEmpty())
    }
}
