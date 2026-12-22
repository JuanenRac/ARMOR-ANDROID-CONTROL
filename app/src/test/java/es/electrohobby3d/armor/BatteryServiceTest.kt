// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/BatteryServiceTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
package es.electrohobby3d.armor

import es.electrohobby3d.armor.model.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The battery service mode of the phone: the phases of the shared table, the two stickers, the warnings, the rules of a new battery, the book, the orders and the move between groups. */
class BatteryServiceTest {
    private fun resource(name: String) = JSONObject(File("src/test/resources/$name").readText(Charsets.UTF_8))
    private fun group(vararg serials: String?, node: String = "solar-1", device: String = "battery-1", brand: String = "pylontech") =
        ServiceGroup(node, device, device, brand, serials.mapIndexed { i, s -> ServiceModule(i + 1, s, 51.2) }, false)
    private val eight = group("S1", "S2", "S3", "S4", "S5", "S6", "S7", "S8")

    // ---- the phases: the table of the shared contract ----

    @Test fun thePhasesAreTheTableOfTheSharedContract() {
        val table = resource("service_phases.json")
        assertEquals(table.getJSONArray("phases").let { a -> (0 until a.length()).map { a.getString(it) } }, ServicePhases.ALL)
        val transitions = table.getJSONObject("transitions")
        for (phase in ServicePhases.ALL) {
            val want = transitions.getJSONArray(phase).let { a -> (0 until a.length()).map { a.getString(it) } }
            assertEquals(phase, want, ServicePhases.TRANSITIONS.getValue(phase))
        }
        val cases = table.getJSONObject("cases")
        assertEquals(cases.length(), ServicePhases.ALL_CASES.size)
        for (case in ServicePhases.ALL_CASES) {
            val c = cases.getJSONObject(case)
            assertEquals(case, c.getJSONArray("path").let { a -> (0 until a.length()).map { a.getString(it) } }, ServicePhases.CASE_PATH.getValue(case))
            assertEquals(case, c.getJSONArray("outcomes").let { a -> (0 until a.length()).map { a.getString(it) } }, ServicePhases.CASE_OUTCOMES.getValue(case))
        }
        val questions = table.getJSONObject("questions")
        for (q in questions.keys()) assertEquals(q, questions.getJSONObject(q).getJSONArray("answers").let { a -> (0 until a.length()).map { a.getString(it) } }, ServicePhases.QUESTION_ANSWERS.getValue(q))
        assertEquals(questions.length(), ServicePhases.QUESTION_ANSWERS.size)
    }

    @Test fun theCopyOfThePhasesIsTheOneOfCommonWhenItIsNextToThisRepository() {
        val common = File("../../ARMOR-COMMON/src/armor_common/service_phases.json")
        if (!common.isFile) { assertTrue(System.getenv("ARMOR_REQUIRE_SIBLINGS").isNullOrEmpty()); return }
        assertEquals(common.readText(Charsets.UTF_8).replace("\r\n", "\n"), File("src/test/resources/service_phases.json").readText(Charsets.UTF_8).replace("\r\n", "\n"))
    }

    @Test fun everyCaseWalksAValidPathAndTheFinalPhasesHaveNoExit() {
        for ((case, path) in ServicePhases.CASE_PATH) path.zipWithNext().forEach { (from, to) -> assertTrue("$case $from -> $to", to in ServicePhases.TRANSITIONS.getValue(from)) }
        assertTrue(ServicePhases.TRANSITIONS.getValue("closed").isEmpty() && ServicePhases.TRANSITIONS.getValue("cancelled").isEmpty())
        assertFalse(ServicePhases.isOpen("closed")); assertTrue(ServicePhases.isOpen("verifying"))
    }

