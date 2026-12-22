// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/network/ArmorApi.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - what the app asks of ARMOR-SERVER, as an interface: the screens and the view model depend on this, the HTTP client is one implementation, a test can be another.
package es.electrohobby3d.armor.network

import es.electrohobby3d.armor.model.*
import org.json.JSONObject

/** What the session of the server tells about the signed-in person and the options in force for the phone. */
data class SessionFacts(val role: String = "", val deviceLock: String = "user", val trustedDevices: Boolean = false, val capabilities: SessionCapabilities = SessionCapabilities.fromRole(role),
    /** The administrator turned on the hidden panic gesture (the option `client.panic_gesture`); without it the app never listens for the gesture. */
    val panicGesture: Boolean = false) {
    companion object {
        /** From the answer of `GET /api/v1/studio/session`. */
        fun parse(json: org.json.JSONObject): SessionFacts {
            val role = json.optJSONObject("user")?.optString("role").orEmpty()
            return SessionFacts(role = role, deviceLock = json.optJSONObject("capabilities")?.optJSONObject("security")?.optString("client.device_lock").orEmpty().ifBlank { "user" }, trustedDevices = json.optJSONObject("capabilities")?.optJSONObject("security")?.optBoolean("client.trusted_devices", false) == true, capabilities = SessionCapabilities.of(json, role),
                panicGesture = json.optJSONObject("capabilities")?.optJSONObject("security")?.optBoolean("client.panic_gesture", false) == true)
        }
    }
}

