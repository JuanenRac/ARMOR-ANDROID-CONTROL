// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/OrderTruthTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - an order is sent once, and the screens never say more than the server has said.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import android.content.Intent
import es.electrohobby3d.armor.model.MachineUpdatePreview
import es.electrohobby3d.armor.model.MachineVerdict
import es.electrohobby3d.armor.model.machineVerdict
import es.electrohobby3d.armor.network.ArmorApi
import es.electrohobby3d.armor.network.ArmorApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** The real client, with a moment right after a reading to do something else. */
private class Hooked(private val inner: ArmorApi) : ArmorApi by inner {
    @Volatile var afterStatus: (() -> Unit)? = null
    override fun status(origin: String) = inner.status(origin).also { val hook = afterStatus; afterStatus = null; hook?.invoke() }
}

@OptIn(ExperimentalCoroutinesApi::class)
class OrderTruthTest {
    private lateinit var server: FakeServer
    private lateinit var client: ArmorApiClient
    private lateinit var api: Hooked
    private lateinit var model: ArmorViewModel
    private val origin get() = server.origin

    @Volatile private var serverMode = "armed"
    @Volatile private var statusCode = 200
    @Volatile private var factsCode = 200
    @Volatile private var alarmsCode = 200
    @Volatile private var refuseMode = false
    @Volatile private var duringOrder: () -> Unit = {}

    private fun answer(request: Seen): Triple<Int, String, Map<String, String>> = when {
        request.method == "POST" && request.path == "/api/v1/studio/session" -> Triple(201, "{}", mapOf("Set-Cookie" to "armor_studio_sid=s1; Path=/; HttpOnly"))
        request.method == "GET" && request.path == "/api/v1/studio/session" -> Triple(factsCode, """{"authenticated":true,"user":{"role":"operator"}}""", emptyMap())
        request.method == "DELETE" -> Triple(204, "", emptyMap())
        request.method == "POST" && request.path == "/api/v1/mode" ->
            if (refuseMode) Triple(403, """{"error":"proof","code":"elevation_required"}""", emptyMap())
            else { duringOrder(); serverMode = if (request.body.contains("disarmed")) "disarmed" else "armed"; Triple(200, "{}", emptyMap()) }
        request.path == "/api/v1/status" -> Triple(statusCode, """{"mode":"$serverMode","revision":1,"nodes":{}}""", emptyMap())
        request.path == "/api/v1/alarms" -> Triple(alarmsCode, """{"active":[{"id":"a1","source":{"type":"node","id":"n1"},"severity":"critical","code":"motion","raised_at":"2026-01-01T00:00:00Z"}],"recent":[]}""", emptyMap())
        else -> Triple(200, "{}", emptyMap())
    }