    @Test fun theStepTheCaseTakesNextAndTheOnesThePersonMayChoose() {
        assertEquals("group_off", ServicePhases.expectedStep("short", "preparing"))
        assertEquals("removed", ServicePhases.expectedStep("short", "group_off"))
        assertEquals("group_on", ServicePhases.expectedStep("short", "removed"))
        assertEquals("rewired", ServicePhases.expectedStep("long", "removed"))
        assertNull(ServicePhases.expectedStep("short", "verifying"))
        assertNull(ServicePhases.expectedStep("swap", "awaiting_answer"))
        assertNull(ServicePhases.expectedStep("short", "closed"))
        assertEquals(listOf("rewired", "group_on"), ServicePhases.nextSteps("removed"))
        assertEquals(listOf("group_off"), ServicePhases.nextSteps("preparing"))
        assertEquals(Pair(0, 6), ServicePhases.progress("short", "preparing"))
        assertEquals(Pair(5, 6), ServicePhases.progress("short", "closed"))
        assertEquals(Pair(6, 7), ServicePhases.progress("swap", "closed"))
    }

    @Test fun theQuestionsOfTheNodeAllowOnlyTheirAnswersAndAnOperatorCannotLeaveABatteryRetired() {
        assertEquals(listOf("keep_waiting", "leave_retired"), ServiceRules.answersAllowed("overdue", true))
        assertEquals(listOf("keep_waiting"), ServiceRules.answersAllowed("overdue", false))
        assertEquals(listOf("new_battery", "missing_battery", "check_cable"), ServiceRules.answersAllowed("serial_new", false))
        assertTrue(ServiceRules.answersAllowed("none", true).isEmpty())
        assertEquals(listOf("check_cable"), ServiceRules.answersAllowed("serial_conflict", false))
        assertEquals(listOf("short", "add"), ServiceRules.casesFor(false))
        assertEquals(ServicePhases.CASES + "move_out", ServiceRules.casesFor(true))
    }

    // ---- the two stickers ----

    @Test fun theStickerOfABatteryIsWrittenAndReadAsTheScreenAndTheOtherClientsDoIt() {
        val vectors = resource("battery_code_vectors.json")
        val encode = vectors.getJSONArray("encode")
        for (i in 0 until encode.length()) {
            val v = encode.getJSONObject(i)
            assertEquals(v.getString("code"), ServiceCodes.encodeBattery(v.getString("brand"), v.getString("serial")))
            assertEquals(Scanned.Battery(v.getString("brand"), v.getString("serial")), ServiceCodes.decodeBattery(v.getString("code")))
        }
        val decode = vectors.getJSONArray("decode")
        for (i in 0 until decode.length()) { val v = decode.getJSONObject(i); assertEquals(Scanned.Battery(v.getString("brand"), v.getString("serial")), ServiceCodes.decodeBattery(v.getString("code"))) }
        val reject = vectors.getJSONArray("reject")
        for (i in 0 until reject.length()) assertNull(reject.getString(i), ServiceCodes.decodeBattery(reject.getString(i)))
        val ids = vectors.getJSONArray("brand_id")
        for (i in 0 until ids.length()) assertEquals(ids.getJSONObject(i).getString("brand"), ServiceCodes.brandId(ids.getJSONObject(i).getString("maker")))
    }

    @Test fun theStickerOfASlotIsTheNodeTheGroupAndThePositionAndNothingElse() {
        assertEquals("ARMOR-SLOT:solar-1:battery-1:4", ServiceCodes.encodeSlot("solar-1", "battery-1", 4))
        assertEquals(Scanned.Slot("solar-1", "battery-1", 4), ServiceCodes.decodeSlot("ARMOR-SLOT:solar-1:battery-1:4"))
        assertEquals(Scanned.Slot("n", "d", 16), ServiceCodes.decodeSlot(ServiceCodes.encodeSlot("n", "d", 16)))
        for (bad in listOf("", "ARMOR-BAT:pylontech:PPT1", "ARMOR-SLOT:", "ARMOR-SLOT:solar-1:battery-1", "ARMOR-SLOT:solar-1:battery-1:0", "ARMOR-SLOT:solar-1:battery-1:17", "ARMOR-SLOT:solar-1:battery-1:04",
            "ARMOR-SLOT:solar-1:battery-1:4:5", "ARMOR-SLOT:Solar-1:battery-1:4", "ARMOR-SLOT:solar-1:battery-1:-1", "ARMOR-SLOT:solar-1:battery-1:٤", "armor-slot:solar-1:battery-1:4", " ARMOR-SLOT:solar-1:battery-1:4"))
            assertNull(bad, ServiceCodes.decodeSlot(bad))
        assertNull(ServiceCodes.encodeSlot("Solar", "d", 1)); assertNull(ServiceCodes.encodeSlot("n", "d", 0)); assertNull(ServiceCodes.encodeSlot("n", "d", 17))
        assertNull(ServiceCodes.decodeSlot(null)); assertNull(ServiceCodes.decodeBattery(null))
    }

