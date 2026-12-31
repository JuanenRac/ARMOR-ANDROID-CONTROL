// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/network/ArmorApiClient.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - ARMOR-SERVER HTTP client.
// Camera passwords and RTSP URLs never enter this client or the Android UI.
package es.electrohobby3d.armor.network

import es.electrohobby3d.armor.model.optStr
import es.electrohobby3d.armor.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.CookieHandler
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/** [code] is the HTTP status when the server answered, so a caller can tell an expired session (401) from an outage. */
open class ArmorApiException(message: String, val code: Int? = null) : IllegalStateException(message) {
    /** What the server said, read once: the machine-readable code and its words, so that no caller has to dig them out of the message. */
    val apiError: ApiError by lazy { ApiError.parse(code, message.orEmpty()) }
}

/** The refusal of the server: [status] is the HTTP status (null when there was no answer), [code] the short code it gave ("wrong_pin", "elevation_required", ... or empty) and [detail] its words. */
data class ApiError(val status: Int?, val code: String, val detail: String) {
    companion object {
        private val codeField = Regex("\"code\"\\s*:\\s*\"([a-z_]+)\"")
        private val errorField = Regex("\"error\"\\s*:\\s*\"([^\"]*)\"")

        /** [message] is the text of an [ArmorApiException]: "Server operation failed (HTTP 403): {json}". */
        fun parse(status: Int?, message: String): ApiError {
            val code = codeField.find(message)?.groupValues?.get(1) ?: if (message.contains("elevation_required")) "elevation_required" else ""
            return ApiError(status, code, errorField.find(message)?.groupValues?.get(1).orEmpty())
        }
    }
}

/** The server refused a critical action because the session came from outside the house and has not proved itself again: the app asks for the password and tries again. */
class ElevationRequiredException : ArmorApiException("elevation_required", 403)

/** The first step of the sign-in: the session is open, or the account has the second factor on and the code is asked for. */
sealed class SignIn {
    object Done : SignIn()
    class NeedsCode(val challenge: String) : SignIn()
}

