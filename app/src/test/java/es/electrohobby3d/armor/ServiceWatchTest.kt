// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/ServiceWatchTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
package es.electrohobby3d.armor

import es.electrohobby3d.armor.model.*
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the watch is told about the battery service mode: every event, once, as an alert that only warns. */
class ServiceWatchTest {
    private fun s(
        phase: String = "removed", question: String = "none", overdue: Boolean = false, groupData: String = "reading", id: String = "c3c3c3c312345678", outcome: String? = null,
        voltageOver: Boolean = false, blindFrom: Int? = null,
    ) = ServiceSession(
        "solar-1", "battery-1", id, "short", phase, groupData, blindFrom, 100, 3600, overdue, question, outcome, "ana", 1, "phone", if (voltageOver) 620 else null, voltageOver, null, false, "S4", "pylontech", 4,
        null, null, emptyList(), emptyList(), emptyList(), null,
    )
    private fun board(vararg sessions: ServiceSession, orders: List<ServiceOrder> = emptyList()) = ServiceBoard(true, ServiceSettings(), sessions.toList(), orders)
    private fun primed(vararg sessions: ServiceSession): ServiceWatchTracker = ServiceWatchTracker().also { it.update(board(*sessions)) }

    @Test fun theFirstReadingTellsNothingBecauseWhatIsOpenWasOpenBefore() {
        assertTrue(ServiceWatchTracker().update(board(s(), s(id = "d4d4d4d412345678", question = "overdue"))).isEmpty())
    }

    @Test fun aSessionThatOpensIsToldSoftly() {
        val tracker = primed()
        val events = tracker.update(board(s(phase = "preparing")))
        assertEquals(listOf("opened"), events.map { it.kind })
        assertEquals("info", events[0].severity); assertEquals(ServiceWatch.openedId("c3c3c3c312345678"), events[0].alertId)
        assertTrue(tracker.update(board(s(phase = "preparing"))).isEmpty())   // the same reading again says nothing
    }

    @Test fun aSessionThatClosesOrIsCancelledIsToldAndItsQuestionAndDataAlertsAreTakenOff() {
        val closed = primed(s()).update(board(s(phase = "closed", outcome = "reinstated")))
        assertEquals(listOf("closed"), closed.map { it.kind })
        assertEquals(listOf(ServiceWatch.questionId("c3c3c3c312345678"), ServiceWatch.dataId("c3c3c3c312345678")), closed[0].clears)
        assertEquals("info", closed[0].severity)
        assertEquals(listOf("cancelled"), primed(s()).update(board(s(phase = "cancelled"))).map { it.kind })
        assertTrue(primed(s(phase = "closed", outcome = "reinstated")).update(board(s(phase = "closed", outcome = "reinstated"))).isEmpty())
    }

    @Test fun everyQuestionOfTheNodeIsStrongerAndLasts() {
        val tracker = primed(s())
        val newBattery = tracker.update(board(s(phase = "awaiting_answer", question = "serial_new")))
        assertEquals(listOf("new_battery"), newBattery.map { it.kind }); assertEquals("warning", newBattery[0].severity); assertEquals(ServiceWatch.QUESTION_TTL_S, newBattery[0].ttlSeconds)
        for (q in listOf("serial_missing", "count_mismatch", "voltage_mismatch", "cable_check", "serial_conflict")) {
            val e = primed(s()).update(board(s(phase = "awaiting_answer", question = q)))
            assertEquals(q, listOf("discrepancy"), e.map { it.kind }); assertEquals("warning", e[0].severity)
        }
        assertEquals(listOf("overdue"), primed(s()).update(board(s(question = "overdue", overdue = true))).map { it.kind })
    }

    @Test fun theQuestionThatIsAnsweredIsTakenOffTheWatch() {
        val tracker = primed(s(phase = "awaiting_answer", question = "serial_new"))
        val events = tracker.update(board(s(phase = "verifying")))
        assertEquals(1, events.size); assertEquals("clear", events[0].kind)
        assertEquals(listOf(ServiceWatch.questionId("c3c3c3c312345678")), events[0].clears)
        assertEquals(1, RelayCheck.messages(events[0]).size)   // only the clear goes out
    }

    @Test fun anotherQuestionTakesThePlaceOfTheOldOneWithTheSameId() {
        val tracker = primed(s(phase = "awaiting_answer", question = "serial_new"))
        val events = tracker.update(board(s(phase = "awaiting_answer", question = "count_mismatch")))
        assertEquals(1, events.size); assertEquals(ServiceWatch.questionId("c3c3c3c312345678"), events[0].alertId)
    }