interface ArmorApi {
    /** The site as Studio designed it (terrain, buildings, radars, cameras); null when no design has been saved yet. */
    fun site(origin: String): SiteDesign?
    fun status(origin: String): ArmorSnapshot
    /** The newest events first; [before] is an event id (only older events are returned). With [after] the events that came after that id, oldest first (a client that polls misses none). */
    fun history(origin: String, limit: Int = 50, before: Long? = null, after: Long? = null): List<ArmorEvent>
    /** What would leave the perimeter blind or noisy, asked before arming. */
    fun preflight(origin: String): es.electrohobby3d.armor.model.Preflight
    /** Reachability of every configured camera, by id. */
    fun cameraStatus(origin: String): List<CameraHealth>
    fun cameraViews(origin: String): List<CameraView>
    /** Arm or disarm the system; the server audits it with the signed-in user's name. Disarming carries the PIN of the user when there is one to type. */
    fun setMode(origin: String, mode: String, pin: String? = null): ArmorSnapshot
    fun armingModes(origin: String): es.electrohobby3d.armor.model.ArmingModesView
    fun setArmingMode(origin: String, mode: String, pin: String? = null, confirmUnassigned: Boolean = false): ArmorSnapshot
    /** Active alarms first (raised and not yet cleared, or cleared but waiting for a person), then the closed record. */
    fun alarms(origin: String): Pair<List<Alarm>, List<Alarm>>
    fun acknowledgeAlarm(origin: String, id: String)
    fun acknowledgeAllAlarms(origin: String)
    /** Says an alarm was a false alarm (true) or takes the mark back (null); an operator or an administrator. An older server does not answer. */
    fun markFalseAlarm(origin: String, id: String, value: Boolean?): Unit = throw UnsupportedOperationException()
    /** Every inverter and battery that has reported, the declared ones still waiting, and the sums; an operator session is needed. */
    fun solar(origin: String): SolarOverview
    /** The battery stacks whose readings the server is refusing; empty when it does not say (an older server, or an account that may not ask). */
    fun refusedBatteries(origin: String): List<es.electrohobby3d.armor.model.RefusedBattery> = emptyList()
    /** The cell gap at the last full charges and the state of the reader of an inverter's Wi-Fi dongle; what an older server or an account that may not ask does not say is left out. */
    fun solarExtras(origin: String): es.electrohobby3d.armor.model.SolarExtras = es.electrohobby3d.armor.model.SolarExtras()
    /** What has hours in the long-term energy accounting, and what a subject took and gave per period; an operator session is needed. An older server does not answer. */
    /** The declared installation of the energy accounting, and the comparison of the last seven days of the inverters with their groups; read only. An older server does not answer. */
    fun energyTopology(origin: String): es.electrohobby3d.armor.model.EnergyTopologyView = throw UnsupportedOperationException()
    fun energyCheck(origin: String): es.electrohobby3d.armor.model.EnergyCheckAnswer = throw UnsupportedOperationException()
    fun energySubjects(origin: String): List<es.electrohobby3d.armor.model.EnergySubject> = throw UnsupportedOperationException()
    fun energyHistory(origin: String, query: es.electrohobby3d.armor.model.EnergyQuery): es.electrohobby3d.armor.model.EnergyAnswer = throw UnsupportedOperationException()
    /** What the server kept of one piece of solar equipment: a stack or an inverter, or with a module one battery and its cells; an operator session is needed. */
    fun solarHistory(origin: String, request: es.electrohobby3d.armor.model.HistoryRequest): es.electrohobby3d.armor.model.SolarHistory = throw UnsupportedOperationException()
    fun electrical(origin: String): es.electrohobby3d.armor.model.ElectricalOverview
    /** The battery operations of the last weeks, newest first, and whether the server lets anything be written at all; an administrator's. */
    fun batteryOperations(origin: String): es.electrohobby3d.armor.model.BatteryOverview
    /** Step one of writing to a battery: the server asks the node to read it and check everything; the answer is the operation, still being checked. The typed serial number must be the battery's. */
    fun batteryArm(origin: String, node: String, port: Int, op: String, output: String?, state: String?, serial: String): es.electrohobby3d.armor.model.BatteryOperationView
    fun batteryOperation(origin: String, id: String): es.electrohobby3d.armor.model.BatteryOperationView
    /** Step two: the operation must be armed; the serial number is typed again. */
    fun batteryExecute(origin: String, id: String, serial: String): es.electrohobby3d.armor.model.BatteryOperationView
    fun batteryCancel(origin: String, id: String): es.electrohobby3d.armor.model.BatteryOperationView
    /** The battery service mode: whether it is on, the sessions that are open and the last that ended, and the orders waiting; an older server has no such route and the call fails. */
    fun serviceBoard(origin: String): es.electrohobby3d.armor.model.ServiceBoard = throw ArmorApiException("Server operation failed (HTTP 404)", 404)
    /** Gives one order of the service mode (the body is made by ServiceOrders); the server answers 202 with the order that is waiting for the node's answer. */
    fun serviceOrder(origin: String, body: org.json.JSONObject): es.electrohobby3d.armor.model.ServiceOrder = throw ArmorApiException("Server operation failed (HTTP 404)", 404)
    /** The book of the battery modules by serial number, with the history of each. */
    fun batteryBook(origin: String): List<es.electrohobby3d.armor.model.BookEntry> = throw ArmorApiException("Server operation failed (HTTP 404)", 404)
    /** The alarm nodes (ARMOR-NODE-ALARM): each panel's phase and mode, its zones and its last events; an operator session is needed. */
    fun alarmPanels(origin: String): es.electrohobby3d.armor.model.AlarmPanelsOverview
    /** The arming modes (Away, Home, Night, the owner's own) the server keeps; any signed-in session may read them. */
    fun armProfiles(origin: String): List<es.electrohobby3d.armor.model.ArmProfileView>
    /** Every device and app the server has seen (the Connections list of the history); the addresses come only for an administrator. */
    fun connections(origin: String): List<es.electrohobby3d.armor.model.ConnectionClient>
    fun nodeHealth(origin: String): es.electrohobby3d.armor.model.NodeHealthOverview
    /** Gives one order (restart, pause, resume, standby, identify, diagnostics, maintenance_on, maintenance_off) to one node; an administrator who proved themselves a moment ago. [confirm] is the node's name where it is asked. */
    fun nodeControl(origin: String, nodeId: String, operation: String, confirm: String?, durationS: Int?): es.electrohobby3d.armor.model.ControlOperationView
    /** The same order to every node that reports; [mode] is "now" or "rolling" (only a restart can be rolling); [confirm] is the word RESTART, PAUSE or STANDBY where it is asked. */
    fun nodesControl(origin: String, operation: String, mode: String, confirm: String?, durationS: Int?): es.electrohobby3d.armor.model.ControlOperationView
    /** The orders of the last weeks with a line per node; never a token. */
    fun nodeControlOperations(origin: String): List<es.electrohobby3d.armor.model.ControlOperationView>
    fun nodeControlOperation(origin: String, id: String): es.electrohobby3d.armor.model.ControlOperationView
    /** Whether updating the programs of the machine from the phone is switched on (here and on the maintenance helper) and which programs can be updated; an administrator. */
    fun machineUpdateState(origin: String): es.electrohobby3d.armor.model.MachineUpdateState
    /** Step one: what is installed against the newest release of [project]; nothing changes. When an update is available the answer carries a plan that is good once and for a few minutes. */
    fun machineUpdatePreview(origin: String, project: String): es.electrohobby3d.armor.model.MachineUpdatePreview
    /** Step two: updates [project] with the plan of its preview; [confirm] is the name typed again, [code] the one-time code of the administrator when there is one (passed on, never kept). Returns the id of the job. */
    fun machineUpdateApply(origin: String, project: String, planId: String, confirm: String, code: String?): String
    /** The steps, percentage and log of the job an apply started, from the log line [since] on. */
    fun machineUpdateJob(origin: String, id: String, since: Int): es.electrohobby3d.armor.model.MachineJobView
    fun alarmCommands(origin: String): es.electrohobby3d.armor.model.AlarmCommandsStatus
    /** Arms a panel (mode "away" or "stay", optionally leaving out the open zones) or disarms it (mode null, with the PIN of the signed-in user when there is one). The server checks the PIN and never sends it to the node. */
    fun sendAlarmCommand(origin: String, node: String, mode: String?, force: Boolean, pin: String? = null, profile: String? = null)
    /** Silences the siren of a panel with the system still armed (the alarm stays latched): the PIN of the signed-in user, checked by the server like a disarm PIN and never sent to the node. */
    fun silenceAlarmSiren(origin: String, node: String, pin: String? = null)
    /** The local network as the ARMOR-NETWORK nodes see it: the internet, the devices with the names an administrator gave them, the events and the outages. */
    fun network(origin: String): es.electrohobby3d.armor.model.NetworkOverview
    fun services(origin: String): es.electrohobby3d.armor.model.ServicesOverview
    /** Asks the network node to sweep the network now, for the node finder. */
    fun scanNetworkNow(origin: String)
    /** Forgets a node that was taken away, with its health warnings (an administrator only; a node the server no longer knows is not a failure). */
    fun forgetNode(origin: String, id: String) {}
    fun devices(origin: String): List<SiteDevice>
    /** [command] is "on", "off" or "toggle"; the server refuses it for a sensor. */
    fun commandDevice(origin: String, id: String, command: String, confirm: Boolean = false)
    /** The server's session cookie as it stands now (it is renewed while in use), to keep between launches; null when there is none. */
    fun sessionCookie(origin: String): Pair<String, String>?
    fun restoreSessionCookie(origin: String, name: String, value: String)
    fun studioSessionActive(origin: String): Boolean
    /** The role of the signed-in user ("admin", "operator", "viewer"), empty when the server does not say. */
    fun studioRole(origin: String): String
    /** The role and what the server asks of the phone's lock, in one request; an older server says nothing and then the person decides. */
    fun sessionFacts(origin: String): SessionFacts = SessionFacts(role = studioRole(origin))
    /** Sends the human login only once; the server returns an HttpOnly session cookie. */
    fun openStudioSession(origin: String, username: String, password: String)
    /** Like [openStudioSession] but tells when the second factor is asked. */
    fun signIn(origin: String, username: String, password: String): SignIn
    /** The second step: the challenge of the first and the code of the app (or a recovery code). */
    fun completeSignIn(origin: String, challenge: String, code: String)
    fun mySessions(origin: String): List<SessionInfo>
    /** Registers this phone as a trusted one with the public half of its key (base64 DER); the server's id for it. A server that is not offering it answers 404. */
    fun trustRegister(origin: String, name: String, publicKey: String): String = throw UnsupportedOperationException("trustRegister")
    /** A one-time value for the phone to sign (no session needed). */
    fun trustChallenge(origin: String, id: String): String = throw UnsupportedOperationException("trustChallenge")
    /** Gives the signature (base64 DER) of the challenge; the server opens a session and its cookie becomes the one of the client. */
    fun trustSession(origin: String, id: String, challenge: String, signature: String): Unit = throw UnsupportedOperationException("trustSession")
    /** Ends this phone as a trusted one. */
    fun trustRemove(origin: String, id: String): Unit = throw UnsupportedOperationException("trustRemove")
    /** The summary of a day in a language, for administrators and operators; the server refuses (404 off, 403 role, 503 not set up...) with a code that [es.electrohobby3d.armor.model.ReportRefusal] turns into words. */
    fun dailySummary(origin: String, date: String, language: String): es.electrohobby3d.armor.model.DailySummaryView = throw UnsupportedOperationException("dailySummary")
    /** The activity heat map of a camera (the only one when [camera] is null) with its picture. */
    fun heatmap(origin: String, camera: String?): es.electrohobby3d.armor.model.HeatmapView = throw UnsupportedOperationException("heatmap")
    fun endSession(origin: String, id: String)
    fun endOtherSessions(origin: String)
    fun totpState(origin: String): TotpInfo
    fun totpSetup(origin: String, password: String): Pair<String, String>
    fun totpEnable(origin: String, code: String): List<String>
    fun totpDisable(origin: String, password: String)
    /** A new proof of identity (the password, or a code of the app), good for a few minutes for the critical actions. */
    fun elevate(origin: String, password: String, code: String)
    fun remoteCheck(origin: String): RemoteInfo
    fun remoteSetup(origin: String): RemoteSetup
    fun vpnSetup(origin: String, endpoint: String, port: Int, lan: String, routeLan: String): RemoteSetup
    fun vpnAddPeer(origin: String, name: String, fullTunnel: Boolean): PeerConfig
    fun vpnShowPeer(origin: String, name: String): PeerConfig
    fun vpnRemovePeer(origin: String, name: String)
    fun ddnsSetup(origin: String, provider: String, domain: String, token: String, zone: String, record: String, url: String): RemoteSetup
    fun ddnsUpdate(origin: String): RemoteSetup
    fun ddnsRemove(origin: String): RemoteSetup
    /** Forgets the session cookie held here, whatever the server says (a logout with the server down). */
    fun forgetSession(origin: String)
    /** Tells the server the token Firebase gave this phone, so that it can push alarms to it (a server with push off answers 409, which is not a failure of the app). `language` is the one the app is in: the server tells the notice of an alarm in it. */
    fun registerPush(origin: String, token: String, language: String = "")
    /** Takes the phone's token back (it signs out): by POST, because some HTTP stacks send no body with DELETE. */
    fun unregisterPush(origin: String, token: String)
    fun closeStudioSession(origin: String)
    fun snapshot(origin: String, cameraId: String)
    fun recording(origin: String, cameraId: String, start: Boolean)
    fun ptz(origin: String, cameraId: String, command: String)
    fun media(origin: String): MediaCatalogue
    fun deleteMedia(origin: String, item: MediaItem)
    fun mediaUrl(origin: String, item: MediaItem): String
    fun mjpegUrl(origin: String, id: String): String
    /** A ticket to watch one camera (every role may ask for it); the address to open is the origin plus the path the server gives. [quality] is what the app asks for explicitly: "low" (the lighter picture), "normal" or "auto" (the server decides by where the person came from). */
    fun streamTicket(origin: String, cameraId: String, quality: String = "auto"): String
    /**
     * The panel of a node on the origin of its own (POST /api/v1/admin/node-panels/{id}/ticket, an administrator): a ticket of one use, good for seconds. Null when this server serves the
     * panels under its own API (the option panel.separate_origin is off, or the server is older), so the app opens them there as before.
     */
    fun nodePanelTicket(origin: String, nodeId: String): es.electrohobby3d.armor.OpenedPanel?
    /** Tells the server only the word "home" or "away" for the signed-in person (PUT /api/v1/presence/me, behind the option presence.by_user). The position of the phone is never sent. */
    fun setPresence(origin: String, state: String)
    /** The minimum notice level of the signed-in person (GET /api/v1/notices/me). */
    fun noticeLevels(origin: String): es.electrohobby3d.armor.NoticeLevels = throw UnsupportedOperationException()
    /** Chooses it (PUT /api/v1/notices/me); null goes back to the one of the server. */
    fun setNoticeLevel(origin: String, level: Int?): es.electrohobby3d.armor.NoticeLevels = throw UnsupportedOperationException()
    /** The still picture of a camera right now (GET /api/v1/cameras/{id}/snapshot, an operator): the bytes of a JPEG, read up to [limit]; a bigger one fails like a lost connection. */
    fun cameraStill(origin: String, cameraId: String, limit: Int = 1_500_000): ByteArray
    /** Whether this install has the voice gateway, so written and spoken commands work. */
    fun voiceAvailable(origin: String): Boolean
    /** One written or spoken command, as text. Arming and disarming need a second turn: send the same phrase again with the token of the first answer. */
    fun voiceCommand(origin: String, text: String, language: String, confirmation: String?): VoiceReply
    /**
     * One spoken turn: [pcm] is 16 kHz 16-bit little-endian mono sound, sent raw to `POST /api/v1/voice/turn` with the voice token (not the session) and the language. The answer is the JSON
     * of the voice reply (`heard`, `reply`, `audio?`, `challenge?`) as the server gave it; the caller reads it with the contract parser. Used only while the person's switch for it is on.
     */
    fun voiceTurn(origin: String, pcm: ByteArray, language: String, voiceToken: String): JSONObject
    /**
     * The same spoken turn with the SESSION of the person instead of the voice token: the sound goes raw to `POST /api/v1/voice/mobile-turn`. The server answers 403 `mobile_voice_disabled` until an
     * administrator turns on the option "Voice commands from the phone" in Studio, and never to a viewer. The answer is the JSON of the voice reply, as for [voiceTurn].
     */
    fun mobileVoiceTurn(origin: String, pcm: ByteArray, language: String): JSONObject
    /**
     * The hidden panic gesture: `POST /api/v1/alarm/panic-gesture` raises the silent duress alarm of the signed-in person. The server answers the same `{ok:true}` whether an alarm was raised or the quiet time
     * had not ended, and 404 while the administrator has the option off (the caller then forgets the gesture). Nothing of it is kept in the diagnostic log.
     */
    fun panicGesture(origin: String)
}