class ArmorApiClient : ArmorApi {
    init {
        // Retain only the server's HttpOnly operator-session cookie. Android's
        // HttpURLConnection has no cookie store until one is explicitly set.
        if (CookieHandler.getDefault() == null) {
            CookieHandler.setDefault(CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER))
        }
    }

    /** The site as Studio designed it (terrain, buildings, radars, cameras); null when no design has been saved yet. */
    override fun site(origin: String): SiteDesign? = SiteParser.parse(getJson(origin, "/api/v1/site"))

    override fun status(origin: String): ArmorSnapshot = getJson(origin, "/api/v1/status").let { root ->
        val nodeObject = root.optJSONObject("nodes") ?: JSONObject()
        val nodes = nodeObject.keys().asSequence().map { id ->
            nodeObject.getJSONObject(id).let { node ->
                FieldNode(id, node.optBoolean("online"), if (node.isNull("lux")) null else node.optDouble("lux"), node.optInt("target_count"), node.optStr("alert_level", "normal"), node.optBoolean("stale"), SiteParser.targets(node))
            }
        }.toList()
        ArmorSnapshot(root.optStr("mode", "unknown"), root.optLong("revision"), root.optStr("updated_at"), nodes, root.optStr("arming_mode").takeIf { it.isNotBlank() }, es.electrohobby3d.armor.model.PanelSyncParser.parse(root.optJSONObject("panel_sync")))
    }

    /** The newest events first; [before] is an event id (only older events are returned). With [after] the events that came after that id, oldest first (a client that polls misses none). */
    override fun history(origin: String, limit: Int, before: Long?, after: Long?): List<ArmorEvent> {
        val query = "?limit=${limit}" + (before?.let { "&before=${it}" } ?: "") + (after?.let { "&after=${it}" } ?: "")
        return getJson(origin, "/api/v1/history${query}").optJSONArray("events").asObjects().mapNotNull(EventParser::parse)
    }

    /** What would leave the perimeter blind or noisy, asked before arming. */
    override fun preflight(origin: String): es.electrohobby3d.armor.model.Preflight = es.electrohobby3d.armor.model.PreflightParser.parse(getJson(origin, "/api/v1/preflight"))

    /** Reachability of every configured camera, by id. */
    override fun cameraStatus(origin: String): List<CameraHealth> = getJson(origin, "/api/v1/camera-status").optJSONArray("cameras").asObjects()
        .map { CameraHealth(it.optStr("id"), it.optStr("status", "unknown")) }.filter { it.id.isNotBlank() }

    override fun cameraViews(origin: String): List<CameraView> = getJson(origin, "/api/v1/camera-views").optJSONArray("cameras").asObjects().filter { it.optStr("id").isNotBlank() }.map { camera ->
        CameraView(camera.optStr("id"), camera.optStr("name", camera.optStr("id")), camera.optStr("host"), camera.optStr("snapshotUrl"), camera.optStr("rtspPath"), camera.optInt("onvifPort", 80), camera.optInt("rtspPort", 554), camera.optBoolean("hasCredentials"), camera.optBoolean("liveVideoAvailable"), if (camera.has("ptz")) camera.optBoolean("ptz") else null, if (camera.has("zoom")) camera.optBoolean("zoom") else null, camera.optStr("layout").ifBlank { null }, camera.optStr("lensName").ifBlank { null }, camera.optStr("webUrl").ifBlank { null })
    }

    /** Arm or disarm the system; the server audits it with the signed-in user's name. Disarming carries the PIN of the user when there is one to type. */
    override fun setMode(origin: String, mode: String, pin: String?): ArmorSnapshot {
        require(mode == "armed" || mode == "disarmed") { "El modo es armed o disarmed" }
        val body = JSONObject().put("mode", mode)
        if (mode == "disarmed" && !pin.isNullOrEmpty()) body.put("pin", pin)
        try {
            request(origin, "/api/v1/mode", "POST", mapOf("Content-Type" to "application/json"), body.toString(), setOf(200)).disconnect()
        } catch (error: ArmorApiException) {
            throw pinFailure(error) ?: error
        }
        return status(origin)
    }

    /** The arming modes of the server (Away, Home, Night); an older server has no such route and the call fails. */
    override fun armingModes(origin: String): es.electrohobby3d.armor.model.ArmingModesView = es.electrohobby3d.armor.model.ArmingModesParser.parse(getJson(origin, "/api/v1/alarm/modes"))

    /**
     * Arm in a mode ("away", "home" or "night"). A mode that defends nothing is refused unless [confirmUnassigned]; a change to a mode that defends less than the current one needs the
     * PIN, like a disarm. A refusal is an [es.electrohobby3d.armor.model.ArmingModeException] with the reason.
     */
    override fun setArmingMode(origin: String, mode: String, pin: String?, confirmUnassigned: Boolean): ArmorSnapshot {
        require(mode == "away" || mode == "home" || mode == "night") { "El modo es away, home o night" }
        val body = JSONObject().put("mode", mode)
        if (!pin.isNullOrEmpty()) body.put("pin", pin)
        if (confirmUnassigned) body.put("confirm_unassigned", true)
        try {
            request(origin, "/api/v1/mode", "POST", mapOf("Content-Type" to "application/json"), body.toString(), setOf(200)).disconnect()
        } catch (error: ArmorApiException) {
            val code = error.apiError.code
            if (code in setOf("no_zones_assigned", "modes_disabled", "wrong_pin", "pin_locked", "pin_not_set")) {
                val words = if (code.startsWith("pin_") || code == "wrong_pin") es.electrohobby3d.armor.model.AlarmPanelText.pinRefusal(code, error.message.orEmpty()) else es.electrohobby3d.armor.model.ArmingModeText.refusal(code)
                throw es.electrohobby3d.armor.model.ArmingModeException(code, words, error.code)
            }
            throw error
        }
        return status(origin)
    }

    /** The refusal of a PIN (wrong, locked, none set) in words; null for any other failure. */
    private fun pinFailure(error: ArmorApiException): ArmorApiException? {
        val body = error.message.orEmpty()
        val code = error.apiError.code
        return if (code == "wrong_pin" || code == "pin_locked" || code == "pin_not_set") ArmorApiException(es.electrohobby3d.armor.model.AlarmPanelText.pinRefusal(code, body), error.code) else null
    }

    /** Active alarms first (raised and not yet cleared, or cleared but waiting for a person), then the closed record. */
    override fun alarms(origin: String): Pair<List<Alarm>, List<Alarm>> = getJson(origin, "/api/v1/alarms").let { root ->
        root.optJSONArray("active").asObjects().mapNotNull(DeviceParser::alarm) to root.optJSONArray("recent").asObjects().mapNotNull(DeviceParser::alarm)
    }
    override fun acknowledgeAlarm(origin: String, id: String) { request(origin, "/api/v1/alarms/${part(id)}/acknowledge", "POST", emptyMap(), null, setOf(200)).disconnect() }
    override fun markFalseAlarm(origin: String, id: String, value: Boolean?) { request(origin, "/api/v1/alarms/${part(id)}/false-alarm", "POST", mapOf("Content-Type" to "application/json"), "{\"false_alarm\":${value ?: "null"}}", setOf(200)).disconnect() }
    override fun panicGesture(origin: String) { request(origin, "/api/v1/alarm/panic-gesture", "POST", mapOf("Content-Type" to "application/json"), "{}", setOf(200)).disconnect() }
    override fun acknowledgeAllAlarms(origin: String) { request(origin, "/api/v1/alarms/acknowledge", "POST", emptyMap(), null, setOf(200)).disconnect() }

    /** Every inverter and battery that has reported, the declared ones still waiting, and the sums; an operator session is needed. */
    override fun solar(origin: String): SolarOverview = SolarParser.overview(getJson(origin, "/api/v1/solar"))
    override fun refusedBatteries(origin: String): List<es.electrohobby3d.armor.model.RefusedBattery> =
        es.electrohobby3d.armor.model.RefusedBattery.fromIngest(getJson(origin, "/api/v1/system/ingest"))
    override fun energyTopology(origin: String): es.electrohobby3d.armor.model.EnergyTopologyView =
        es.electrohobby3d.armor.model.EnergyTopologyParser.view(getJson(origin, "/api/v1/energy/topology")) ?: throw ArmorApiException("The energy installation answered something else", 200)
    override fun energyCheck(origin: String): es.electrohobby3d.armor.model.EnergyCheckAnswer =
        es.electrohobby3d.armor.model.EnergyTopologyParser.check(getJson(origin, "/api/v1/energy/topology/check")) ?: throw ArmorApiException("The energy comparison answered something else", 200)
    override fun energySubjects(origin: String): List<es.electrohobby3d.armor.model.EnergySubject> = es.electrohobby3d.armor.model.EnergyParser.subjects(getJson(origin, "/api/v1/energy/subjects"))
    override fun energyHistory(origin: String, query: es.electrohobby3d.armor.model.EnergyQuery): es.electrohobby3d.armor.model.EnergyAnswer =
        es.electrohobby3d.armor.model.EnergyParser.answer(getJson(origin, "/api/v1/energy/history?kind=" + part(query.kind) + "&subject=" + part(query.subject) + "&step=" + part(query.step) +
            "&from=" + query.fromMs + "&to=" + query.toMs + (if (query.compare) "&compare=1" else ""))) ?: throw ArmorApiException("The energy accounting answered something else", 200)
    override fun solarExtras(origin: String): es.electrohobby3d.armor.model.SolarExtras = es.electrohobby3d.armor.model.SolarExtras(
        fullCharges = runCatching { es.electrohobby3d.armor.model.SolarExtraParser.fullCharges(getJson(origin, "/api/v1/solar/full-charges")) }.getOrDefault(emptyMap()),
        silenced = runCatching { es.electrohobby3d.armor.model.SolarExtraParser.silenced(getJson(origin, "/api/v1/solar/battery-notices")) }.getOrDefault(emptyList()),
        dongle = runCatching { es.electrohobby3d.armor.model.SolarExtraParser.dongle(getJson(origin, "/api/v1/solar/dongle")) }.getOrNull(),
    )
    override fun solarHistory(origin: String, request: es.electrohobby3d.armor.model.HistoryRequest): es.electrohobby3d.armor.model.SolarHistory =
        es.electrohobby3d.armor.model.SolarHistoryMath.parse(getJson(origin, "/api/v1/solar/history?node=" + java.net.URLEncoder.encode(request.node, "UTF-8") +
            "&device=" + java.net.URLEncoder.encode(request.device, "UTF-8") + "&minutes=" + request.minutes + (request.module?.let { "&module=$it" } ?: "")))
    override fun electrical(origin: String): es.electrohobby3d.armor.model.ElectricalOverview = es.electrohobby3d.armor.model.ElectricalParser.overview(getJson(origin, "/api/v1/electrical/readings"))

    override fun batteryOperations(origin: String): es.electrohobby3d.armor.model.BatteryOverview = es.electrohobby3d.armor.model.BatteryParser.overview(getJson(origin, "/api/v1/solar/battery-ops"))
    override fun batteryArm(origin: String, node: String, port: Int, op: String, output: String?, state: String?, serial: String): es.electrohobby3d.armor.model.BatteryOperationView {
        val params = JSONObject()
        if (op == "output_set") params.put("output", output.orEmpty()).put("state", state.orEmpty())
        val body = JSONObject().put("node", node).put("port", port).put("op", op).put("params", params).put("serial", serial)
        return es.electrohobby3d.armor.model.BatteryParser.operation(sendJson(origin, "/api/v1/solar/battery-ops", "POST", body, setOf(202)))
    }
    override fun batteryOperation(origin: String, id: String): es.electrohobby3d.armor.model.BatteryOperationView =
        es.electrohobby3d.armor.model.BatteryParser.operation(getJson(origin, "/api/v1/solar/battery-ops/" + java.net.URLEncoder.encode(id, "UTF-8")))
    override fun batteryExecute(origin: String, id: String, serial: String): es.electrohobby3d.armor.model.BatteryOperationView =
        es.electrohobby3d.armor.model.BatteryParser.operation(sendJson(origin, "/api/v1/solar/battery-ops/" + java.net.URLEncoder.encode(id, "UTF-8") + "/execute", "POST", JSONObject().put("serial", serial), setOf(202)))
    override fun batteryCancel(origin: String, id: String): es.electrohobby3d.armor.model.BatteryOperationView =
        es.electrohobby3d.armor.model.BatteryParser.operation(sendJson(origin, "/api/v1/solar/battery-ops/" + java.net.URLEncoder.encode(id, "UTF-8") + "/cancel", "POST", JSONObject(), setOf(202)))

    override fun serviceBoard(origin: String): es.electrohobby3d.armor.model.ServiceBoard = es.electrohobby3d.armor.model.ServiceParser.board(getJson(origin, "/api/v1/solar/service"))
    override fun serviceOrder(origin: String, body: JSONObject): es.electrohobby3d.armor.model.ServiceOrder =
        es.electrohobby3d.armor.model.ServiceParser.order(sendJson(origin, "/api/v1/solar/service", "POST", body, setOf(202))) ?: throw ArmorApiException("Server operation failed (HTTP 502)", 502)
    override fun batteryBook(origin: String): List<es.electrohobby3d.armor.model.BookEntry> = es.electrohobby3d.armor.model.ServiceParser.book(getJson(origin, "/api/v1/solar/batteries"))

    override fun nodeControl(origin: String, nodeId: String, operation: String, confirm: String?, durationS: Int?): es.electrohobby3d.armor.model.ControlOperationView {
        val body = JSONObject().put("operation", operation)
        if (confirm != null) body.put("confirm", confirm)
        if (durationS != null) body.put("duration_s", durationS)
        return es.electrohobby3d.armor.model.NodeControlParser.operation(sendJson(origin, "/api/v1/nodes/" + java.net.URLEncoder.encode(nodeId, "UTF-8") + "/control", "POST", body, setOf(202)))
    }
    override fun nodesControl(origin: String, operation: String, mode: String, confirm: String?, durationS: Int?): es.electrohobby3d.armor.model.ControlOperationView {
        val body = JSONObject().put("operation", operation).put("mode", mode)
        if (confirm != null) body.put("confirm", confirm)
        if (durationS != null) body.put("duration_s", durationS)
        return es.electrohobby3d.armor.model.NodeControlParser.operation(sendJson(origin, "/api/v1/nodes/control", "POST", body, setOf(202)))
    }
    override fun nodeControlOperations(origin: String): List<es.electrohobby3d.armor.model.ControlOperationView> =
        es.electrohobby3d.armor.model.NodeControlParser.list(getJson(origin, "/api/v1/nodes/control/operations"))
    override fun nodeControlOperation(origin: String, id: String): es.electrohobby3d.armor.model.ControlOperationView =
        es.electrohobby3d.armor.model.NodeControlParser.operation(getJson(origin, "/api/v1/nodes/control/operations/" + java.net.URLEncoder.encode(id, "UTF-8")))

    override fun machineUpdateState(origin: String): es.electrohobby3d.armor.model.MachineUpdateState =
        es.electrohobby3d.armor.model.MachineUpdateParser.state(getJson(origin, "/api/v1/admin/machine-update"))
    override fun machineUpdatePreview(origin: String, project: String): es.electrohobby3d.armor.model.MachineUpdatePreview =
        es.electrohobby3d.armor.model.MachineUpdateParser.preview(sendJson(origin, "/api/v1/admin/machine-update/preview", "POST", JSONObject().put("project", project), setOf(200)))
    override fun machineUpdateApply(origin: String, project: String, planId: String, confirm: String, code: String?): String {
        val body = JSONObject().put("project", project).put("plan_id", planId).put("confirm", confirm)
        if (!code.isNullOrEmpty()) body.put("totp", code)
        return es.electrohobby3d.armor.model.MachineUpdateParser.startedId(sendJson(origin, "/api/v1/admin/machine-update/apply", "POST", body, setOf(202)))
    }
    override fun machineUpdateJob(origin: String, id: String, since: Int): es.electrohobby3d.armor.model.MachineJobView =
        es.electrohobby3d.armor.model.MachineUpdateParser.job(getJson(origin, "/api/v1/admin/machine-update/jobs/" + java.net.URLEncoder.encode(id, "UTF-8") + "?since=" + since.coerceAtLeast(0)))

    /** The alarm nodes (ARMOR-NODE-ALARM): each panel's phase and mode, its zones and its last events; an operator session is needed. */
    override fun alarmPanels(origin: String): es.electrohobby3d.armor.model.AlarmPanelsOverview = es.electrohobby3d.armor.model.AlarmPanelsParser.overview(getJson(origin, "/api/v1/alarm/nodes"))
    /** Whether the server may arm, disarm and silence the panels at all, and what became of the latest commands. */
    /** The arming modes (Away, Home, Night, the owner's own) the server keeps; any signed-in session may read them. */
    override fun armProfiles(origin: String): List<es.electrohobby3d.armor.model.ArmProfileView> = es.electrohobby3d.armor.model.AlarmPanelsParser.profiles(getJson(origin, "/api/v1/alarm/profiles"))

    /** The health report of every node, with the warnings the server raised about each (an operator session is needed). */
    /** Every device and app the server has seen (the Connections list of the history); the addresses come only for an administrator. */
    override fun connections(origin: String): List<es.electrohobby3d.armor.model.ConnectionClient> = es.electrohobby3d.armor.model.ConnectionsParser.list(getJson(origin, "/api/v1/history/connections"))
    override fun nodeHealth(origin: String): es.electrohobby3d.armor.model.NodeHealthOverview = es.electrohobby3d.armor.model.NodeHealthParser.overview(getJson(origin, "/api/v1/node-health"))

    override fun alarmCommands(origin: String): es.electrohobby3d.armor.model.AlarmCommandsStatus = es.electrohobby3d.armor.model.AlarmPanelsParser.commands(getJson(origin, "/api/v1/alarm/commands"))
    /** Arms a panel (mode "away" or "stay", optionally leaving out the open zones) or disarms it (mode null, with the PIN of the signed-in user when there is one). The server checks the PIN and never sends it to the node. */
    override fun sendAlarmCommand(origin: String, node: String, mode: String?, force: Boolean, pin: String?, profile: String?) {
        val body = JSONObject().put("node", node).put("action", if (mode == null) "disarm" else "arm")
        if (mode != null) { body.put("mode", mode); if (profile != null) body.put("profile", profile); if (force) body.put("force", true) }
        else if (!pin.isNullOrEmpty()) body.put("pin", pin)
        postAlarmCommand(origin, body)
    }

    /** Silences the siren of a panel with the system still armed (the alarm stays latched): the PIN of the signed-in user, checked by the server like a disarm PIN and never sent to the node. */
    override fun silenceAlarmSiren(origin: String, node: String, pin: String?) {
        val body = JSONObject().put("node", node).put("action", "silence")
        if (!pin.isNullOrEmpty()) body.put("pin", pin)
        postAlarmCommand(origin, body)
    }

    private fun postAlarmCommand(origin: String, body: JSONObject) {
        try {
            request(origin, "/api/v1/alarm/command", "POST", mapOf("Content-Type" to "application/json"), body.toString(), setOf(202)).disconnect()
        } catch (error: ArmorApiException) {
            pinFailure(error)?.let { throw it }
            val code = error.apiError.code
            throw ArmorApiException(es.electrohobby3d.armor.model.AlarmPanelText.error(code), error.code)
        }
    }

    /** The local network as the ARMOR-NETWORK nodes see it: the internet, the devices with the names an administrator gave them, the events and the outages. */
    override fun network(origin: String): es.electrohobby3d.armor.model.NetworkOverview = es.electrohobby3d.armor.model.NetworkParser.overview(getJson(origin, "/api/v1/network"))
    override fun services(origin: String): es.electrohobby3d.armor.model.ServicesOverview = es.electrohobby3d.armor.model.ServicesParser.overview(getJson(origin, "/api/v1/system/services"))
    /** Asks the network node to sweep the network now, for the node finder. */
    override fun scanNetworkNow(origin: String) {
        request(origin, "/api/v1/network/commands", "POST", mapOf("Content-Type" to "application/json"), JSONObject(mapOf("type" to "scan_now")).toString(), setOf(200, 201, 202)).disconnect()
    }

    override fun forgetNode(origin: String, id: String) {
        request(origin, "/api/v1/node-health/${part(id)}", "DELETE", emptyMap(), null, setOf(204, 404)).disconnect()
    }

    override fun devices(origin: String): List<SiteDevice> = getJson(origin, "/api/v1/devices").optJSONArray("devices").asObjects().mapNotNull(DeviceParser::device)
    /** [command] is "on", "off" or "toggle"; the server refuses it for a sensor. */
    override fun commandDevice(origin: String, id: String, command: String, confirm: Boolean) {
        val body = JSONObject(mapOf("command" to command)).apply { if (confirm) put("confirm", true) }
        request(origin, "/api/v1/devices/${part(id)}/command", "POST", mapOf("Content-Type" to "application/json"), body.toString(), setOf(200)).disconnect()
    }

    /** The server's session cookie as it stands now (it is renewed while in use), to keep between launches; null when there is none. */
    /** Told when an answer brings a session cookie (see [es.electrohobby3d.armor.SharedFeed.keepCookies]). */
    @Volatile var cookieKept: ((origin: String, name: String, value: String) -> Unit)? = null

    override fun sessionCookie(origin: String): Pair<String, String>? {
        val manager = CookieHandler.getDefault() as? CookieManager ?: return null
        val uri = runCatching { java.net.URI(origin) }.getOrNull() ?: return null
        return manager.cookieStore.get(uri).firstOrNull { it.name.endsWith("armor_studio_sid") && it.value.isNotBlank() }?.let { it.name to it.value }
    }

    /**
     * Puts a kept session cookie back, so the next request carries it. The cookie is a plain one (version 0): a cookie made by hand is otherwise sent in the RFC 2965 form
     * (`$Version="1"; name="value";$Path="/"`), and the server would read the value with its quotes and never find the session.
     */
    override fun restoreSessionCookie(origin: String, name: String, value: String) {
        val manager = CookieHandler.getDefault() as? CookieManager ?: return
        val uri = runCatching { java.net.URI(origin) }.getOrNull() ?: return
        manager.cookieStore.add(uri, java.net.HttpCookie(name, value).apply { version = 0; path = "/"; isHttpOnly = true; secure = uri.scheme == "https"; maxAge = 7L * 24 * 3600 })
    }

    override fun studioSessionActive(origin: String): Boolean = getJson(origin, "/api/v1/studio/session").optBoolean("authenticated")

    /** The role of the signed-in user ("admin", "operator", "viewer"), empty when the server does not say. */
    override fun studioRole(origin: String): String = getJson(origin, "/api/v1/studio/session").optJSONObject("user")?.optString("role").orEmpty()

    override fun sessionFacts(origin: String): SessionFacts = SessionFacts.parse(getJson(origin, "/api/v1/studio/session"))

    /** Sends the human login only once; the server returns an HttpOnly session cookie. */
    override fun openStudioSession(origin: String, username: String, password: String) {
        request(
            origin,
            "/api/v1/studio/session",
            "POST",
            mapOf("Content-Type" to "application/json"),
            JSONObject(mapOf("username" to username, "password" to password)).toString(),
            setOf(201),
        ).disconnect()
    }

    /** Like [openStudioSession] but tells when the second factor is asked. */
    override fun signIn(origin: String, username: String, password: String): SignIn {
        val connection = request(origin, "/api/v1/studio/session", "POST", mapOf("Content-Type" to "application/json", "Accept" to "application/json"), JSONObject(mapOf("username" to username, "password" to password)).toString(), setOf(200, 201))
        return try {
            val answer = runCatching { JSONObject(BoundedRead.text(connection.inputStream)) }.getOrNull()
            // a 200 that is not JSON is not the server (a Wi-Fi portal answers like that)
            if (answer == null && connection.responseCode == 200) throw ArmorApiException("The server answered something else", 200)
            val body = answer ?: JSONObject()
            if (body.optBoolean("totp_required") && body.optString("challenge").isNotBlank()) SignIn.NeedsCode(body.optString("challenge")) else SignIn.Done
        } finally { connection.disconnect() }
    }

    /** The second step: the challenge of the first and the code of the app (or a recovery code). */
    override fun completeSignIn(origin: String, challenge: String, code: String) {
        request(origin, "/api/v1/studio/session/totp", "POST", mapOf("Content-Type" to "application/json"), JSONObject(mapOf("challenge" to challenge, "code" to code)).toString(), setOf(201)).disconnect()
    }

    override fun dailySummary(origin: String, date: String, language: String): es.electrohobby3d.armor.model.DailySummaryView =
        es.electrohobby3d.armor.model.ReportsParser.summary(getJson(origin, "/api/v1/summary/daily?date=${part(date)}&lang=${part(language)}"))
    override fun heatmap(origin: String, camera: String?): es.electrohobby3d.armor.model.HeatmapView {
        val query = (if (camera.isNullOrBlank()) "" else "camera=${part(camera)}&") + "scale=8"
        val map = getJson(origin, "/api/v1/vision/heatmap?${query}&format=json")
        val picture = request(origin, "/api/v1/vision/heatmap?${query}&format=png", "GET", mapOf("Accept" to "image/png"), null, setOf(200))
        val bytes = try { picture.inputStream.use { BoundedRead.bytes(it, BoundedRead.PICTURE_LIMIT) } } finally { picture.disconnect() }
        return es.electrohobby3d.armor.model.ReportsParser.heatmap(map, bytes.takeIf { it.size in 8..16_000_000 })
    }
    override fun trustRegister(origin: String, name: String, publicKey: String): String =
        sendJson(origin, "/api/v1/devices/trust", "POST", JSONObject().put("name", name).put("public_key", publicKey), setOf(201)).optString("id")
    override fun trustChallenge(origin: String, id: String): String =
        sendJson(origin, "/api/v1/devices/trust/challenge", "POST", JSONObject().put("id", id), setOf(200)).optString("challenge")
    override fun trustSession(origin: String, id: String, challenge: String, signature: String) {
        request(origin, "/api/v1/devices/trust/session", "POST", mapOf("Content-Type" to "application/json"), JSONObject().put("id", id).put("challenge", challenge).put("signature", signature).toString(), setOf(201)).disconnect()
    }
    override fun trustRemove(origin: String, id: String) { request(origin, "/api/v1/devices/trust/${part(id)}", "DELETE", emptyMap(), null, setOf(204)).disconnect() }
    override fun mySessions(origin: String): List<SessionInfo> = SecurityParser.sessions(getJson(origin, "/api/v1/studio/sessions"))
    override fun endSession(origin: String, id: String) { request(origin, "/api/v1/studio/sessions/${part(id)}", "DELETE", emptyMap(), null, setOf(204)).disconnect() }
    override fun endOtherSessions(origin: String) { request(origin, "/api/v1/studio/sessions/end-others", "POST", emptyMap(), null, setOf(204)).disconnect() }
    override fun totpState(origin: String): TotpInfo = SecurityParser.totp(getJson(origin, "/api/v1/studio/totp"))
    override fun totpSetup(origin: String, password: String): Pair<String, String> {
        val connection = request(origin, "/api/v1/studio/totp/setup", "POST", mapOf("Content-Type" to "application/json", "Accept" to "application/json"), JSONObject(mapOf("password" to password)).toString(), setOf(200))
        return try { JSONObject(BoundedRead.text(connection.inputStream)).let { it.optString("secret") to it.optString("uri") } } finally { connection.disconnect() }
    }
    override fun totpEnable(origin: String, code: String): List<String> {
        val connection = request(origin, "/api/v1/studio/totp/enable", "POST", mapOf("Content-Type" to "application/json", "Accept" to "application/json"), JSONObject(mapOf("code" to code)).toString(), setOf(200))
        return try { SecurityParser.codes(JSONObject(BoundedRead.text(connection.inputStream))) } finally { connection.disconnect() }
    }
    override fun totpDisable(origin: String, password: String) {
        request(origin, "/api/v1/studio/totp", "DELETE", mapOf("Content-Type" to "application/json"), JSONObject(mapOf("password" to password)).toString(), setOf(204)).disconnect()
    }
    /** A new proof of identity (the password, or a code of the app), good for a few minutes for the critical actions. */
    override fun elevate(origin: String, password: String, code: String) {
        val body = JSONObject().apply { if (code.isNotBlank()) put("code", code) else put("password", password) }
        request(origin, "/api/v1/studio/elevate", "POST", mapOf("Content-Type" to "application/json"), body.toString(), setOf(200)).disconnect()
    }
    override fun remoteCheck(origin: String): RemoteInfo = SecurityParser.remote(getJson(origin, "/api/v1/remote/check"))

    // ---- the way in from outside the house, set up from the phone (administrators): the VPN and the dynamic DNS name ----
    override fun remoteSetup(origin: String): RemoteSetup = SecurityParser.remoteSetup(getJson(origin, "/api/v1/admin/remote"))
    override fun vpnSetup(origin: String, endpoint: String, port: Int, lan: String, routeLan: String): RemoteSetup {
        val body = JSONObject().put("endpoint", endpoint).put("port", port)
        if (lan.isNotBlank()) body.put("lan", lan)
        if (routeLan.isNotBlank()) body.put("route_lan", routeLan)
        return SecurityParser.remoteSetup(sendJson(origin, "/api/v1/admin/remote/wireguard/setup", "POST", body, setOf(200)))
    }
    override fun vpnAddPeer(origin: String, name: String, fullTunnel: Boolean): PeerConfig =
        SecurityParser.peerConfig(sendJson(origin, "/api/v1/admin/remote/wireguard/peers", "POST", JSONObject().put("name", name).put("full_tunnel", fullTunnel), setOf(201)))
    override fun vpnShowPeer(origin: String, name: String): PeerConfig = SecurityParser.peerConfig(getJson(origin, "/api/v1/admin/remote/wireguard/peers/${part(name)}"))
    override fun vpnRemovePeer(origin: String, name: String) { sendJson(origin, "/api/v1/admin/remote/wireguard/peers/${part(name)}", "DELETE", null, setOf(200)) }
    override fun ddnsSetup(origin: String, provider: String, domain: String, token: String, zone: String, record: String, url: String): RemoteSetup {
        val body = JSONObject().put("provider", provider)
        mapOf("domain" to domain, "token" to token, "zone" to zone, "record_name" to record, "url" to url).forEach { (key, value) -> if (value.isNotBlank()) body.put(key, value) }
        return SecurityParser.remoteSetup(sendJson(origin, "/api/v1/admin/remote/ddns/setup", "POST", body, setOf(200)))
    }
    override fun ddnsUpdate(origin: String): RemoteSetup = SecurityParser.remoteSetup(sendJson(origin, "/api/v1/admin/remote/ddns/update", "POST", JSONObject(), setOf(200)))
    override fun ddnsRemove(origin: String): RemoteSetup = SecurityParser.remoteSetup(sendJson(origin, "/api/v1/admin/remote/ddns/remove", "POST", JSONObject(), setOf(200)))

    /** Forgets the session cookie held here, whatever the server says (a logout with the server down). */
    override fun forgetSession(origin: String) {
        val manager = CookieHandler.getDefault() as? CookieManager ?: return
        val uri = runCatching { java.net.URI(origin) }.getOrNull() ?: return
        manager.cookieStore.get(uri).forEach { manager.cookieStore.remove(uri, it) }
    }

    /** Tells the server the token Firebase gave this phone, so that it can push alarms to it (a server with push off answers 409, which is not a failure of the app). */
    override fun registerPush(origin: String, token: String, language: String) {
        val body = JSONObject().put("token", token).apply { if (language.isNotBlank()) put("language", language) }
        request(origin, "/api/v1/push/register", "POST", mapOf("Content-Type" to "application/json"), body.toString(), setOf(200, 201, 409)).disconnect()
    }

    /** Takes the phone's token back (it signs out): by POST, because some HTTP stacks send no body with DELETE. */
    override fun unregisterPush(origin: String, token: String) {
        request(origin, "/api/v1/push/unregister", "POST", mapOf("Content-Type" to "application/json"), JSONObject().put("token", token).toString(), setOf(200)).disconnect()
    }

    override fun closeStudioSession(origin: String) {
        request(origin, "/api/v1/studio/session", "DELETE", emptyMap(), null, setOf(204)).disconnect()
    }

    override fun snapshot(origin: String, cameraId: String) { request(origin, "/api/v1/cameras/${part(cameraId)}/snapshot", "POST", emptyMap(), null, setOf(201)).disconnect() }
    override fun recording(origin: String, cameraId: String, start: Boolean) {
        request(origin, "/api/v1/cameras/${part(cameraId)}/recordings/${if (start) "start" else "stop"}", "POST", emptyMap(), null, setOf(if (start) 202 else 200)).disconnect()
    }
    override fun ptz(origin: String, cameraId: String, command: String) {
        request(origin, "/api/v1/cameras/${part(cameraId)}/ptz", "POST", mapOf("Content-Type" to "application/json"), JSONObject(mapOf("command" to command)).toString(), setOf(200)).disconnect()
    }
    override fun media(origin: String): MediaCatalogue = getJson(origin, "/api/v1/media").let { root ->
        // one item with a field missing is left out, not the whole library
        val items = root.optJSONArray("items").asObjects().filter { it.optStr("id").isNotBlank() && it.optStr("cameraId").isNotBlank() && it.optStr("kind").isNotBlank() && it.optStr("file").isNotBlank() }
            .map { item -> MediaItem(item.optStr("id"), item.optStr("cameraId"), item.optStr("kind"), item.optStr("file"), item.optStr("createdAt"), item.optLong("bytes")) }
        MediaCatalogue(items, root.optJSONArray("activeCameraIds").asStrings().toSet())
    }
    override fun deleteMedia(origin: String, item: MediaItem) {
        val kind = if (item.kind == "snapshot") "snapshots" else "recordings"
        request(origin, "/api/v1/media/${part(item.cameraId)}/${kind}/${part(item.file)}", "DELETE", emptyMap(), null, setOf(204)).disconnect()
    }
    override fun mediaUrl(origin: String, item: MediaItem): String {
        val kind = if (item.kind == "snapshot") "snapshots" else "recordings"
        return "${origin}/api/v1/media/${part(item.cameraId)}/${kind}/${part(item.file)}"
    }
    override fun mjpegUrl(origin: String, id: String): String = "${origin}/api/v1/cameras/${part(id)}/mjpeg"

    /** A ticket to watch one camera (every role may ask for it); the address to open is the origin plus the path the server gives. */
    override fun streamTicket(origin: String, cameraId: String, quality: String): String {
        val asked = if (quality in es.electrohobby3d.armor.CameraQuality.QUALITIES) quality else "auto"
        val connection = request(origin, "/api/v1/cameras/${part(cameraId)}/stream-ticket", "POST", mapOf("Accept" to "application/json", "Content-Type" to "application/json"), JSONObject().put("quality", asked).toString(), setOf(200, 201))
        val path = try { JSONObject(BoundedRead.text(connection.inputStream)).optString("path") } finally { connection.disconnect() }
        require(path.startsWith("/api/v1/cameras/")) { "The server gave no stream ticket" }
        return origin.trimEnd('/') + path
    }

    override fun nodePanelTicket(origin: String, nodeId: String): es.electrohobby3d.armor.OpenedPanel? {
        val connection = try {
            request(origin, "/api/v1/admin/node-panels/${part(nodeId)}/ticket", "POST", mapOf("Accept" to "application/json", "Content-Type" to "application/json"), "{}", setOf(201))
        } catch (error: ElevationRequiredException) {
            throw error
        } catch (error: ArmorApiException) {
            // 404: a server without this route; panel_origin_off: the option is off. In both the panel is the one under the API.
            if (error.code == 404 || (error.code == 409 && error.apiError.code == "panel_origin_off")) return null
            throw error
        }
        val answer = try { JSONObject(BoundedRead.text(connection.inputStream)) } finally { connection.disconnect() }
        return requireNotNull(es.electrohobby3d.armor.NodeServerPanel.ticketed(origin.trimEnd('/'), nodeId, answer.optString("url"), answer.optString("origin"))) { "The server gave no usable address for the panel" }
    }

    /** Tells the server only the word for the signed-in person; any other word is refused here and never sent. */
    override fun setPresence(origin: String, state: String) {
        require(state == "home" || state == "away") { "The presence word is home or away" }
        sendJson(origin, "/api/v1/presence/me", "PUT", JSONObject().put("state", state), setOf(200))
    }

    override fun noticeLevels(origin: String): es.electrohobby3d.armor.NoticeLevels =
        es.electrohobby3d.armor.NoticeLevels.parse(getJson(origin, "/api/v1/notices/me"))
    override fun setNoticeLevel(origin: String, level: Int?): es.electrohobby3d.armor.NoticeLevels =
        es.electrohobby3d.armor.NoticeLevels.parse(sendJson(origin, "/api/v1/notices/me", "PUT", JSONObject().put("min_level", level ?: JSONObject.NULL), setOf(200)))

    /** The still picture of a camera right now, as the bytes the server gives (nothing is saved on the server). */
    override fun cameraStill(origin: String, cameraId: String, limit: Int): ByteArray {
        val connection = request(origin, "/api/v1/cameras/${part(cameraId)}/snapshot", "GET", mapOf("Accept" to "image/jpeg"), null, setOf(200))
        return try { connection.inputStream.use { BoundedRead.bytes(it, limit) } } finally { connection.disconnect() }
    }

    /** Whether this install has the voice gateway, so written and spoken commands work. */
    override fun voiceAvailable(origin: String): Boolean = getJson(origin, "/api/v1/voice/status").optBoolean("available")

    /** One written or spoken command, as text. Arming and disarming need a second turn: send the same phrase again with the token of the first answer. */
    override fun voiceCommand(origin: String, text: String, language: String, confirmation: String?): VoiceReply {
        val body = JSONObject().put("text", text).put("language", language)
        if (confirmation != null) body.put("confirmation", confirmation)
        val connection = request(origin, "/api/v1/voice/command", "POST", mapOf("Content-Type" to "application/json", "Accept" to "application/json"), body.toString(), setOf(200))
        return try { VoiceParser.parse(JSONObject(BoundedRead.text(connection.inputStream))) } finally { connection.disconnect() }
    }

    /** One spoken turn: the sound goes raw with the voice token and the answer is the JSON of the voice reply, read up to the limit of the contract (the spoken answer in base64 is in it). */
    override fun voiceTurn(origin: String, pcm: ByteArray, language: String, voiceToken: String): JSONObject {
        val headers = mapOf("Content-Type" to "audio/L16;rate=16000", "Accept" to "application/json", "X-Armor-Voice-Token" to voiceToken, "X-Armor-Language" to language)
        val connection = request(origin, "/api/v1/voice/turn", "POST", headers, null, setOf(200), pcm)
        return try { JSONObject(BoundedRead.text(connection.inputStream)) } finally { connection.disconnect() }
    }

    /** One spoken turn with the session of the person (no voice token): the sound goes raw to the route of the phone and the answer is the JSON of the voice reply. */
    override fun mobileVoiceTurn(origin: String, pcm: ByteArray, language: String): JSONObject {
        val headers = mapOf("Content-Type" to "audio/L16;rate=16000", "Accept" to "application/json", "X-Armor-Language" to language)
        val connection = request(origin, "/api/v1/voice/mobile-turn", "POST", headers, null, setOf(200), pcm)
        return try { JSONObject(BoundedRead.text(connection.inputStream)) } finally { connection.disconnect() }
    }

    /** A request with a JSON body (or none) whose answer is a JSON object (or nothing). */
    private fun sendJson(origin: String, path: String, method: String, body: JSONObject?, expected: Set<Int>): JSONObject {
        val headers = mapOf("Accept" to "application/json") + if (body != null) mapOf("Content-Type" to "application/json") else emptyMap()
        val connection = request(origin, path, method, headers, body?.toString(), expected)
        return try { JSONObject(BoundedRead.text(connection.inputStream).ifBlank { "{}" }) } finally { connection.disconnect() }
    }

    /** The Android apps the server offers to the local network (GET /api/v1/apps). A server without this answers 404, which is thrown like any refusal. */
    fun appReleases(origin: String): JSONObject = getJson(origin, "/api/v1/apps")

    /** The answer that carries the APK of [app] ("phone" or "watch"); the caller reads it and disconnects. Same pinned certificate and session as every call. */
    fun appFile(origin: String, app: String): HttpURLConnection = request(origin, "/api/v1/apps/" + part(app) + "/apk", "GET", emptyMap(), null, setOf(200))

    private fun getJson(origin: String, path: String): JSONObject {
        val connection = request(origin, path, "GET", mapOf("Accept" to "application/json"), null, setOf(200))
        return try { JSONObject(BoundedRead.text(connection.inputStream)) } finally { connection.disconnect() }
    }
    private fun request(origin: String, path: String, method: String, headers: Map<String, String>, body: String?, expected: Set<Int>, bytes: ByteArray? = null): HttpURLConnection {
        es.electrohobby3d.armor.TrustPins.checkScheme(origin)
        val connection = (URL(origin.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method; connectTimeout = 8_000; readTimeout = 12_000; instanceFollowRedirects = false
            es.electrohobby3d.armor.TrustPins.apply(this, url.host)
            // what the app says it is, so that the history of connections of the server can tell it from Studio and from the other clients (only informative)
            setRequestProperty("X-Armor-Client", "android/${es.electrohobby3d.armor.BuildConfig.VERSION_NAME}")
            headers.forEach { (key, value) -> setRequestProperty(key, value) }
            if (body != null) { doOutput = true; outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) } }
            // no streaming mode: with it a 401 (a wrong voice token) would surface as an HttpRetryException instead of the answer of the server
            else if (bytes != null) { doOutput = true; outputStream.use { it.write(bytes) } }
        }
        val cookieBefore = if (cookieKept != null) sessionCookie(origin) else null
        // the connection is closed whatever goes wrong (a refused connection, a timeout), and the status is read once
        val code = try { connection.responseCode } catch (error: java.io.IOException) { es.electrohobby3d.armor.DiagnosticLog.record(method, path, 0); connection.disconnect(); throw error }
        es.electrohobby3d.armor.DiagnosticLog.record(method, path, code)
        es.electrohobby3d.armor.TrustPins.reached(origin)
        // the server may change the session cookie while it is in use: it is kept where it arrives, whoever asked (the screen, the watch, a button of a notice)
        // (compared with what there was: an HttpOnly cookie is not always readable among the headers of the answer)
        if (code in expected) sessionCookie(origin)?.takeIf { it != cookieBefore }?.let { cookieKept?.invoke(origin, it.first, it.second) }
        if (code !in expected) {
            val detail = try { BoundedRead.head(connection.errorStream).take(180) } catch (_: java.io.IOException) { "" }
            connection.disconnect()
            if (code == 403 && detail.contains("elevation_required")) throw ElevationRequiredException()
            throw ArmorApiException("Server operation failed (HTTP ${code})${if (detail.isBlank()) "" else ": ${detail}"}", code)
        }
        return connection
    }
    /** A piece of a path: a space is %20 (the form encoding of URLEncoder writes "+", which in a path is a plus sign, so "cam 1" went to "cam+1"). */
    private fun part(value: String) = java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")   // the charset by name: the overload that takes a Charset exists only from Android 13
}

private fun JSONArray?.asObjects(): List<JSONObject> = buildList { if (this@asObjects != null) for (index in 0 until length()) optJSONObject(index)?.let(::add) }
private fun JSONArray?.asStrings(): List<String> = buildList { if (this@asStrings != null) for (index in 0 until length()) add(optStr(index)) }