    @Test fun timePassedWithoutAQuestionAndAVoltageOverTheLimitAreToldOnce() {
        val tracker = primed(s())
        assertEquals(listOf("overdue"), tracker.update(board(s(overdue = true))).map { it.kind })
        assertTrue(tracker.update(board(s(overdue = true))).isEmpty())
        val volt = primed(s()).update(board(s(voltageOver = true)))
        assertEquals(listOf("discrepancy"), volt.map { it.kind }); assertTrue(volt[0].text.contains("620"))
    }

    @Test fun theMakeOfTheBatteryIsNamedInTheTextOfTheWarningWhenTheServerSaysIt() {
        val opened = primed().update(board(s(phase = "preparing")))
        assertTrue(opened[0].text.contains("solar-1/battery-1 (Pylontech)"))
        val withoutBrand = ServiceSession("solar-1", "battery-1", "c3c3c3c312345678", "short", "preparing", "reading", null, 100, 3600, false, "none", null, "ana", 1, "phone", null, false, null, false, "S4", null, 4, null, null, emptyList(), emptyList(), emptyList(), null)
        assertFalse(primed().update(board(withoutBrand))[0].text.contains("("))
        assertFalse(primed().update(board(withoutBrand.copy(batteryBrand = "unknown")))[0].text.contains("("))
        val question = primed(s()).update(board(s(phase = "awaiting_answer", question = "serial_new").copy(batteryBrand = "turbo-energy")))
        assertTrue(question[0].text.contains("(Turbo Energy)"))
        assertTrue(question[0].text.length <= WatchRelay.TEXT_MAX)
    }

    @Test fun theMakeIsReadAsWordsAndNothingIsInventedForAnEmptyOne() {
        assertEquals("Pylontech", ServiceWatch.brandName("pylontech")); assertEquals("Turbo Energy", ServiceWatch.brandName("turbo-energy"))
        assertEquals("Ant", ServiceWatch.brandName("ant")); assertNull(ServiceWatch.brandName(null)); assertNull(ServiceWatch.brandName("")); assertNull(ServiceWatch.brandName("unknown")); assertNull(ServiceWatch.brandName("--"))
    }

    @Test fun aGroupThatStopsReadingBecauseOfTheMaintenanceIsToldSoftlyAndTakenOffWhenItReads() {
        val tracker = primed(s(phase = "preparing"))
        val none = tracker.update(board(s(phase = "group_off", groupData = "none")))
        assertEquals(listOf("group_cut"), none.map { it.kind }); assertEquals("info", none[0].severity)
        val partial = tracker.update(board(s(phase = "removed", groupData = "partial", blindFrom = 4)))
        assertTrue(partial[0].text.contains("4"))
        val back = tracker.update(board(s(phase = "verifying", groupData = "reading")))
        assertEquals(listOf(ServiceWatch.dataId("c3c3c3c312345678")), back.single().clears)
    }

    @Test fun aBatteryThatLeftInAMoveAndWasNotTakenInIsToldAsInTransit() {
        val tracker = primed(s(phase = "verifying"))
        val closed = s(phase = "closed", outcome = "moved_out").copy(case = "move_out", linkWarning = "no_partner")
        assertEquals(listOf("closed", "in_transit"), tracker.update(board(closed)).map { it.kind })
        assertTrue(tracker.update(board(closed)).isEmpty())
        val cancelled = closed.copy(linkWarning = "partner_cancelled")
        assertEquals(listOf("in_transit"), tracker.update(board(cancelled)).map { it.kind })
        assertTrue(tracker.update(board(closed.copy(linkWarning = null))).isEmpty())
        assertTrue(WatchRelay.validId(ServiceWatch.moveId("c3c3c3c312345678")))
    }

    @Test fun anOrderTheNodeRefusedIsToldOnceAsAnError() {
        val refused = ServiceOrder("o-1", "solar-1", "battery-1", "start", "c3c3c3c312345678", "refused", "busy", "luis", 1, "ana")
        val tracker = primed()
        val events = tracker.update(board(orders = listOf(refused)))
        assertEquals(listOf("error"), events.map { it.kind })
        assertTrue(tracker.update(board(orders = listOf(refused))).isEmpty())
        assertEquals(listOf("error"), primed().update(board(orders = listOf(refused.copy(id = "o-2", state = "no_answer", refusal = null)))).map { it.kind })
        assertTrue(primed().update(board(orders = listOf(refused.copy(state = "accepted")))).isEmpty())
        assertTrue(primed(s()).update(board(s(), orders = listOf(refused))).isNotEmpty())
    }