    @Test fun aScannedTextIsTellApartAndOtherCodesAreNotEitherSticker() {
        assertTrue(ServiceCodes.classify("ARMOR-BAT:pylontech:PPT1") is Scanned.Battery)
        assertTrue(ServiceCodes.classify("ARMOR-SLOT:solar-1:battery-1:2") is Scanned.Slot)
        assertEquals(Scanned.Other, ServiceCodes.classify("https://example.org"))
        assertEquals(Scanned.Other, ServiceCodes.classify(null))
        assertNull(ServiceCodes.encodeBattery("", "x")); assertNull(ServiceCodes.encodeBattery("a", "x".repeat(65)))
    }

    // ---- what the person is told, and what is checked ----

    @Test fun takingTheMasterAwayTakesTheCommunicationOfTheWholeGroup() {
        val effect = ServiceRules.chainEffect(eight, 1, "short")
        assertTrue("master_removal" in effect.warnings)
        assertFalse("chain_cut" in effect.warnings)
        assertEquals(1, effect.blindFrom); assertEquals(8, effect.blindTo); assertEquals(8, effect.blindCount)
    }

    @Test fun aModuleOfTheMiddleCutsTheChainFromItAndABridgeIsPossible() {
        val effect = ServiceRules.chainEffect(eight, 4, "long")
        assertEquals(listOf("current_flowing", "power_cycle_required", "chain_cut", "bridge_possible", "voltage_check_needed"), effect.warnings)
        assertEquals(4, effect.blindFrom); assertEquals(8, effect.blindTo); assertEquals(5, effect.blindCount)
    }

    @Test fun theLastModuleCutsNothingAndAddingACutsNothingEither() {
        val last = ServiceRules.chainEffect(eight, 8, "short")
        assertNull(last.blindFrom); assertEquals(0, last.blindCount); assertFalse("chain_cut" in last.warnings)
        val add = ServiceRules.chainEffect(eight, 4, "add")
        assertNull(add.blindFrom); assertFalse("master_removal" in add.warnings); assertFalse("bridge_possible" in add.warnings)
        assertTrue("voltage_check_needed" in add.warnings)
    }

    @Test fun theStickersOfTheSlotAndOfTheBatteryAreComparedWithWhatWasChosenAndNothingBlocks() {
        val ok = ServiceRules.checkRemoval("solar-1", "battery-1", 4, "S4", "pylontech", Scanned.Slot("solar-1", "battery-1", 4), Scanned.Battery("pylontech", "s4"))
        assertTrue(ok.isEmpty())
        assertEquals(listOf("slot_other_group"), ServiceRules.checkRemoval("solar-1", "battery-1", 4, null, null, Scanned.Slot("solar-2", "battery-1", 4), null))
        assertEquals(listOf("slot_other_position"), ServiceRules.checkRemoval("solar-1", "battery-1", 4, null, null, Scanned.Slot("solar-1", "battery-1", 5), null))
        assertEquals(listOf("battery_other_serial"), ServiceRules.checkRemoval("solar-1", "battery-1", 4, "S4", "pylontech", null, Scanned.Battery("pylontech", "S9")))
        assertEquals(listOf("battery_other_brand"), ServiceRules.checkRemoval("solar-1", "battery-1", 4, "S4", "pylontech", null, Scanned.Battery("jk", "S4")))
        assertTrue(ServiceRules.checkRemoval("solar-1", "battery-1", 4, "S4", "unknown", null, Scanned.Battery("jk", "S4")).isEmpty())
    }