    @Before fun start() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        server = FakeServer(); server.respond = ::answer
        client = ArmorApiClient(); api = Hooked(client); model = ArmorViewModel(api)
    }
    @After fun stop() { client.cookieKept = null; client.forgetSession(origin); server.stop(); Dispatchers.resetMain() }

    private fun until(what: String, condition: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000L
        while (!condition()) { if (System.nanoTime() > end) throw AssertionError("timed out waiting for: $what"); Thread.sleep(5) }
    }
    private fun idle() = until("the work to finish") { !model.state.value.loading && !model.security.value.busy }
    private fun signIn() { model.login(origin, "ana", "pw"); until("signed in") { model.state.value.authenticated }; idle() }
    private fun modePosts() = server.seen.count { it.method == "POST" && it.path == "/api/v1/mode" }

    /** A context that is never built: enough for the parts of a pass that do not need the phone. */
    private fun noPhone(): android.content.Context {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        return unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(unsafe, android.content.ContextWrapper::class.java) as android.content.Context
    }

    @Test fun `an order is sent once even when the screen changes while it is on its way`() {
        signIn()
        duringOrder = { model.say("something else happened") }
        model.setMode(origin, "disarmed", "1234"); idle()
        until("disarmed") { model.state.value.snapshot.mode == "disarmed" }
        assertEquals(1, modePosts())
    }

    @Test fun `no call to the server is made inside a state update`() {
        val source = File("src/main/java/es/electrohobby3d/armor/ArmorViewModel.kt").readText()
        var from = source.indexOf(".update {")
        while (from >= 0) {
            var at = source.indexOf('{', from)
            var depth = 0
            do { if (source[at] == '{') depth++ else if (source[at] == '}') depth--; at++ } while (depth > 0)
            val body = source.substring(from, at)
            assertFalse(body, body.contains("client.") || body.contains("enter("))
            from = source.indexOf(".update {", at)
        }
    }

    @Test fun `a reading that began before an order does not undo what the order answered`() {
        signIn()
        api.afterStatus = {
            model.setMode(origin, "disarmed", "1234")
            until("the order answered") { model.state.value.snapshot.mode == "disarmed" }
        }
        runBlocking { model.pollRadar(origin) }
        assertEquals("disarmed", model.state.value.snapshot.mode)
    }

    @Test fun `without a first reading the mode is unknown, not disarmed`() {
        statusCode = 503
        signIn()
        assertEquals("unknown", model.state.value.snapshot.mode)
    }

    @Test fun `an order whose answer is lost says that the outcome is not known`() {
        signIn()
        duringOrder = { statusCode = 503 }
        model.setMode(origin, "disarmed", "1234"); idle()
        until("told") { model.state.value.message == tr("El servidor no ha contestado: no se sabe si la orden se ha cumplido. Comprueba el estado antes de repetirla.") }
        assertEquals(1, modePosts())
    }

    @Test fun `what the session may do is asked again until the server tells it`() {
        factsCode = 500
        signIn()
        assertFalse(model.state.value.factsKnown)
        factsCode = 200
        runBlocking { model.pollOnce(origin, noPhone()) }
        assertTrue(model.state.value.factsKnown)
        assertEquals("operator", model.state.value.role)
    }

    @Test fun `a server that answers with errors counts as silence, again and again`() {
        signIn()
        statusCode = 503
        runBlocking { repeat(3) { model.pollOnce(origin, noPhone()) } }
        assertTrue(model.state.value.silent)
        val round = model.state.value.silentRound
        runBlocking { repeat(3) { model.pollOnce(origin, noPhone()) } }
        assertEquals(round + 1, model.state.value.silentRound)
    }

    @Test fun `a list of alarms that cannot be read keeps the one there was`() {
        signIn()
        assertEquals(1, model.state.value.alarms.size)
        alarmsCode = 500
        model.restoreSession(origin); idle()
        assertEquals(1, model.state.value.alarms.size)
    }

    @Test fun `nothing of a session stays after signing out`() {
        signIn()
        refuseMode = true
        model.setMode(origin, "disarmed", "1234"); idle()
        assertTrue(model.security.value.elevationNeeded)
        model.logout(origin)
        until("signed out") { !model.state.value.authenticated }
        assertFalse(model.security.value.elevationNeeded)
    }

    @Test fun `a new session cookie is told whoever asked for the answer that brought it`() {
        signIn()
        val kept = mutableListOf<String>()
        client.cookieKept = { _, _, value -> kept += value }
        server.respond = { Triple(200, """{"mode":"armed","revision":1,"nodes":{}}""", mapOf("Set-Cookie" to "armor_studio_sid=s9; Path=/; HttpOnly")) }
        client.status(origin)
        assertEquals(listOf("s9"), kept)
    }

    @Test fun `an update that cannot be installed is not called up to date`() {
        fun preview(state: String, available: Boolean = false) = MachineUpdatePreview("p", true, "1", "2", state, available, "", 0)
        assertEquals(MachineVerdict.UP_TO_DATE, machineVerdict(preview("up to date")))
        assertEquals(MachineVerdict.CANNOT_INSTALL, machineVerdict(preview("update available", available = true)))
        assertEquals(MachineVerdict.NOT_CHECKED, machineVerdict(preview("not checked")))
        assertEquals(MachineVerdict.NOT_INSTALLED, machineVerdict(preview("not installed")))
        assertEquals(MachineVerdict.AHEAD, machineVerdict(preview("ahead of GitHub")))
        assertEquals(MachineVerdict.UNKNOWN, machineVerdict(preview("something new")))
    }

    @Test fun `signing out does not wait for a server that does not answer`() {
        signIn()
        val release = java.util.concurrent.CountDownLatch(1)
        server.respond = { release.await(5, java.util.concurrent.TimeUnit.SECONDS); Triple(204, "", emptyMap()) }
        model.logout(origin)
        val stillInside = model.state.value.authenticated
        release.countDown()
        assertFalse(stillInside)
        until("the cookie forgotten") { model.sessionCookie(origin) == null }
    }

    @Test fun `the watch is started again after the app is updated`() {
        assertTrue(BootReceiver.handles(Intent.ACTION_BOOT_COMPLETED))
        assertTrue(BootReceiver.handles(Intent.ACTION_MY_PACKAGE_REPLACED))
        assertFalse(BootReceiver.handles("something.else"))
        assertTrue(File("src/main/AndroidManifest.xml").readText().contains("android.intent.action.MY_PACKAGE_REPLACED"))
    }
}