    @Test fun anOrderRefusedBeforeTheFirstReadingIsNotToldAgain() {
        val refused = ServiceOrder("o-1", "solar-1", "battery-1", "start", "c3c3c3c312345678", "refused", "busy", null, 1, "ana")
        val tracker = ServiceWatchTracker(); tracker.update(board(orders = listOf(refused)))
        assertTrue(tracker.update(board(orders = listOf(refused))).isEmpty())
    }

    @Test fun switchingTheOptionStartsFromTheNextReadingAgain() {
        val tracker = primed(s())
        tracker.reset()
        assertTrue(tracker.update(board(s(phase = "closed", outcome = "reinstated"))).isEmpty())
    }

    @Test fun theAlertsOfTheModeAreOnTheContractOfTheWatchAndNeverAskForConfirmation() {
        val tracker = primed()
        val all = tracker.update(board(s(phase = "awaiting_answer", question = "serial_new", groupData = "none")))
        assertTrue(all.isNotEmpty())
        for (e in all) for (m in WatchRelay.serviceMessages(e)) {
            val json = JSONObject(m)
            if (json.getString("type") != "alert") continue
            assertEquals(1, json.getInt("protocolVersion")); assertFalse(json.getBoolean("needsAck")); assertTrue(json.getString("alertId").startsWith("svc-"))
            assertTrue(WatchRelay.validId(json.getString("alertId"))); assertTrue(json.getString("title").length in 1..WatchRelay.TITLE_MAX); assertTrue(json.getString("text").length in 1..WatchRelay.TEXT_MAX)
            assertTrue(json.getInt("ttlSeconds") in 5..600); assertTrue(json.getString("severity") in setOf("info", "warning", "critical")); assertEquals(8, json.length())
        }
    }

    @Test fun anEventWithoutWordsIsNotSentAndAClearIsOneMessage() {
        assertNull(WatchRelay.serviceAlertMessage(ServiceWatchEvent("x", "svc-q-1", "", "t", "info", 60)))
        assertNull(WatchRelay.serviceAlertMessage(ServiceWatchEvent("x", "bad id", "t", "t", "info", 60)))
        val clear = WatchRelay.serviceMessages(ServiceWatchEvent("clear", "svc-q-1", "", "", "info", 60, listOf("svc-q-1")))
        assertEquals(1, clear.size); assertEquals("alert_clear", JSONObject(clear[0]).getString("type"))
    }

    @Test fun theIdsStayWithinTheLimitsAndAnErrorIdIsCleaned() {
        assertTrue(WatchRelay.validId(ServiceWatch.questionId("c3c3c3c312345678")))
        assertTrue(WatchRelay.validId(ServiceWatch.errorId("o 1/../x" + "y".repeat(80))))
        assertTrue(ServiceWatch.errorId("y".repeat(80)).length <= 64)
        assertTrue(ServiceWatch.isServiceAlert(ServiceWatch.chainCutId(7))); assertFalse(ServiceWatch.isServiceAlert("al-1"))
    }

    @Test fun aCutInTheChainOfAGroupIsTheStrongestAlertAndAsksForNoConfirmation() {
        val notice = AlarmNotice(41, "ALARMA ALTA", "Cut at 4", "high", NoticeKinds.ofAlarm("solar"), "al-9", "solar_chain_cut")
        val json = JSONObject(WatchRelay.alertMessage(notice)!!)
        assertEquals("critical", json.getString("severity")); assertEquals("svc-cut-n41", json.getString("alertId")); assertFalse(json.getBoolean("needsAck")); assertEquals(600, json.getInt("ttlSeconds"))
        val other = JSONObject(WatchRelay.alertMessage(AlarmNotice(41, "t", "x", "high", NoticeKinds.SYSTEM, "al-9", "inverter_fault"))!!)
        assertEquals("warning", other.getString("severity")); assertEquals("al-9", other.getString("alertId")); assertTrue(other.getBoolean("needsAck"))
    }

    /** The messages of one event, as the phone sends them. */
    private object RelayCheck { fun messages(e: ServiceWatchEvent) = WatchRelay.serviceMessages(e) }
}