    // ---- the new battery: its sticker, never typed; two with the same serial, none registered ----

    @Test fun aNewBatteryNeedsItsStickerRead() {
        assertEquals("no_scan", ServiceRules.newBatteryReady(null, emptyList()).reason)
        assertEquals("not_battery", ServiceRules.newBatteryReady(Scanned.Slot("n", "d", 1), emptyList()).reason)
        assertEquals("not_battery", ServiceRules.newBatteryReady(Scanned.Other, emptyList()).reason)
        val ready = ServiceRules.newBatteryReady(Scanned.Battery("pylontech", "PPTNEW1"), listOf("S1", "S2"))
        assertTrue(ready.ok); assertEquals("PPTNEW1", ready.serial)
        assertEquals("unsendable", ServiceRules.newBatteryReady(Scanned.Battery("pylontech", "x".repeat(25)), emptyList()).reason)
    }

    @Test fun twoBatteriesWithTheSameSerialAreAConflictAndNoneIsRegistered() {
        assertEquals("already_in_group", ServiceRules.newBatteryReady(Scanned.Battery("pylontech", "s1"), listOf("S1")).reason)
        val other = ServiceRules.newBatteryReady(Scanned.Battery("pylontech", "PPTBH1"), listOf("S1"), listOf("pptbh1"))
        assertFalse(other.ok); assertEquals("serial_conflict", other.reason); assertNull(other.serial)
    }

    @Test fun theSerialsInUseAreThoseOfTheGroupsAndOfTheBookExceptRetiredOnesAndTheOneBeingMoved() {
        val book = listOf(
            BookEntry("B1", null, null, "installed", null, null, null, null, null, emptyList()),
            BookEntry("B2", null, null, "retired", null, null, null, null, null, emptyList()),
            BookEntry("B3", null, null, "in_service", null, null, null, null, null, emptyList()),
        )
        val use = ServiceRules.serialsInUse(listOf(group("S1", null, "S3")), book)
        assertEquals(setOf("S1", "S3", "B1", "B3"), use)
        assertEquals(setOf("S3", "B1", "B3"), ServiceRules.serialsInUse(listOf(group("S1", null, "S3")), book, except = "s1"))
    }

    @Test fun aBatteryWithoutASerialGetsTheOwnersKeyWithTheReservedPrefix() {
        val key = ServiceRules.syntheticKey("Ant bank 1")
        assertEquals("SYN-Ant-bank-1", key)
        assertTrue(ServiceRules.isSynthetic(key!!))
        assertNull(ServiceRules.syntheticKey("   ")); assertNull(ServiceRules.syntheticKey("x".repeat(30)))
        assertFalse(ServiceRules.isSynthetic("PPTBH02200417068"))
    }

    @Test fun theReservedPrefixIsForTheOwnersKeysOnlyInAnyCase() {
        assertTrue(ServiceRules.serialSendable("SYN-ANT1"))
        assertFalse(ServiceRules.serialSendable("syn-ant1")); assertFalse(ServiceRules.serialSendable("Syn-1")); assertFalse(ServiceRules.serialSendable("SYN-"))
        assertTrue(ServiceRules.serialSendable("SYNTH1")); assertTrue(ServiceRules.serialSendable("PPTBH02200417068"))
        assertTrue(ServiceRules.isReserved("syn-x")); assertFalse(ServiceRules.isReserved("SYNx"))
        assertEquals("unsendable", ServiceRules.newBatteryReady(Scanned.Battery("ant", "syn-1"), emptyList()).reason)
        assertTrue(ServiceRules.newBatteryReady(Scanned.Battery("ant", "SYN-1"), emptyList()).ok)
    }

    // ---- time and reminders ----

    @Test fun theDurationIsWrittenShort() {
        assertEquals("45 s", ServiceRules.durationText(45)); assertEquals("12 min", ServiceRules.durationText(720)); assertEquals("1 h 05 min", ServiceRules.durationText(3900)); assertEquals("2 d 3 h", ServiceRules.durationText(2 * 86400L + 3 * 3600))
        assertEquals("0 s", ServiceRules.durationText(-5))
    }

