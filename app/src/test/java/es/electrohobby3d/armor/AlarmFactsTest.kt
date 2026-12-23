// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/AlarmFactsTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the facts an alarm carries, with the label each has in the table every client shares.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import es.electrohobby3d.armor.model.DeviceParser
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AlarmFactsTest {
    private val languages = listOf("en", "es", "de", "fr", "it", "ja", "zh", "pt")
    private val asset = File("src/main/assets/alarm_facts.json")
    private val common = File("../../ARMOR-COMMON/src/armor_common/alarm_facts.json")
    private val table get() = AlarmFacts.parse(asset.readText(Charsets.UTF_8))

    @After fun reset() { AlarmFacts.use(emptyMap()); Tr.useTable("es", emptyMap()) }

    private fun alarm(detail: String) = DeviceParser.alarm(JSONObject("""{"id":"a1","source":{"type":"alarm","id":"mode_panel"},"severity":"high","code":"mode_panel_sync_failed","raised_at":"2026-01-01T00:00:00.000Z","detail":$detail}"""))!!

    @Test fun `every fact has its label in the eight languages`() {
        assertTrue(table.size >= 50)
        for ((key, labels) in table) for (language in languages) assertTrue("$key in $language", !labels[language].isNullOrBlank())
    }

    @Test fun `the copy in the assets is the table of ARMOR-COMMON`() {
        if (!common.isFile) {
            assertTrue("ARMOR-COMMON must be next to this repository when ARMOR_REQUIRE_SIBLINGS is set", System.getenv("ARMOR_REQUIRE_SIBLINGS").isNullOrEmpty())
            return
        }
        assertEquals(common.readText(Charsets.UTF_8).replace("\r\n", "\n"), asset.readText(Charsets.UTF_8).replace("\r\n", "\n"))
    }

    @Test fun `the facts of a panel that does not confirm the arming mode come with their labels in order`() {
        AlarmFacts.use(table)
        val a = alarm("""{"by":"voice","panel_answers":"nodeA: timeout","panels":"nodeA, nodeB","panel_profile":"away","arming_mode":"away"}""")
        val rows = AlarmFacts.rows(a.detail, "pt")
        assertEquals(listOf("arming_mode", "panel_profile", "panels", "panel_answers", "by"), rows.map { it.key })
        assertEquals(listOf("Modo de armamento escolhido", "Perfil pedido às centrais", "Centrais que não confirmaram", "O que cada central respondeu", "Escolhido por"), rows.map { it.label })
        assertEquals("Modo de armado elegido", AlarmFacts.rows(a.detail, "es").first().label)
        assertEquals(listOf("away", "away", "nodeA, nodeB", "nodeA: timeout", "voice"), rows.map { it.value })
        assertTrue(rows.all { it.known })
    }

    @Test fun `a label comes in the language asked and English when that language lacks it`() {
        AlarmFacts.use(mapOf("ip" to mapOf("en" to "Address (IP)", "de" to "Adresse (IP)")))
        assertEquals("Adresse (IP)", AlarmFacts.label("ip", "de"))
        assertEquals("Address (IP)", AlarmFacts.label("ip", "ja"))
        assertEquals(null, AlarmFacts.label("not_a_fact", "en"))
    }

    @Test fun `a fact the table does not know is shown as it came and no fact is lost`() {
        AlarmFacts.use(table)
        val a = alarm("""{"zzz_new":"x","ip":"10.0.0.2","list":[1,2],"nested":{"a":1},"nothing":null,"count":3,"ratio":2.5,"flag":true}""")
        assertEquals(8, a.detail.size)
        val rows = AlarmFacts.rows(a.detail, "en")
        assertEquals(8, rows.size)
        assertEquals("ip", rows.first().key)
        val unknown = rows.filter { !it.known }.associate { it.key to it.label }
        assertEquals(setOf("zzz_new", "list", "nested", "nothing", "count", "ratio", "flag"), unknown.keys)
        assertTrue(unknown.all { it.key == it.value })
        assertEquals("[1,2]", rows.first { it.key == "list" }.value)
        assertEquals("3", rows.first { it.key == "count" }.value)
        assertEquals("2.5", rows.first { it.key == "ratio" }.value)
    }

    @Test fun `with no table every fact is still listed with its key`() {
        AlarmFacts.use(emptyMap())
        val rows = AlarmFacts.rows(alarm("""{"device":"cam1","port":22}""").detail, "en")
        assertEquals(listOf("device" to "cam1", "port" to "22"), rows.map { it.label to it.value })
        assertFalse(rows.any { it.known })
    }

    @Test fun `yes and no, the units and the dates are told as a person reads them`() {
        Tr.useTable("en", mapOf("sí" to "yes", "no" to "no"))
        assertEquals("yes", AlarmFacts.value("online", true))
        assertEquals("no", AlarmFacts.value("risky", false))
        assertEquals("12 ms", AlarmFacts.value("latency_ms", 12.0))
        assertEquals("5 %", AlarmFacts.value("loss_percent", 5))
        assertEquals("not a date", AlarmFacts.value("since", "not a date"))
        assertEquals(Friendly.dayAndClock("2026-01-01T10:00:00Z"), AlarmFacts.value("opened_at", "2026-01-01T10:00:00Z"))
    }

    @Test fun `an alarm without details has an empty list and keeps being an alarm`() {
        val a = DeviceParser.alarm(JSONObject("""{"id":"a2","source":{"type":"device","id":"d1"},"severity":"critical","code":"smoke","raised_at":"x"}"""))!!
        assertNotNull(a)
        assertTrue(a.detail.isEmpty())
        assertTrue(AlarmFacts.rows(a.detail, "en").isEmpty())
    }

    @Test fun `the help of every alarm code is in the shared table in the eight languages`() {
        val help = AlarmFacts.parseHelp(asset.readText(Charsets.UTF_8))
        assertTrue(help.size >= 59)
        for ((code, words) in help) for (language in languages) assertTrue("$code in $language", !words[language].isNullOrBlank())
        assertTrue(help.containsKey("solar_battery_low"))
        // not only the solar ones: the alarms of the house, the network, the panels and the nodes tell what they mean too, in two lines (what it means, what to check)
        for (code in listOf("smoke", "co", "gas", "water_leak", "panic", "intrusion", "door_open", "duress_disarm", "network_internet_down", "alarm_offline", "node_down", "mode_panel_sync_failed")) {
            val words = help[code]
            assertTrue("$code has help", words != null)
            for (language in languages) assertEquals("$code in $language", 2, words!![language]!!.split("\n").size)
        }
    }

    @Test fun `the detail of an alarm shows the help of its code in the language of the person, English when it lacks it, and nothing when the code has none`() {
        AlarmFacts.use(emptyMap(), mapOf("solar_battery_low" to mapOf("en" to "Means: low", "pt" to "Significa: baixa"), "smoke" to mapOf("es" to "Humo")))
        assertEquals("Significa: baixa", AlarmFacts.help("solar_battery_low", "pt"))
        assertEquals("Means: low", AlarmFacts.help("solar_battery_low", "de"))
        assertEquals(null, AlarmFacts.help("smoke", "de"))
        assertEquals(null, AlarmFacts.help("no_such_code", "en"))
        AlarmFacts.use(emptyMap())
        assertEquals(null, AlarmFacts.help("solar_battery_low", "en"))
    }

    @Test fun `the mark of a false alarm is read, and an alarm nobody marked has none`() {
        val marked = DeviceParser.alarm(JSONObject("""{"id":"a3","source":{"type":"device","id":"d1"},"severity":"high","code":"door_open","raised_at":"x","false_alarm":true,"false_alarm_by":"ana"}"""))!!
        val denied = DeviceParser.alarm(JSONObject("""{"id":"a4","source":{"type":"device","id":"d1"},"severity":"high","code":"door_open","raised_at":"x","false_alarm":false}"""))!!
        val silent = DeviceParser.alarm(JSONObject("""{"id":"a5","source":{"type":"device","id":"d1"},"severity":"high","code":"door_open","raised_at":"x"}"""))!!
        assertEquals(true, marked.falseAlarm)
        assertEquals(false, denied.falseAlarm)
        assertEquals(null, silent.falseAlarm)
    }
}
