// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/BatteryServiceClientTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the battery service mode against a server on the loopback: what the client asks, what the state of the screen keeps, and how a move between two groups follows its two sessions.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import es.electrohobby3d.armor.model.ServiceMoves
import es.electrohobby3d.armor.model.ServiceCodes
import es.electrohobby3d.armor.model.ServiceOrders
import es.electrohobby3d.armor.network.ArmorApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BatteryServiceClientTest {
    private lateinit var server: FakeServer
    private lateinit var client: ArmorApiClient
    private lateinit var model: ArmorViewModel
    private val origin get() = server.origin

    private val sessionA = "aaaaaaaaaaaaaaaa"
    private val sessionB = "bbbbbbbbbbbbbbbb"
    private var firstOpen = true

    private fun session(id: String, node: String, device: String, case: String, phase: String, outcome: String? = null) =
        """{"node":"$node","device":"$device","session_id":"$id","case":"$case","phase":"$phase","group_data":"reading","elapsed_s":5,"overdue":false,"question":"none","at_ms":1,"by":"ana","battery":"S4","brand":"pylontech"${outcome?.let { ""","outcome":"$it","link_warning":"no_partner"""" } ?: ""}}"""

    @Before fun start() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        server = FakeServer(); client = ArmorApiClient(); model = ArmorViewModel(client)
        server.respond = { request ->
            when {
                request.method == "GET" && request.path == "/api/v1/solar/service" ->
                    Triple(200, """{"enabled":true,"settings":{"max_voltage_delta_mv":500,"reminder_minutes":60,"reminder_on":"screen"},"sessions":[${if (firstOpen) session(sessionA, "solar-1", "battery-1", "move_out", "removed") else session(sessionA, "solar-1", "battery-1", "move_out", "closed", "moved_out") + "," + session(sessionB, "solar-2", "battery-3", "move_in", "removed")}],"orders":[]}""", emptyMap())
                request.method == "GET" && request.path == "/api/v1/solar/batteries" -> Triple(200, """{"batteries":[{"serial":"S4","brand":"pylontech","status":"in_service","events":[{"kind":"service_start","at_ms":1}]}]}""", emptyMap())
                request.method == "POST" && request.path == "/api/v1/solar/service" -> {
                    val body = JSONObject(request.body)
                    val id = if (body.optString("case") == "move_in") sessionB else sessionA
                    Triple(202, """{"id":"o-${request.body.length}","node":"${body.getString("node")}","device":"${body.getString("device")}","op":"${body.getString("op")}","session_id":"$id","state":"waiting","at_ms":1,"by":"ana"}""", emptyMap())
                }
                else -> Triple(200, "{}", emptyMap())
            }
        }
    }
    @After fun stop() { client.forgetSession(origin); server.stop(); Dispatchers.resetMain() }

    private fun until(what: String, condition: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000L
        while (!condition()) { if (System.nanoTime() > end) throw AssertionError("timed out waiting for: $what"); Thread.sleep(5) }
    }

    @Test fun theClientReadsTheBoardAndTheBook() {
        val board = client.serviceBoard(origin)
        assertTrue(board.enabled); assertEquals("removed", board.sessions.single().phase)
        assertEquals("in_service", client.batteryBook(origin).single().status)
    }

    @Test fun anOrderIsPostedAsTheContractSaysAndTheServerAnswerIsTheOrderWaiting() {
        val order = client.serviceOrder(origin, ServiceOrders.start("solar-1", "battery-1", "short", 90, "S4", "pylontech", 4))
        assertEquals("waiting", order.state); assertEquals(sessionA, order.sessionId)
        val sent = JSONObject(server.seen.last { it.method == "POST" }.body)
        assertEquals("start", sent.getString("op")); assertEquals("phone", sent.getString("origin")); assertEquals(4, sent.getInt("position")); assertEquals("S4", sent.getJSONObject("battery").getString("serial"))
    }

    @Test fun theStateKeepsTheBoardTheBookAndTheLastOrder() {
        model.loadService(origin)
        until("the board") { model.service.value.loaded }
        assertTrue(model.service.value.board!!.enabled)
        assertEquals(listOf("S4"), model.service.value.book!!.map { it.serial })
        model.giveServiceOrder(origin, ServiceOrders.step("solar-1", "battery-1", sessionA, "group_off"))
        until("the order") { model.service.value.lastOrder != null }
        assertEquals("step", model.service.value.lastOrder!!.op)
        until("the call is over") { !model.service.value.busy }   // the order is stored before the board is read again and the call closes
        assertFalse(model.service.value.busy)
    }

    @Test fun aServerWithoutTheModeLeavesTheScreenWithAMessageAndNothingElse() {
        server.reply(404, """{"error":"nope"}""")
        model.loadService(origin)
        until("the failure") { model.service.value.message != null && !model.service.value.busy }
        assertNull(model.service.value.board)
        assertEquals(serviceRefusalText(""), model.service.value.message)
    }

    @Test fun aRefusedOrderIsToldWithTheWordsOfItsCode() {
        server.reply(409, """{"error":"busy","code":"busy","busy_by":"luis"}""")
        model.giveServiceOrder(origin, ServiceOrders.start("solar-1", "battery-1", "short", 30, "S4", null, 4))
        until("the refusal") { model.service.value.message != null }
        assertEquals(serviceRefusalText("busy"), model.service.value.message)
    }

    @Test fun theProofOfIdentityIsAskedWhenTheServerNeedsItAndTheOrderIsNotLost() {
        server.reply(403, """{"error":"proof","code":"elevation_required"}""")
        model.giveServiceOrder(origin, ServiceOrders.close("solar-1", "battery-1", sessionA))
        until("the proof asked") { model.security.value.elevationNeeded }
        assertNull(model.service.value.lastOrder)
    }

    @Test fun movingABatteryOpensTwoLinkedSessionsAndTheServerKeepsTheLink() {
        // the first half: the battery leaves its group
        model.giveServiceOrder(origin, ServiceOrders.start("solar-1", "battery-1", "move_out", 120, "S4", "pylontech", 2))
        until("the first session") { model.service.value.lastOrder?.sessionId == sessionA }
        val first = JSONObject(server.seen.first { it.method == "POST" }.body)
        assertEquals("move_out", first.getString("case")); assertEquals("S4", first.getJSONObject("battery").getString("serial")); assertEquals(2, first.getInt("position")); assertFalse(first.has("link_session_id"))

        // the server now says that session closed with the battery in transit
        firstOpen = false
        model.loadService(origin)
        until("the module is out") { model.service.value.board?.sessions?.any { it.sessionId == sessionA && !it.open } == true }
        val pending = ServiceMoves.pending(model.service.value.board!!.sessions)
        assertEquals(listOf("S4"), pending.map { it.serial })

        // the second half names the first by its session and needs the sticker of the same battery
        val order = ServiceMoves.moveInOrder(pending.single(), "solar-2", "battery-3", 2, 120, ServiceCodes.decodeBattery(ServiceCodes.encodeBattery("pylontech", "S4")))!!
        model.giveServiceOrder(origin, order)
        until("the second session") { model.service.value.lastOrder?.sessionId == sessionB }
        val second = JSONObject(server.seen.last { it.method == "POST" }.body)
        assertEquals("move_in", second.getString("case")); assertEquals("solar-2", second.getString("node")); assertEquals(sessionA, second.getString("link_session_id")); assertEquals("S4", second.getJSONObject("battery").getString("serial"))
    }

    @Test fun theSecondHalfIsNotBuiltWithTheStickerOfAnotherBattery() {
        firstOpen = false
        model.loadService(origin)
        until("the board") { model.service.value.loaded }
        val pending = ServiceMoves.pending(model.service.value.board!!.sessions).single()
        assertNull(ServiceMoves.moveInOrder(pending, "solar-2", "battery-3", 2, 60, ServiceCodes.decodeBattery(ServiceCodes.encodeBattery("pylontech", "S9"))))
    }
}