    private fun session(phase: String = "removed", overdue: Boolean = false, elapsed: Long = 100, expected: Long? = 3600, question: String = "none", id: String = "aaaaaaaaaaaaaaaa", outcome: String? = null) = ServiceSession(
        "solar-1", "battery-1", id, "short", phase, "reading", null, elapsed, expected, overdue, question, outcome, "ana", 1, "phone", null, false, null, false, "S4", "pylontech", 4, null, null, emptyList(), emptyList(), emptyList(), null,
    )

    @Test fun theReminderComesOnTheScreenOnceAnHourAndOnlyWhileTheTimeIsPassed() {
        val late = session(overdue = true)
        assertTrue(ServiceRules.reminderDue(late, 1_000_000, null))
        assertFalse(ServiceRules.reminderDue(late, 1_000_000 + 59 * 60_000L, 1_000_000))
        assertTrue(ServiceRules.reminderDue(late, 1_000_000 + 60 * 60_000L, 1_000_000))
        assertFalse(ServiceRules.reminderDue(session(), 5, null))
        assertTrue(ServiceRules.reminderDue(session(elapsed = 4000), 5, null))   // the state is a little old but the time is over
        assertFalse(ServiceRules.reminderDue(session(phase = "closed", overdue = true, outcome = "reinstated"), 5, null))
        assertFalse(ServiceRules.reminderDue(session(overdue = true, expected = null, elapsed = 0).copy(overdue = false), 5, null))
    }

    // ---- what the server says ----

    @Test fun theBoardOfTheServerIsRead() {
        val board = ServiceParser.board(JSONObject("""{"enabled":true,"settings":{"max_voltage_delta_mv":500,"reminder_minutes":60,"reminder_on":"screen"},
          "sessions":[{"node":"solar-1","device":"battery-1","session_id":"c3c3c3c312345678","case":"long","phase":"awaiting_answer","group_data":"partial","blind_from":4,"elapsed_s":600,"expected_s":5400,"overdue":false,
          "question":"serial_new","by":"ana","at_ms":9200,"origin":"screen","voltage_delta_mv":620,"voltage_over":true,"overdue_s":30,"reconciled":true,"battery":"PPT1","book":"/api/v1/solar/batteries?serial=PPT1","position":4,"synthetic":true,"link_session_id":"bbbbbbbbbbbbbbbb","link_warning":"partner_open","serial_conflict":["S9"],
          "warnings":["chain_cut"],"modules_expected":["S1","S2"],"modules_seen":[{"n":1,"serial":"S1"}]},{"node":"x"}],
          "orders":[{"id":"o1","node":"solar-1","device":"battery-1","op":"start","session_id":"c3c3c3c312345678","state":"refused","refusal":"busy","busy_by":"luis","at_ms":1,"by":"ana"}]}"""))
        assertTrue(board.enabled); assertEquals(500, board.settings.maxVoltageDeltaMv); assertEquals("screen", board.settings.reminderOn)
        assertEquals(1, board.sessions.size)
        val s = board.sessions.single()
        assertEquals("serial_new", s.question); assertEquals(4, s.blindFrom); assertTrue(s.voltageOver); assertEquals("PPT1", s.batterySerial); assertEquals(4, s.position)
        assertTrue(s.synthetic); assertEquals("bbbbbbbbbbbbbbbb", s.linkSessionId); assertEquals("partner_open", s.linkWarning); assertEquals(listOf("S9"), s.serialConflict)
        assertEquals(listOf(Pair(1, "S1")), s.modulesSeen); assertEquals(listOf("chain_cut"), s.warnings); assertTrue(s.reconciled); assertTrue(s.open)
        assertEquals("busy", board.orders.single().refusal); assertEquals("luis", board.orders.single().busyBy)
    }

    @Test fun aNodeStateWithABatteryObjectIsReadToo() {
        val s = ServiceParser.session(JSONObject("""{"node_id":"solar-1","device":"battery-1","session_id":"c3c3c3c312345678","case":"short","phase":"removed","group_data":"none","elapsed_s":1,"overdue":false,"question":"none","battery":{"serial":"S4","brand":"pylontech"}}"""))!!
        assertEquals("S4", s.batterySerial); assertEquals("pylontech", s.batteryBrand); assertEquals("none", s.groupData)
        assertNull(ServiceParser.session(JSONObject("""{"device":"d"}""")))
        assertFalse(ServiceParser.board(JSONObject()).enabled)
        assertEquals(ServiceSettings(), ServiceParser.settings(null))
    }

    @Test fun theBookIsReadWithItsHistory() {
        val book = ServiceParser.book(JSONObject("""{"batteries":[{"serial":"PPT1","brand":"pylontech","model":"US3000C","status":"retired","node":"solar-1","device":"battery-1","position":4,"cycles":812,"health_percent":91,
          "events":[{"kind":"installed","at_ms":1},{"kind":"retired","at_ms":2,"by":"ana","reason":"swollen"},{"kind":"replaced_by","at_ms":3,"other_serial":"PPT2"}]},{"brand":"x"}]}"""))
        assertEquals(1, book.size)
        assertEquals("retired", book[0].status); assertEquals(3, book[0].events.size); assertEquals("PPT2", book[0].events[2].otherSerial); assertEquals(91, book[0].healthPercent)
        assertEquals(listOf("PPT1"), ServiceRules.searchBook(book, "us3000 retired").map { it.serial })
        assertTrue(ServiceRules.searchBook(book, "nothing").isEmpty()); assertEquals(1, ServiceRules.searchBook(book, "  ").size)
    }

    @Test fun theGroupsAreTheBatteriesTheNodesReportInTheOrderOfTheirChain() {
        val solar = SolarParser.overview(JSONObject("""{"devices":[{"node_id":"solar-1","device":"battery-1","name":"Garage","kind":"battery","reading":{"modules":2,"manufacturer":"Pylontech","stack":[
          {"n":2,"present":true,"serial":"S2","voltage_v":51.1},{"n":1,"present":true,"serial":"S1","voltage_v":51.2}]}},{"node_id":"solar-1","device":"inverter-1","kind":"inverter","reading":{"units":[]}}]}"""))
        val groups = ServiceRules.groups(solar)
        assertEquals(1, groups.size)
        assertEquals("solar-1/battery-1", groups[0].key); assertEquals("pylontech", groups[0].brand); assertEquals(listOf(1, 2), groups[0].modules.map { it.n }); assertEquals(1, groups[0].master)
        assertEquals(2, groups[0].moduleBySerial("s2")!!.n)
        assertTrue(ServiceRules.groups(null).isEmpty())
    }

    // ---- what the phone orders ----

    @Test fun theStartOfAShortStopCarriesTheBatteryAndWhereItSitsAndSaysItCameFromThePhone() {
        val o = ServiceOrders.start("solar-1", "battery-1", "short", 90, "S4", "pylontech", 4)
        assertEquals("start", o.getString("op")); assertEquals("phone", o.getString("origin")); assertEquals(90, o.getInt("expected_minutes")); assertEquals(4, o.getInt("position"))
        assertEquals("S4", o.getJSONObject("battery").getString("serial")); assertEquals("pylontech", o.getJSONObject("battery").getString("brand"))
        assertFalse(o.has("session_id")); assertFalse(o.has("bridge"))
        assertFalse(ServiceOrders.start("n", "d", "short", 5, "S4", "unknown", 4).getJSONObject("battery").has("brand"))
        assertTrue(ServiceOrders.start("n", "d", "long", 5, "S4", null, 4, bridge = true).getBoolean("bridge"))
        assertFalse(ServiceOrders.start("n", "d", "short", 5, "S4", null, 4, bridge = true).has("bridge"))
    }

    @Test fun aKeyOfTheOwnerSaysItIsSyntheticInTheOrderAndARealSerialDoesNot() {
        val o = ServiceOrders.start("n", "d", "short", 30, "SYN-ANT1", "ant", 2)
        assertTrue(o.getJSONObject("battery").getBoolean("synthetic"))
        assertFalse(ServiceOrders.start("n", "d", "short", 30, "PPT1", "ant", 2).getJSONObject("battery").has("synthetic"))
    }

    @Test fun theTwoHalvesOfAMoveAreLinkedBySessionAndNeverWithAnotherCase() {
        val out = ServiceOrders.start("solar-1", "battery-1", "move_out", 120, "S4", "pylontech", 4, bridge = true)
        assertEquals("move_out", out.getString("case")); assertTrue(out.getBoolean("bridge")); assertFalse(out.has("link_session_id"))
        val into = ServiceOrders.start("solar-2", "battery-3", "move_in", 60, "S4", "pylontech", 2, link = "aaaaaaaaaaaaaaaa")
        assertEquals("aaaaaaaaaaaaaaaa", into.getString("link_session_id")); assertEquals(2, into.getInt("position")); assertEquals("S4", into.getJSONObject("battery").getString("serial"))
        for (bad in listOf({ ServiceOrders.start("n", "d", "move_in", 5, "S4", null, 2) }, { ServiceOrders.start("n", "d", "move_in", 5, null, null, null, link = "aaaaaaaaaaaaaaaa") },
            { ServiceOrders.start("n", "d", "short", 5, "S4", null, 2, link = "aaaaaaaaaaaaaaaa") }, { ServiceOrders.start("n", "d", "move_in", 5, "S4", null, 2, link = "not-hex") }))
            try { bad(); throw AssertionError("an order outside the contract was built") } catch (_: IllegalArgumentException) { }
    }

    @Test fun addingStartsWithoutABatteryAndAnOrderOutsideTheContractIsNotBuilt() {
        val add = ServiceOrders.start("n", "d", "add", 30, null, null, null)
        assertFalse(add.has("battery")); assertFalse(add.has("position")); assertEquals("add", add.getString("case"))
        for (bad in listOf({ ServiceOrders.start("n", "d", "weird", 5, null, null, null) }, { ServiceOrders.start("n", "d", "short", 0, "S", null, 1) }, { ServiceOrders.start("n", "d", "short", 43201, "S", null, 1) },
            { ServiceOrders.start("n", "d", "short", 5, "has space", null, 1) }, { ServiceOrders.step("n", "d", "s", "closed") }, { ServiceOrders.extend("n", "d", "s", 0) }))
            try { bad(); throw AssertionError("an order outside the contract was built") } catch (_: IllegalArgumentException) { }
    }

    @Test fun stepsExtensionsClosingAndCancellingKeepTheSession() {
        assertEquals("group_off", ServiceOrders.step("n", "d", "abc", "group_off").getString("to"))
        assertEquals(30, ServiceOrders.extend("n", "d", "abc", 30).getInt("add_minutes"))
        assertEquals("close", ServiceOrders.close("n", "d", "abc").getString("op"))
        assertEquals("abc", ServiceOrders.cancel("n", "d", "abc").getString("session_id"))
        assertTrue(ServiceOrders.cancel("n", "d", "abc").getString("reason").length in 1..120)
    }

    @Test fun theNewBatteryIsAnsweredOnlyWithItsStickerAndSaysSo() {
        val o = ServiceOrders.answer("n", "d", "abc", "new_battery", Scanned.Battery("pylontech", "PPTNEW1"))
        assertEquals("PPTNEW1", o.getString("serial")); assertEquals("qr", o.getString("serial_source"))
        try { ServiceOrders.answer("n", "d", "abc", "new_battery", null); throw AssertionError("typed") } catch (_: IllegalArgumentException) { }
        assertFalse(ServiceOrders.answer("n", "d", "abc", "keep_waiting").has("serial_source"))
        try { ServiceOrders.answer("n", "d", "abc", "something"); throw AssertionError("unknown answer") } catch (_: IllegalArgumentException) { }
    }

    // ---- moving a battery to another group: two linked sessions, kept by the server ----

    private fun moved(id: String = "aaaaaaaaaaaaaaaa", warning: String? = "no_partner", outcome: String? = "moved_out", phase: String = "closed", case: String = "move_out") =
        session(phase, id = id, outcome = outcome).copy(case = case, linkWarning = warning)

    @Test fun aBatteryThatLeftAndWasNotTakenInIsPendingAndOneTakenInIsNot() {
        val pending = ServiceMoves.pending(listOf(moved(), moved(id = "bbbbbbbbbbbbbbbb", warning = "partner_cancelled"), moved(id = "cccccccccccccccc", warning = null), moved(id = "dddddddddddddddd", warning = "partner_open"),
            moved(id = "eeeeeeeeeeeeeeee", phase = "removed", outcome = null), moved(id = "ffffffffffffffff", outcome = "reinstated"), moved(id = "9999999999999999", case = "short")))
        assertEquals(listOf("aaaaaaaaaaaaaaaa", "bbbbbbbbbbbbbbbb"), pending.map { it.outSessionId })
        assertEquals("S4", pending[0].serial); assertEquals("pylontech", pending[0].brand); assertEquals("partner_cancelled", pending[1].warning)
    }

    @Test fun theOpenHalvesOfAMoveAreFoundByTheirLink() {
        val out = moved(phase = "removed", outcome = null, warning = "partner_open")
        val into = session("removed", id = "bbbbbbbbbbbbbbbb").copy(case = "move_in", linkSessionId = "aaaaaaaaaaaaaaaa")
        assertEquals(listOf(out to into), ServiceMoves.halves(listOf(out, into)))
        assertNull(ServiceMoves.halves(listOf(out)).single().second)
    }

    @Test fun theFreeAddressesOfAGroupStartAfterTheLastOne() {
        val g = group("S1", "S2", "S3")
        assertEquals((4..16).toList() , ServiceMoves.freeAddresses(g).take(13))
        assertEquals(listOf(2), ServiceMoves.freeAddresses(ServiceGroup("n", "d", "d", "x", listOf(ServiceModule(1, "A", null), ServiceModule(3, "B", null)), false)).filter { it < 3 })
        assertEquals(16, ServiceMoves.freeAddresses(ServiceGroup("n", "d", "d", "x", emptyList(), false)).size)
    }

    @Test fun theSecondHalfOpensOnlyWithTheStickerOfTheBatteryThatLeft() {
        val move = ServiceMoves.pending(listOf(moved())).single()
        assertEquals("no_scan", ServiceMoves.inReady(move, null).reason)
        assertEquals("not_battery", ServiceMoves.inReady(move, Scanned.Slot("n", "d", 1)).reason)
        assertEquals("other_battery", ServiceMoves.inReady(move, Scanned.Battery("pylontech", "S5")).reason)
        assertNull(ServiceMoves.moveInOrder(move, "solar-2", "battery-3", 2, 60, Scanned.Battery("pylontech", "S5")))
        assertNull(ServiceMoves.moveInOrder(move, "solar-2", "battery-3", 2, 60, null))
        assertNull(ServiceMoves.moveInOrder(move, "solar-2", "battery-3", 17, 60, Scanned.Battery("pylontech", "S4")))
        val order = ServiceMoves.moveInOrder(move, "solar-2", "battery-3", 2, 60, Scanned.Battery("pylontech", "s4"))!!
        assertEquals("move_in", order.getString("case")); assertEquals("aaaaaaaaaaaaaaaa", order.getString("link_session_id")); assertEquals("solar-2", order.getString("node")); assertEquals("S4", order.getJSONObject("battery").getString("serial"))
    }

    @Test fun aModuleThatComesInCutsNothingOfTheChain() {
        val effect = ServiceRules.chainEffect(eight, 4, "move_in")
        assertNull(effect.blindFrom); assertFalse("master_removal" in effect.warnings); assertFalse("chain_cut" in effect.warnings)
        assertTrue("chain_cut" in ServiceRules.chainEffect(eight, 4, "move_out").warnings)
    }

    @Test fun anArrayOfJsonIsNotAnObjectAndTheBoardOfAnOlderServerIsEmpty() {
        assertNotNull(JSONArray())
        assertTrue(ServiceParser.board(JSONObject("""{"enabled":false}""")).sessions.isEmpty())
    }
}
