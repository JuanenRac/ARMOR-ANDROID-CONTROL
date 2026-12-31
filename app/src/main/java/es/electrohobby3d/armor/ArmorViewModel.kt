// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/ArmorViewModel.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - lifecycle-aware operator and monitoring state.
package es.electrohobby3d.armor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.content.Context
import es.electrohobby3d.armor.model.Alarm
import es.electrohobby3d.armor.model.MachineJobView
import es.electrohobby3d.armor.model.MachineUpdateParser
import es.electrohobby3d.armor.model.ArmorEvent
import es.electrohobby3d.armor.model.SiteDevice
import es.electrohobby3d.armor.model.ArmorSnapshot
import es.electrohobby3d.armor.model.CameraView
import es.electrohobby3d.armor.model.MediaCatalogue
import es.electrohobby3d.armor.network.ArmorApi
import es.electrohobby3d.armor.network.ArmorApiClient
import es.electrohobby3d.armor.network.SessionFacts
import es.electrohobby3d.armor.network.SessionCapabilities
import es.electrohobby3d.armor.network.CapabilityAction
import es.electrohobby3d.armor.network.WeatherApiClient
import es.electrohobby3d.armor.model.Forecast
import es.electrohobby3d.armor.model.AirQuality
import es.electrohobby3d.armor.model.Place
import es.electrohobby3d.armor.model.PendingVoice
import es.electrohobby3d.armor.model.VoiceMessage
import es.electrohobby3d.armor.model.VoiceParser
import es.electrohobby3d.armor.model.VoiceUiState
import es.electrohobby3d.armor.network.ArmorApiException
import es.electrohobby3d.armor.network.ElevationRequiredException
import es.electrohobby3d.armor.network.SignIn
import es.electrohobby3d.armor.model.SecurityParser
import es.electrohobby3d.armor.model.SessionInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class WeatherUiState(
    val place: Place? = null, val forecast: Forecast? = null, val air: AirQuality? = null, val loading: Boolean = false, val error: String? = null, val results: List<Place> = emptyList(),
)

data class MonitorUiState(
    /** The role of the signed-in user; a viewer only looks. */
    val role: String = "",
    /** What the server says this person may do (null: not told yet, or a state built without a session; then the role decides). */
    val capabilities: SessionCapabilities? = null,
    /** What the server asks of the phone's lock: "user" (the person decides), "sensitive" or "always". */
    val deviceLock: String = "user",
    /** Whether the server lets a phone register as a trusted one (the option of the administrator). */
    val trustedDevices: Boolean = false,
    /** Whether the server offers the hidden panic gesture (the option of the administrator, off by default). */
    val panicGesture: Boolean = false,
    val loading: Boolean = false,
    val snapshot: ArmorSnapshot = ArmorSnapshot(),
    val cameras: List<CameraView> = emptyList(),
    val media: MediaCatalogue = MediaCatalogue(),
    val events: List<ArmorEvent> = emptyList(),
    /** Camera id to "online" / "offline" / "unknown", from the server's watchdog. */
    val cameraHealth: Map<String, String> = emptyMap(),
    /** Alarms waiting for a person or not yet cleared, and the closed record; empty against a server that predates alarms. */
    val alarms: List<Alarm> = emptyList(),
    val closedAlarms: List<Alarm> = emptyList(),
    val devices: List<SiteDevice> = emptyList(),
    /** Solar inverters and batteries; null until the server has answered (an older server never does). */
    val solar: es.electrohobby3d.armor.model.SolarOverview? = null,
    /** The battery stacks the server is refusing to read. */
    val refusedBatteries: List<es.electrohobby3d.armor.model.RefusedBattery> = emptyList(),
    val solarExtras: es.electrohobby3d.armor.model.SolarExtras? = null,
    /** The alarm panels (ARMOR-NODE-ALARM nodes); null until the server has answered (an older server never does). */
    val alarmPanels: es.electrohobby3d.armor.model.AlarmPanelsOverview? = null,
    /** The arming modes of the server (Away, Home, Night); null until it has answered, and while it is off (or an older server) the app arms and disarms as it always did. */
    val armingModes: es.electrohobby3d.armor.model.ArmingModesView? = null,
    /** The arming modes of the alarm panels (Away, Home, Night, the owner's own). */
    val armProfiles: List<es.electrohobby3d.armor.model.ArmProfileView> = emptyList(),
    /** The devices and apps that connect to the server; null until the server has answered (an older server never does). */
    val connections: List<es.electrohobby3d.armor.model.ConnectionClient>? = null,
    /** The health of the nodes; null until the server has answered. */
    val nodeHealth: es.electrohobby3d.armor.model.NodeHealthOverview? = null,
    /** Whether the server may arm and disarm the panels, and the latest results of the commands. */
    val alarmCommands: es.electrohobby3d.armor.model.AlarmCommandsStatus = es.electrohobby3d.armor.model.AlarmCommandsStatus(),
    /** The electrical nodes' meters; null until the server has answered (an older server never does). */
    val electrical: es.electrohobby3d.armor.model.ElectricalOverview? = null,
    /** The local network as the ARMOR-NETWORK nodes see it; null until the server has answered (an older server never does). */
    val network: es.electrohobby3d.armor.model.NetworkOverview? = null,
    /** Every service of the system and field node, running or not; null until the server has answered (an older server never does). */
    val services: es.electrohobby3d.armor.model.ServicesOverview? = null,
    /** The weather menu: its own place, forecast and air quality, nothing to do with ARMOR-SERVER. */
    val weather: WeatherUiState = WeatherUiState(),
    /** The site as Studio designed it, for the radar screen; [siteLoaded] tells "not asked yet" from "no design saved". */
    val site: es.electrohobby3d.armor.model.SiteDesign? = null,
    val siteLoaded: Boolean = false,
    val authenticated: Boolean = false,
    /** Whether the server has told what this person may do; until it does, it is asked again on each pass. */
    val factsKnown: Boolean = false,
    /** Grows every few passes without an answer, so that the other address of the house is looked for again. */
    val silentRound: Int = 0,
    /** The server has not answered at all for a few passes: the address in use may be the wrong one for where the phone is. */
    val silent: Boolean = false,
    /** When the server last answered a full reading (0: never), in milliseconds since 1970. */
    val lastReadAt: Long = 0L,
    val message: String? = null,
) {
    /** Whether the person may do [action]: what the server announced, else what the role allowed before it announced anything; an empty role ("not told yet") may everything but the administration. */
    fun can(action: String): Boolean = capabilities?.can(action)
        ?: if (role.isEmpty()) action !in setOf(CapabilityAction.ADMINISTER, CapabilityAction.MANAGE_USERS, CapabilityAction.SECURITY_SETTINGS) else SessionCapabilities.fromRole(role).can(action)
    val readOnly: Boolean get() = !can(CapabilityAction.OPERATE)   // a viewer and a wall panel (which may read, arm, disarm and acknowledge, and nothing else) only look, and so does any role this app does not know; an empty role is "not told yet"
    /** Only an administrator may arm and disarm the alarm panels from the server. */
    val isAdmin: Boolean get() = can(CapabilityAction.ADMINISTER)
}

class ArmorViewModel(private val client: ArmorApi = SharedFeed.api, private val weatherClient: WeatherApiClient = WeatherApiClient()) : ViewModel() {
    /** Grows when an order is sent and when it ends: a reading that was under way meanwhile is older than the answer of the order and is not shown. */
    private val orderEpoch = java.util.concurrent.atomic.AtomicInteger()

    private inline fun <R> ordering(order: () -> R): R {
        orderEpoch.incrementAndGet()
        try { return order() } finally { orderEpoch.incrementAndGet() }
    }

    private val _state = MutableStateFlow(MonitorUiState())
    val state: StateFlow<MonitorUiState> = _state.asStateFlow()
    private val _noticeLevels = MutableStateFlow<NoticeLevels?>(null)
    val noticeLevels: StateFlow<NoticeLevels?> = _noticeLevels.asStateFlow()

    private val _voice = MutableStateFlow(VoiceUiState())
    /** The conversation of the Assistant screen (written and spoken commands). */
    val voice: StateFlow<VoiceUiState> = _voice.asStateFlow()

    /** Asks the server whether this install has the voice gateway. */
    fun checkVoice(origin: String) {
        if (ServerEndpoint.parse(origin) == null) return
        viewModelScope.launch {
            val available = runCatching { withContext(Dispatchers.IO) { client.voiceAvailable(origin) } }.getOrNull()
            _voice.value = _voice.value.copy(available = available)
        }
    }

    fun clearVoice() { _voice.value = _voice.value.copy(messages = emptyList()) }

    private val _spoken = MutableStateFlow(SpokenTurnUiState())
    /** The spoken turn of the Assistant: microphone open, sound on its way, the number to say. Idle until the person turns the switch on and taps the microphone. */
    val spoken: StateFlow<SpokenTurnUiState> = _spoken.asStateFlow()
    @Volatile private var stopListening = false

    /**
     * One spoken turn: [controller] checks the switch, the voice token and the permission, records until [stopSpokenTurn] (or ten seconds), sends the sound and reads the answer. What was heard
     * and answered goes in the conversation; the number of the challenge mode, when the server gave one, is shown by [spoken] until it expires. [say] is called with the answer, for the phone's voice.
     */
    fun startSpokenTurn(origin: String, controller: SpokenTurnController, say: (String) -> Unit = {}) {
        if (viewerRefused()) return
        if (_spoken.value.active) return
        if (ServerEndpoint.parse(origin) == null) { _spoken.value = SpokenTurnUiState(notice = tr("Configura el servidor en Ajustes.")); return }
        stopListening = false
        _spoken.value = SpokenTurnUiState(listening = true)
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { controller.run(origin, Tr.voiceLanguage()) { stopListening } }
            finishSpokenTurn(outcome, say)
        }
    }

    /** The person tapped the microphone again: the recording ends and the sound is sent. */
    fun stopSpokenTurn() {
        stopListening = true
        if (_spoken.value.listening) _spoken.value = _spoken.value.copy(listening = false, sending = true)
    }

    /** The microphone permission was refused when the person asked for a turn. */
    fun spokenTurnRefused(controller: SpokenTurnController) { finishSpokenTurn(controller.permissionRefused(), {}) }

    /** The number is gone (its time is up, or the person left the screen). */
    fun clearChallenge() { if (_spoken.value.challenge != null) _spoken.value = _spoken.value.copy(challenge = null) }

    private fun finishSpokenTurn(outcome: SpokenTurnOutcome, say: (String) -> Unit) {
        if (outcome is SpokenTurnOutcome.Answered) {
            // The number is shown, never said: if the reply carried it, the phone does not read it aloud.
            if (outcome.challenge == null || !outcome.reply.contains(outcome.challenge.number)) say(outcome.reply)
            _voice.value = _voice.value.copy(messages = _voice.value.messages + VoiceMessage(true, outcome.heard) + VoiceMessage(false, outcome.reply))
            _spoken.value = SpokenTurnUiState(challenge = outcome.challenge)
        } else {
            _spoken.value = SpokenTurnUiState(notice = SpokenTurnText.notice(outcome))
        }
    }

    /** The person did not confirm: the question is closed (the token would expire by itself) and nothing was done. */
    fun cancelVoice() {
        _voice.value = _voice.value.copy(messages = _voice.value.messages.map { if (it.pending != null) it.copy(pending = null) else it } + VoiceMessage(false, tr("Cancelado: no he hecho nada.")))
    }

    /**
     * Sends a command (what was typed, or what the phone's speech recognition heard). [confirm] is the command whose second turn this is; its token goes with the phrase.
     * What comes back is added to the conversation, and when the server carried something out the state of the system is read again.
     * [spoken] is called with the sentence to say, for the voice of the phone.
     */
    fun sendVoice(origin: String, text: String, language: String = Tr.voiceLanguage(), confirm: PendingVoice? = null, spoken: (String) -> Unit = {}) {
        if (viewerRefused()) return
        val phrase = (confirm?.text ?: text).trim()
        if (phrase.isEmpty() || _voice.value.busy) return
        if (ServerEndpoint.parse(origin) == null) { _voice.value = _voice.value.copy(messages = _voice.value.messages + VoiceMessage(false, tr("Configura el servidor en Ajustes."), problem = true)); return }
        // The person's words go in the conversation (a confirmation is shown as a tap, not as words), and the question that was waiting is closed.
        val before = _voice.value.messages.map { if (it.pending != null) it.copy(pending = null) else it }
        _voice.value = _voice.value.copy(busy = true, messages = if (confirm == null) before + VoiceMessage(true, phrase) else before)
        viewModelScope.launch {
            val answer = runCatching { withContext(Dispatchers.IO) { ordering { client.voiceCommand(origin, phrase, language, confirm?.token) } } }
            val message = answer.fold(
                onSuccess = { reply ->
                    val pending = reply.confirmationToken?.let { PendingVoice(phrase, it) }
                    val line = VoiceParser.lineFor(reply)
                    spoken(line)
                    VoiceMessage(false, line, pending = pending, problem = reply.outcome == "not-understood" || reply.outcome == "confirmation-refused") to reply.executed
                },
                onFailure = { error -> VoiceMessage(false, VoiceParser.errorText(error.message), problem = true) to false },
            )
            _voice.value = _voice.value.copy(busy = false, messages = _voice.value.messages + message.first)
            if (message.second) runCatching { withContext(Dispatchers.IO) { refreshInternal(origin, false) } }
        }
    }

    /** The site design for the radar screen (once, and again when asked). A server that predates it, or has no design, leaves it empty. */
    suspend fun loadSite(origin: String) = withContext(Dispatchers.IO) {
        runCatching { client.site(origin) }.onSuccess { site -> _state.update { it.copy(site = site, siteLoaded = true) } }.onFailure { _state.update { it.copy(siteLoaded = true) } }
    }

    /** Only the nodes' state, quickly, for the live radar: the targets move every second. A failure is ignored; the next pass tries again. */
    suspend fun pollRadar(origin: String) = withContext(Dispatchers.IO) {
        val epoch = orderEpoch.get()
        runCatching { client.status(origin) }.onSuccess { value -> _state.update { if (epoch == orderEpoch.get()) it.copy(snapshot = value) else it } }
    }

    /** The solar equipment, quickly, while the Solar screen is open. A failure is ignored; the next pass tries again. */
    suspend fun pollSolar(origin: String) = withContext(Dispatchers.IO) {
        runCatching { client.solar(origin) }.onSuccess { value -> _state.update { it.copy(solar = value) } }
        runCatching { client.refusedBatteries(origin) }.onSuccess { value -> _state.update { it.copy(refusedBatteries = value) } }
        runCatching { client.solarExtras(origin) }.onSuccess { value -> _state.update { it.copy(solarExtras = value) } }
    }

    fun reloadSolar(origin: String) { viewModelScope.launch { pollSolar(origin) } }

    /** The history behind the charts of the Solar screen; null when it could not be read (the screen says so and asks again). */
    /** The subjects of the energy accounting; null when the server does not answer (an older one, or an account that may not ask). */
    suspend fun energySubjects(origin: String) = withContext(Dispatchers.IO) { runCatching { client.energySubjects(origin) }.getOrNull() }
    suspend fun energyTopology(origin: String) = withContext(Dispatchers.IO) { runCatching { client.energyTopology(origin) }.getOrNull() }
    suspend fun energyCheck(origin: String) = withContext(Dispatchers.IO) { runCatching { client.energyCheck(origin) }.getOrNull() }
    suspend fun energyHistory(origin: String, query: es.electrohobby3d.armor.model.EnergyQuery) = withContext(Dispatchers.IO) { runCatching { client.energyHistory(origin, query) }.getOrNull() }

    suspend fun solarHistory(origin: String, request: es.electrohobby3d.armor.model.HistoryRequest) = withContext(Dispatchers.IO) { runCatching { client.solarHistory(origin, request) }.getOrNull() }

    // ---- battery maintenance (administrators): the operations on a Pylontech battery through its gateway node ----
    private val _battery = MutableStateFlow(BatteryUiState())
    val battery: StateFlow<BatteryUiState> = _battery.asStateFlow()

    private fun batteryCall(what: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            _battery.update { it.copy(busy = true, message = null) }
            runCatching { withContext(Dispatchers.IO) { block() } }
                .onFailure { error ->
                    if (error is ElevationRequiredException) {   // a new proof of identity, always for this: then the same action by itself
                        retryAfterElevation = { batteryCall(what, block) }
                        _security.update { it.copy(elevationNeeded = true, elevationError = null, elevationOrder = what) }
                        _battery.update { it.copy(busy = false) }
                    } else _battery.update { it.copy(busy = false, message = batteryErrorText(error)) }
                }
                .onSuccess { _battery.update { it.copy(busy = false) } }
        }
    }

    fun loadBattery(origin: String) = batteryCall(tr("Ver las operaciones de batería")) { val value = client.batteryOperations(origin); _battery.update { it.copy(overview = value) } }

    /** The operation on its way, and the list, while the screen is open. A failure is ignored; the next pass tries again. */
    suspend fun pollBattery(origin: String) = withContext(Dispatchers.IO) {
        val current = _battery.value.active
        if (current != null && current.active) runCatching { client.batteryOperation(origin, current.id) }.onSuccess { value -> _battery.update { it.copy(active = value) } }
        runCatching { client.batteryOperations(origin) }.onSuccess { value -> _battery.update { it.copy(overview = value) } }
    }

    fun armBattery(origin: String, node: String, port: Int, op: String, output: String, state: String, serial: String) = batteryCall(tr("Preparar una operación de batería")) {
        val armed = client.batteryArm(origin, node, port, op, output, state, serial)
        _battery.update { it.copy(active = armed) }
    }
    fun executeBattery(origin: String, serial: String) = confirmed(tr("Operar una batería"), { text -> _battery.update { it.copy(message = text) } }) {
        batteryCall(tr("Operar una batería")) {
            val current = _battery.value.active ?: return@batteryCall
            val started = client.batteryExecute(origin, current.id, serial)
            _battery.update { it.copy(active = started) }
        }
    }
    fun cancelBattery(origin: String) = batteryCall(tr("Cancelar una operación de batería")) {
        val current = _battery.value.active ?: return@batteryCall
        val next = client.batteryCancel(origin, current.id)
        _battery.update { it.copy(active = next) }
    }
    fun openBattery(operation: es.electrohobby3d.armor.model.BatteryOperationView) { _battery.update { it.copy(active = operation, message = null) } }
    fun newBatteryOperation() { _battery.update { it.copy(active = null, message = null) } }

    // ---- battery service mode (administrators and operators): a group in service while a module is taken away, replaced, added or moved to another group ----
    private val _service = MutableStateFlow(ServiceUiState())
    val service: StateFlow<ServiceUiState> = _service.asStateFlow()

    private fun serviceCall(what: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            _service.update { it.copy(busy = true, message = null) }
            runCatching { withContext(Dispatchers.IO) { block() } }
                .onFailure { error ->
                    if (error is ElevationRequiredException) {   // a new proof of identity, then the same order by itself
                        retryAfterElevation = { serviceCall(what, block) }
                        _security.update { it.copy(elevationNeeded = true, elevationError = null, elevationOrder = what) }
                        _service.update { it.copy(busy = false) }
                    } else _service.update { it.copy(busy = false, message = serviceErrorText(error)) }
                }
                .onSuccess { _service.update { it.copy(busy = false) } }
        }
    }

    /** The sessions, the orders and the book, read at once (the screen opens, or the person asks again). */
    fun loadService(origin: String) = serviceCall(tr("Ver el modo de servicio de baterías")) { refreshService(origin, true) }

    /** The same while the screen is open: a failure is ignored and the next pass tries again. */
    suspend fun pollService(origin: String) = withContext(Dispatchers.IO) { runCatching { refreshService(origin, false) } }

    private fun refreshService(origin: String, withBook: Boolean) {
        val board = client.serviceBoard(origin)
        val book = if (withBook || _service.value.book == null) runCatching { client.batteryBook(origin) }.getOrNull() else _service.value.book
        _service.update { it.copy(board = board, book = book, loaded = true) }
    }

    /** Gives one order of the service mode; [then] receives the order the server queued. */
    fun giveServiceOrder(origin: String, body: org.json.JSONObject, then: (es.electrohobby3d.armor.model.ServiceOrder) -> Unit = {}) = serviceCall(tr("Dar una orden del modo de servicio")) {
        val order = client.serviceOrder(origin, body)
        _service.update { it.copy(lastOrder = order) }
        then(order)
        refreshService(origin, false)
    }

    fun serviceMessage(text: String?) { _service.update { it.copy(message = text) } }

    // ---- node control (administrators): restart, pause, standby, identify, diagnostics and maintenance of one node or of all ----
    private val _control = MutableStateFlow(NodeControlUiState())
    val control: StateFlow<NodeControlUiState> = _control.asStateFlow()

    private fun controlCall(what: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            _control.update { it.copy(busy = true, message = null) }
            runCatching { withContext(Dispatchers.IO) { block() } }
                .onFailure { error ->
                    if (error is ElevationRequiredException) {   // a new proof of identity, always for this: then the same order by itself
                        retryAfterElevation = { controlCall(what, block) }
                        _security.update { it.copy(elevationNeeded = true, elevationError = null, elevationOrder = what) }
                        _control.update { it.copy(busy = false) }
                    } else _control.update { it.copy(busy = false, message = controlErrorText(error)) }
                }
                .onSuccess { _control.update { it.copy(busy = false) } }
        }
    }

    /** The orders on their way and the list, while the screen is open. A failure is ignored; the next pass tries again. */
    suspend fun pollControl(origin: String) = withContext(Dispatchers.IO) {
        val current = _control.value.active
        if (current != null && current.active) runCatching { client.nodeControlOperation(origin, current.id) }.onSuccess { value -> _control.update { it.copy(active = value) } }
        runCatching { client.nodeControlOperations(origin) }.onSuccess { value -> _control.update { it.copy(operations = value) } }
    }

    fun orderNode(origin: String, nodeId: String, operation: String, confirm: String?, durationS: Int?) = confirmed(trf("Ordenar a %s", nodeId), { text -> _control.update { it.copy(message = text) } }) {
        controlCall(trf("Ordenar a %s", nodeId)) {
            val started = client.nodeControl(origin, nodeId, operation, confirm, durationS)
            _control.update { it.copy(active = started) }
        }
    }
    fun orderAllNodes(origin: String, operation: String, mode: String, confirm: String?, durationS: Int?) = confirmed(tr("Ordenar a todos los nodos"), { text -> _control.update { it.copy(message = text) } }) {
        controlCall(tr("Ordenar a todos los nodos")) {
            val started = client.nodesControl(origin, operation, mode, confirm, durationS)
            _control.update { it.copy(active = started) }
        }
    }
    fun openControl(operation: es.electrohobby3d.armor.model.ControlOperationView) { _control.update { it.copy(active = operation, message = null) } }
    fun closeControl() { _control.update { it.copy(active = null, message = null) } }

    // ---- updating the programs of the machine (administrators): a preview of one program, then the apply with its name typed again, a new proof of identity and the one-time code ----
    private val _machine = MutableStateFlow(MachineUpdateUiState())
    val machine: StateFlow<MachineUpdateUiState> = _machine.asStateFlow()

    private fun machineCall(what: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            _machine.update { it.copy(busy = true, message = null) }
            runCatching { withContext(Dispatchers.IO) { block() } }
                .onFailure { error ->
                    if (error is ElevationRequiredException) {   // a new proof of identity, always for this: then the same step by itself
                        retryAfterElevation = { machineCall(what, block) }
                        _security.update { it.copy(elevationNeeded = true, elevationError = null, elevationOrder = what) }
                        _machine.update { it.copy(busy = false) }
                    } else _machine.update { it.copy(busy = false, message = machineUpdateErrorText(error)) }
                }
                .onSuccess { _machine.update { it.copy(busy = false) } }
        }
    }

    /** Whether the update is on and which programs it can update; a failure leaves the screen with its message. */
    fun loadMachineUpdate(origin: String) = machineCall(tr("Ver las actualizaciones de la máquina")) {
        val found = client.machineUpdateState(origin)
        _machine.update { it.copy(state = found) }
    }

    /** Step one: the versions of [project] and, when it is outdated, the plan (good once, for a few minutes). Nothing changes on the machine. */
    fun previewMachineUpdate(origin: String, project: String) = machineCall(trf("Comprobar la actualización de %s", project)) {
        val found = client.machineUpdatePreview(origin, project)
        _machine.update { it.copy(preview = found, previewAtMs = System.currentTimeMillis(), job = null, jobLog = emptyList()) }
    }

    /** Step two: the plan of the preview, the name typed again and the one-time code. The phone lock is asked first, as for the other critical actions; the code is never kept. */
    fun applyMachineUpdate(origin: String, project: String, planId: String, confirm: String, code: String) =
        confirmed(trf("Actualizar %s", project), { text -> _machine.update { it.copy(message = text) } }) {
            machineCall(trf("Actualizar %s", project)) {
                val id = client.machineUpdateApply(origin, project, planId, confirm, code.takeIf { it.isNotEmpty() })
                _machine.update { it.copy(preview = null, job = MachineJobView(id, "running", 0.0, emptyList(), "", emptyList(), 0), jobLog = emptyList()) }
            }
        }

    /** The job under way, while the screen is open. A failure is ignored; the next pass tries again. */
    suspend fun pollMachineJob(origin: String) = withContext(Dispatchers.IO) {
        val current = _machine.value.job ?: return@withContext
        if (current.id.isBlank() || !current.running) return@withContext
        runCatching { client.machineUpdateJob(origin, current.id, _machine.value.jobLog.size) }.onSuccess { value ->
            _machine.update { it.copy(job = value, jobLog = MachineUpdateParser.mergeLog(it.jobLog, it.jobLog.size, value.log)) }
        }.onFailure { error ->
            // the helper no longer has it: how it ended is not known, and the screen offers a new check instead of a bar that never moves
            if ((error as? ArmorApiException)?.code == 404) _machine.update { it.copy(job = it.job?.copy(state = "lost")) }
        }
        Unit
    }

    /** Leaves the finished job and the preview to start again. */
    fun closeMachineUpdate() { _machine.update { it.copy(preview = null, job = null, jobLog = emptyList(), message = null) } }

    /** The alarm panels and the status of their commands, quickly, while the Alarm panels screen is open. A failure is ignored; the next pass tries again. */
    suspend fun pollAlarmPanels(origin: String) = withContext(Dispatchers.IO) {
        runCatching { client.alarmPanels(origin) }.onSuccess { value -> _state.update { it.copy(alarmPanels = value) } }
        runCatching { client.alarmCommands(origin) }.onSuccess { value -> _state.update { it.copy(alarmCommands = value) } }
        runCatching { client.armProfiles(origin) }.onSuccess { value -> _state.update { it.copy(armProfiles = value) } }
    }

    /** The health of the nodes, quickly, while its screen is open. A failure is ignored; the next pass tries again. */
    suspend fun pollNodeHealth(origin: String) = withContext(Dispatchers.IO) {
        runCatching { client.nodeHealth(origin) }.onSuccess { value -> _state.update { it.copy(nodeHealth = value) } }
    }

    /** The clients the server has seen, while the Connections list is open. A failure is ignored; the next pass tries again. */
    suspend fun pollConnections(origin: String) = withContext(Dispatchers.IO) {
        runCatching { client.connections(origin) }.onSuccess { value -> _state.update { it.copy(connections = value) } }
    }

    fun reloadNodeHealth(origin: String) { viewModelScope.launch { pollNodeHealth(origin) } }

    fun reloadAlarmPanels(origin: String) { viewModelScope.launch { pollAlarmPanels(origin) } }

    /** Arms a panel (mode "away" or "stay") or disarms it (mode null); the node's own answer shows in the panel's card a moment later. */
    fun alarmCommand(origin: String, node: String, mode: String?, force: Boolean = false, pin: String? = null, profile: String? = null) {
        if (viewerRefused(if (mode == null) CapabilityAction.DISARM else CapabilityAction.ARM)) return
        confirmed(if (mode == null) trf("Desarmar %s", node) else trf("Armar %s", node)) {
            mutating(origin, if (mode == null) trf("%s: orden de desarmar enviada", node) else trf("%s: orden de armar enviada", node), if (mode == null) trf("Desarmar %s", node) else trf("Armar %s", node)) {
                client.sendAlarmCommand(origin, node, mode, force, pin, profile)
                pollAlarmPanels(origin)
            }
        }
    }

    /** Silences the siren of a panel with the system still armed; the PIN is checked by the server. */
    fun silenceAlarm(origin: String, node: String, pin: String? = null) {
        if (viewerRefused()) return
        confirmed(trf("Silenciar la sirena de %s", node)) {
            mutating(origin, trf("%s: orden de silenciar la sirena enviada", node), trf("Silenciar la sirena de %s", node)) {
                client.silenceAlarmSiren(origin, node, pin)
                pollAlarmPanels(origin)
            }
        }
    }

    /** The electrical network, quickly, while the Electrical screen is open. A failure is ignored; the next pass tries again. */
    suspend fun pollElectrical(origin: String) = withContext(Dispatchers.IO) {
        runCatching { client.electrical(origin) }.onSuccess { value -> _state.update { it.copy(electrical = value) } }
    }

    fun reloadElectrical(origin: String) { viewModelScope.launch { pollElectrical(origin) } }

    /** The local network, quickly, while the Network screen is open. A failure is ignored; the next pass tries again. */
    suspend fun pollNetwork(origin: String) = withContext(Dispatchers.IO) {
        runCatching { client.network(origin) }.onSuccess { value -> _state.update { it.copy(network = value) } }
    }

    fun reloadNetwork(origin: String) { viewModelScope.launch { pollNetwork(origin) } }

    /** Every service, quickly, while the Services screen is open. A failure is ignored; the next pass tries again. */
    suspend fun pollServices(origin: String) = withContext(Dispatchers.IO) {
        runCatching { client.services(origin) }.onSuccess { value -> _state.update { it.copy(services = value) } }
    }

    fun reloadServices(origin: String) { viewModelScope.launch { pollServices(origin) } }

    /** Asks the network node to sweep now, for the node finder (Solar, Electrical and Radar screens); a failure is shown as a message. */
    fun scanNetworkNow(origin: String) = mutating(origin, tr("Búsqueda en la red iniciada"), tr("Buscar en la red")) { client.scanNetworkNow(origin) }

    /** Forgets a node the server still lists although it was taken away, and reads the health of the nodes again. */
    fun forgetNode(origin: String, id: String) = mutating(origin, tr("Nodo olvidado"), trf("Olvidar el nodo %s", id)) { client.forgetNode(origin, id); pollNodeHealth(origin) }

    /** The notice levels of the signed-in person, for the settings; null when the server has none. */
    fun loadNoticeLevels(origin: String, app: Context) { viewModelScope.launch {
        val levels = runCatching { withContext(Dispatchers.IO) { client.noticeLevels(origin) } }.getOrNull()
        if (levels != null) NoticeLevelStore.keep(app, origin, levels.effective)
        _noticeLevels.value = levels
    } }
    /** Chooses the minimum of this person's phones (null: the one of the server). A viewer may too: it is their own phone. */
    fun setNoticeLevel(origin: String, app: Context, level: Int?) { viewModelScope.launch {
        runCatching { withContext(Dispatchers.IO) { client.setNoticeLevel(origin, level) } }
            .onSuccess { NoticeLevelStore.keep(app, origin, it.effective); _noticeLevels.value = it }
            .onFailure { _state.update { state -> state.copy(message = tr("No se pudo guardar el nivel de aviso.")) } }
    } }

    /** Looks for a place by name (Open-Meteo's geocoding); empty for fewer than two characters. */
    fun searchPlaces(query: String) {
        val ticket = ++placeTicket
        viewModelScope.launch {
            val results = runCatching { withContext(Dispatchers.IO) { weatherClient.search(query) } }.getOrDefault(emptyList())
            if (ticket == placeTicket) _state.update { it.copy(weather = it.weather.copy(results = results)) }   // an answer to an older search is not shown over a newer one
        }
    }
    @Volatile private var placeTicket = 0
    @Volatile private var weatherTicket = 0

    /** Loads the weather of a place and remembers it as the current one. Nothing is asked of ARMOR-SERVER; only this place's coordinates leave the phone. */
    fun loadWeather(place: Place) {
        val ticket = ++weatherTicket
        _state.update { it.copy(weather = it.weather.copy(place = place, loading = true, error = null, results = emptyList())) }
        viewModelScope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) { val forecast = weatherClient.forecast(place); val air = weatherClient.airQuality(place); forecast to air }
            }
            if (ticket != weatherTicket) return@launch   // another place was chosen meanwhile
            outcome.onSuccess { (forecast, air) -> _state.update { it.copy(weather = it.weather.copy(forecast = forecast, air = air, loading = false)) } }
                .onFailure { _state.update { it.copy(weather = it.weather.copy(loading = false, error = tr("No se pudo obtener el tiempo."))) } }
        }
    }

    fun reloadWeather() { _state.value.weather.place?.let(::loadWeather) }
    fun setWeatherPlace(place: Place) = loadWeather(place)
    fun clearWeatherPlace() { _state.update { it.copy(weather = WeatherUiState()) } }

    /** A viewer only looks: what changes something is refused here before it is asked of the server (which refuses it too). */
    fun viewerRefused(action: String = CapabilityAction.OPERATE): Boolean {
        val now = _state.value
        if (now.readOnly) { _state.update { it.copy(message = tr("Tu usuario solo puede mirar: no puede cambiar nada.")) }; return true }
        if (!now.can(action)) { _state.update { it.copy(message = tr("Tu usuario no tiene permiso para esta acción.")) }; return true }
        return false
    }

    private fun MonitorUiState.withFacts(facts: SessionFacts?): MonitorUiState = if (facts == null) this
        else copy(factsKnown = true, role = facts.role, capabilities = facts.capabilities, deviceLock = facts.deviceLock, trustedDevices = facts.trustedDevices, panicGesture = facts.panicGesture)

    /** Grows with each sign-in, so that the end of an older session does not take the cookie of a newer one. */
    private val signIns = java.util.concurrent.atomic.AtomicInteger()

    private fun askFacts(origin: String): SessionFacts? = runCatching { client.sessionFacts(origin) }.getOrNull()

    /** Signed in: the role and what the server asks of the phone's lock come from one request to the session (asked again by the polling when it fails). */
    private fun enter(origin: String) {
        signIns.incrementAndGet()
        val facts = askFacts(origin)
        _state.update { it.withFacts(facts).copy(authenticated = true) }
    }

    /** The trusted phone of the app (null in a test or a preview: then nothing is renewed). */
    var trusted: TrustedPhone? = null

    /** Signs a challenge with the key of this phone when it was registered, so a session the server ended is renewed without typing the password and the code again. */
    private fun renewWithTrustedPhone(origin: String): Boolean = trusted?.renew(origin) == true && runCatching { client.studioSessionActive(origin) }.getOrDefault(false)

    /** The person turned the switch on: registers this phone (asking for a new proof of identity first when the server wants one). */
    fun trustThisPhone(origin: String) {
        val phone = trusted ?: return
        securityCall(origin, tr("Confiar en este teléfono")) {
            when (phone.register(origin, _state.value.trustedDevices)) {
                TrustResult.NeedsProof -> throw ElevationRequiredException()
                TrustResult.Failed -> _state.update { it.copy(message = tr("El servidor no ha aceptado este teléfono como de confianza.")) }
                TrustResult.Unavailable -> _state.update { it.copy(message = tr("Este servidor no ofrece teléfonos de confianza.")) }
                else -> _state.update { it.copy(message = tr("Este teléfono ya es de confianza.")) }
            }
        }
    }

    /** Registers this phone without a word when the switch is on and the server offers it (after a sign-in); a server that wants a proof first is left for the switch to ask. */
    fun registerTrustedQuietly(origin: String) {
        val phone = trusted ?: return
        if (!_state.value.trustedDevices) return
        viewModelScope.launch(Dispatchers.IO) { runCatching { phone.register(origin, true) } }
    }

    /** The person turned the switch off: the server forgets this phone and so does the app. */
    fun untrustThisPhone(origin: String) {
        val phone = trusted ?: return
        securityCall(origin) {
            if (!phone.end(origin, keepIfRefused = true)) _state.update { it.copy(message = tr("El servidor no ha quitado este teléfono: quítalo desde Studio o vuelve a intentarlo.")) }
        }
    }

    /** Asked before an action that must be confirmed with the lock of the phone; the screen puts the real question here, a test a stand-in. Null: nothing is asked. */
    var sensitiveGate: SensitiveGate? = null

    /** Runs [run] once the lock of the phone allowed it (at once when nothing is asked); a refusal leaves a message and nothing is sent. */
    private fun confirmed(reason: String, denied: (String) -> Unit = { text -> _state.update { it.copy(message = text) } }, run: () -> Unit) {
        val gate = sensitiveGate ?: return run()
        viewModelScope.launch {
            if (gate.allow(reason)) run() else denied(tr("No se ha confirmado con el bloqueo del teléfono: no se ha hecho nada."))
        }
    }

    private fun mutating(origin: String, success: String, what: String, needs: String = CapabilityAction.OPERATE, operation: suspend () -> Unit) {
        if (viewerRefused(needs)) return
        action(origin, success, order = true, what, operation)
    }

    /** Shows a message on screen. */
    fun say(text: String) { _state.update { it.copy(message = text) } }

    /** The message on screen has been read. */
    fun dismissMessage() { _state.update { it.copy(message = null) } }

    fun refresh(origin: String) = action(origin, "Connection refreshed") {
        val epoch = orderEpoch.get()
        val status = client.status(origin)
        val cameras = client.cameraViews(origin)
        _state.update { it.copy(snapshot = if (epoch == orderEpoch.get()) status else it.snapshot, cameras = cameras) }
    }

    fun login(origin: String, username: String, password: String) = action(origin, "Session established") {
        require(username.isNotBlank() && password.isNotBlank()) { "Enter username and password" }
        try {
            when (val step = client.signIn(origin, username.trim(), password)) {
                is SignIn.NeedsCode -> { _security.update { it.copy(loginChallenge = step.challenge, message = null) }; return@action }
                SignIn.Done -> Unit
            }
        } catch (error: ArmorApiException) {
            val code = error.apiError.code
            if (code == "totp_setup_required") throw ArmorApiException(securityError(code), error.code)
            throw error
        }
        enter(origin)
        refreshInternal(origin, loadMedia = true)
    }

    // ---- security: the second step of the sign-in, the second factor, the sessions, the proof for critical actions ----
    /** The reports of the server (administrators and operators): what each one gave or why it was refused, in the Spanish phrase of the app that [tr] turns into the person's language. */
    data class ReportsUiState(
        val summary: es.electrohobby3d.armor.model.DailySummaryView? = null, val summaryRefusal: String? = null, val summaryBusy: Boolean = false,
        val heatmap: es.electrohobby3d.armor.model.HeatmapView? = null, val heatmapRefusal: String? = null, val heatmapBusy: Boolean = false,
    )
    private val _reports = MutableStateFlow(ReportsUiState())
    val reports: StateFlow<ReportsUiState> = _reports.asStateFlow()
    private fun refusal(error: Throwable): String {
        val api = (error as? ArmorApiException)?.apiError
        return es.electrohobby3d.armor.model.ReportRefusal.phrase(api?.status, api?.detail.orEmpty())
    }
    fun loadSummary(origin: String, date: String, language: String) {
        if (!es.electrohobby3d.armor.model.ReportsParser.validDate(date)) { _reports.update { it.copy(summary = null, summaryRefusal = es.electrohobby3d.armor.model.ReportRefusal.phrase(422, "invalid_date")) }; return }
        viewModelScope.launch {
            _reports.update { it.copy(summaryBusy = true, summaryRefusal = null, summary = null) }
            runCatching { withContext(Dispatchers.IO) { client.dailySummary(origin, date, language) } }
                .onSuccess { value -> _reports.update { it.copy(summaryBusy = false, summary = value) } }
                .onFailure { error -> _reports.update { it.copy(summaryBusy = false, summaryRefusal = refusal(error)) } }
        }
    }
    fun loadHeatmap(origin: String, camera: String?) {
        viewModelScope.launch {
            _reports.update { it.copy(heatmapBusy = true, heatmapRefusal = null, heatmap = null) }
            runCatching { withContext(Dispatchers.IO) { client.heatmap(origin, camera) } }
                .onSuccess { value -> _reports.update { it.copy(heatmapBusy = false, heatmap = value) } }
                .onFailure { error -> _reports.update { it.copy(heatmapBusy = false, heatmapRefusal = refusal(error)) } }
        }
    }

    private val _security = MutableStateFlow(SecurityUiState())
    val security: StateFlow<SecurityUiState> = _security.asStateFlow()
    @Volatile private var retryAfterElevation: (() -> Unit)? = null

    fun cancelCode() { _security.update { it.copy(loginChallenge = null, message = null) } }

    fun submitCode(origin: String, code: String) {
        val challenge = _security.value.loginChallenge ?: return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, message = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    client.completeSignIn(origin, challenge, code.trim())
                    enter(origin)
                    runCatching { refreshInternal(origin, loadMedia = true) }   // what cannot be read yet shows as "no data"
                }
            }.onSuccess { _security.update { it.copy(loginChallenge = null) }; _state.update { it.copy(loading = false, message = "Session established") } }
                .onFailure { error ->
                    val failure = ((error as? ArmorApiException)?.apiError?.code.orEmpty())
                    if (failure == "challenge_expired") _security.update { it.copy(loginChallenge = null) }
                    _state.update { it.copy(loading = false, message = securityError(failure)) }
                }
        }
    }

    private fun securityCall(origin: String, what: String = tr("Cambiar la seguridad"), block: suspend () -> Unit) {
        viewModelScope.launch {
            _security.update { it.copy(busy = true, message = null) }
            runCatching { withContext(Dispatchers.IO) { block() } }
                .onFailure { error ->
                    if (error is ElevationRequiredException) { retryAfterElevation = { securityCall(origin, what, block) }; _security.update { it.copy(busy = false, elevationNeeded = true, elevationError = null, elevationOrder = what) } }
                    else _security.update { it.copy(busy = false, message = if (unanswered(error)) unknownOutcome() else securityError(((error as? ArmorApiException)?.apiError?.code.orEmpty()))) }
                }
                .onSuccess { _security.update { it.copy(busy = false) } }
        }
    }

    fun loadSecurity(origin: String) = securityCall(origin, tr("Ver los ajustes de seguridad")) {
        val totp = client.totpState(origin)
        val sessions = client.mySessions(origin)
        _security.update { it.copy(totp = totp, sessions = sessions) }
        // only an administrator is answered; for anybody else the cards of the VPN simply are not there
        val setup = runCatching { client.remoteSetup(origin) }.getOrNull()
        _security.update { it.copy(setup = setup, peerConfig = null) }
    }
    fun addVpnDevice(origin: String, name: String, fullTunnel: Boolean) = securityCall(origin, tr("Añadir un dispositivo a la VPN")) {
        val config = client.vpnAddPeer(origin, name, fullTunnel)
        val setup = client.remoteSetup(origin)
        _security.update { it.copy(peerConfig = config, setup = setup) }
    }
    fun showVpnDevice(origin: String, name: String) = securityCall(origin, tr("Ver un dispositivo de la VPN")) { val shown = client.vpnShowPeer(origin, name); _security.update { it.copy(peerConfig = shown) } }
    fun removeVpnDevice(origin: String, name: String) = securityCall(origin, tr("Quitar un dispositivo de la VPN")) {
        client.vpnRemovePeer(origin, name)
        val setup = client.remoteSetup(origin)
        _security.update { it.copy(peerConfig = it.peerConfig?.takeUnless { shown -> shown.name == name }, setup = setup) }
    }
    fun setupVpn(origin: String, endpoint: String, port: Int, lan: String, routeLan: String) = securityCall(origin, tr("Configurar la VPN")) { val value = client.vpnSetup(origin, endpoint, port, lan, routeLan); _security.update { it.copy(setup = value) } }
    fun closeVpnConfig() { _security.update { it.copy(peerConfig = null) } }
    fun setupDdns(origin: String, provider: String, domain: String, token: String, zone: String, record: String, url: String) = securityCall(origin, tr("Cambiar el DNS dinámico")) { val value = client.ddnsSetup(origin, provider, domain, token, zone, record, url); _security.update { it.copy(setup = value) } }
    fun updateDdns(origin: String) = securityCall(origin, tr("Cambiar el DNS dinámico")) { val value = client.ddnsUpdate(origin); _security.update { it.copy(setup = value) } }
    fun stopDdns(origin: String) = securityCall(origin, tr("Cambiar el DNS dinámico")) { val value = client.ddnsRemove(origin); _security.update { it.copy(setup = value) } }
    fun startSecondFactor(origin: String, password: String) = securityCall(origin, tr("Configurar el segundo factor")) {
        val (secret, uri) = client.totpSetup(origin, password)
        _security.update { it.copy(setupSecret = secret, setupUri = uri, recoveryCodes = emptyList()) }
    }
    fun enableSecondFactor(origin: String, code: String) = securityCall(origin, tr("Configurar el segundo factor")) {
        val codes = client.totpEnable(origin, code)
        _security.update { it.copy(setupSecret = null, setupUri = null, recoveryCodes = codes) }   // the codes are shown once: kept even if what follows fails
        val totp = client.totpState(origin)
        val sessions = client.mySessions(origin)
        _security.update { it.copy(totp = totp, sessions = sessions) }
    }
    fun disableSecondFactor(origin: String, password: String) = securityCall(origin, tr("Desactivar el segundo factor")) {
        client.totpDisable(origin, password)
        val totp = client.totpState(origin)
        val sessions = client.mySessions(origin)
        _security.update { it.copy(recoveryCodes = emptyList(), setupSecret = null, setupUri = null, totp = totp, sessions = sessions) }
    }
    fun endSession(origin: String, session: SessionInfo) = securityCall(origin, tr("Cerrar una sesión")) { client.endSession(origin, session.id); val sessions = client.mySessions(origin); _security.update { it.copy(sessions = sessions) } }
    fun endOtherSessions(origin: String) = securityCall(origin, tr("Cerrar las otras sesiones")) { client.endOtherSessions(origin); val sessions = client.mySessions(origin); _security.update { it.copy(sessions = sessions) } }
    fun checkRemote(origin: String) = securityCall(origin, tr("Comprobar el acceso remoto")) { val remote = client.remoteCheck(origin); _security.update { it.copy(remote = remote) } }

    /** The password (or a code) for the critical action that was refused; when it is right, the action is tried again by itself. */
    fun elevate(origin: String, password: String, code: String) {
        viewModelScope.launch {
            _security.update { it.copy(busy = true, elevationError = null) }
            runCatching { withContext(Dispatchers.IO) { client.elevate(origin, password, code) } }
                .onFailure { error -> _security.update { it.copy(busy = false, elevationError = securityError(((error as? ArmorApiException)?.apiError?.code.orEmpty()))) } }
                .onSuccess {
                    _security.update { it.copy(busy = false, elevationNeeded = false) }
                    val retry = retryAfterElevation; retryAfterElevation = null
                    retry?.invoke()
                }
        }
    }
    fun dismissElevation() { retryAfterElevation = null; _security.update { it.copy(elevationNeeded = false, elevationError = null) } }

    @Volatile private var pushToken: String? = null

    /** Registers this phone's push token with the server (once signed in); kept to take it back at sign-out. */
    fun registerPush(origin: String, token: String, onRegistered: () -> Unit = {}) {
        pushToken = token
        viewModelScope.launch(Dispatchers.IO) { runCatching { client.registerPush(origin, token, Tr.voiceLanguage()) }.onSuccess { onRegistered() } }
    }

    /** The session cookie as it stands now, for the vault. */
    fun sessionCookie(origin: String): Pair<String, String>? = client.sessionCookie(origin)

    /**
     * Opens the app already signed in when the server still honours the session kept from the last time. Returns false (and shows no message) when there is none or the server
     * refused it; [refused] tells that case from a server that could not be reached, in which the kept session is worth keeping.
     */
    suspend fun tryRestore(origin: String, session: StoredSession?, refused: () -> Unit): Boolean = withContext(Dispatchers.IO) {
        if (ServerEndpoint.parse(origin) == null) return@withContext false
        if (session == null) {   // nothing kept: a trusted phone can still open the session by signing
            if (!renewWithTrustedPhone(origin)) return@withContext false
            enter(origin)
            return@withContext try { refreshInternal(origin, loadMedia = true); true } catch (error: Exception) { _state.update { it.copy(authenticated = false) }; false }
        }
        client.restoreSessionCookie(origin, session.name, session.value)
        try {
            if (!client.studioSessionActive(origin) && !renewWithTrustedPhone(origin)) { refused(); return@withContext false }
            enter(origin)
            refreshInternal(origin, loadMedia = true)
            true
        } catch (error: ArmorApiException) {
            if ((error.code == 401 || error.code == 403) && renewWithTrustedPhone(origin)) {
                return@withContext try { enter(origin); refreshInternal(origin, loadMedia = true); true } catch (_: Exception) { _state.update { it.copy(authenticated = false) }; false }
            }
            if (error.code == 401 || error.code == 403) refused()
            _state.update { it.copy(authenticated = false) }
            false
        } catch (error: Exception) {
            _state.update { it.copy(authenticated = false) }
            false
        }
    }

    fun restoreSession(origin: String) = action(origin, "Session restored") {
        require(client.studioSessionActive(origin)) { "Sign in to ARMOR-SERVER" }
        enter(origin)
        refreshInternal(origin, loadMedia = true)
    }

    /** Closes the session on the server when it can, and always forgets it here: with the server down the person is no longer "inside", with the polling stopped and the cookie gone. */
    fun logout(origin: String) {
        // the phone is signed out at once: a server that does not answer must not keep the person inside
        forgetScreens("Session closed")
        val closing = signIns.get()
        viewModelScope.launch(Dispatchers.IO) {
            pushToken?.let { token -> runCatching { client.unregisterPush(origin, token) } }   // a signed-out phone gets no alarms from the server
            trusted?.end(origin)   // a signed-out phone is no longer trusted by the server
            if (signIns.get() != closing) return@launch   // somebody signed in meanwhile: the cookie is theirs now
            runCatching { client.closeStudioSession(origin) }; client.forgetSession(origin)
        }
    }

    /** Nothing of the session that ended stays: not the data of its screens, its recovery codes or an order waiting for a proof. */
    private fun forgetScreens(message: String) {
        retryAfterElevation = null
        silentPasses = 0
        _security.value = SecurityUiState()
        _battery.value = BatteryUiState()
        _service.value = ServiceUiState()
        _control.value = NodeControlUiState()
        _machine.value = MachineUpdateUiState()
        _reports.value = ReportsUiState()
        _voice.value = VoiceUiState()
        _spoken.value = SpokenTurnUiState()
        _noticeLevels.value = null
        _serverPanel.value = null
        _state.value = MonitorUiState(message = message)
    }

    fun loadMedia(origin: String) = action(origin, "Evidence library refreshed") {
        require(_state.value.authenticated) { "Sign in first" }
        val media = client.media(origin)
        _state.update { it.copy(media = media) }
    }

    fun snapshot(origin: String, camera: CameraView) = mutating(origin, "Snapshot saved: ${camera.name}", trf("Tomar una foto con %s", camera.name), CapabilityAction.CAMERA_CONTROL) {
        require(_state.value.authenticated) { "Sign in first" }
        client.snapshot(origin, camera.id)
        val media = client.media(origin)
        _state.update { it.copy(media = media) }
    }

    fun toggleRecording(origin: String, camera: CameraView) = mutating(origin, if (_state.value.media.activeCameraIds.contains(camera.id)) "Recording finalized: ${camera.name}" else "Recording started: ${camera.name}", trf("Cambiar la grabación de %s", camera.name), CapabilityAction.CAMERA_CONTROL) {
        require(_state.value.authenticated) { "Sign in first" }
        val start = !_state.value.media.activeCameraIds.contains(camera.id)
        client.recording(origin, camera.id, start)
        val media = client.media(origin)
        _state.update { it.copy(media = media) }
    }

    // PTZ commands go out strictly in the order they were given (a "stop" must never overtake its move), and
    // they do not flash the loading state or a success message: only a failure is worth showing.
    private val ptzLock = Mutex()

    fun ptz(origin: String, camera: CameraView, command: String) {
        if (viewerRefused(CapabilityAction.CAMERA_CONTROL)) return
        if (ServerEndpoint.parse(origin) == null || !_state.value.authenticated) return
        viewModelScope.launch {
            ptzLock.withLock {
                runCatching { withContext(Dispatchers.IO) { client.ptz(origin, camera.id, command) } }
                    .onFailure { error -> _state.update { it.copy(message = error.message ?: "PTZ command failed") } }
            }
        }
    }

    fun deleteMedia(origin: String, item: es.electrohobby3d.armor.model.MediaItem) {
        if (viewerRefused()) return
        confirmed(tr("Borrar una grabación")) {
            mutating(origin, "Evidence removed", tr("Borrar una grabación")) {
                require(_state.value.authenticated) { "Sign in first" }
                client.deleteMedia(origin, item)
                val media = client.media(origin)
                _state.update { it.copy(media = media) }
            }
        }
    }

    /**
     * One refresh of everything the screens show, plus the alarm check. Called every ten seconds while
     * the app is on screen; a transient failure is ignored and an expired session sends the user back to sign-in.
     */
    suspend fun pollOnce(origin: String, app: Context) = withContext(Dispatchers.IO) {
        try {
            SharedFeed.appRead()   // the watch in the background leaves its turn to the app while the app is reading
            if (_state.value.authenticated && !_state.value.factsKnown) askFacts(origin)?.let { facts -> _state.update { it.withFacts(facts) } }
            val epoch = orderEpoch.get()
            val status = client.status(origin)
            val cameras = client.cameraViews(origin)
            val window = client.history(origin, limit = 50)
            val health = client.cameraStatus(origin).associate { it.id to it.status }
            val tracker = AlarmNotifier.tracker(app)
            val news = freshEvents(tracker.last(origin), window, { after -> client.history(origin, limit = 200, after = after) })
            tracker.claim(origin, news, status.mode == "armed", NoticeLevelStore.current(app, client, origin)) { runCatching { client.alarms(origin).first }.getOrNull() }.forEach { AlarmNotifier.post(app, it) }
            // An older server has neither: keep what was there rather than failing the whole pass.
            val alarms = runCatching { client.alarms(origin) }.getOrNull()
            val devices = runCatching { client.devices(origin) }.getOrNull()
            val solar = runCatching { client.solar(origin) }.getOrNull()
            val electrical = runCatching { client.electrical(origin) }.getOrNull()
            val network = runCatching { client.network(origin) }.getOrNull()
            val armingModes = runCatching { client.armingModes(origin) }.getOrNull()
            _state.update { it.copy(
                solar = solar ?: it.solar, electrical = electrical ?: it.electrical, network = network ?: it.network, armingModes = armingModes ?: it.armingModes,
                snapshot = if (epoch == orderEpoch.get()) status else it.snapshot, cameras = cameras, events = mergeEvents(window, it.events), cameraHealth = health,
                alarms = alarms?.first ?: it.alarms, closedAlarms = alarms?.second ?: it.closedAlarms, devices = devices ?: it.devices, silent = false, lastReadAt = System.currentTimeMillis(),
            ) }
            silentPasses = 0
        } catch (error: ArmorApiException) {
            val code = error.code
            if (code == 401) forgetScreens(tr("La sesión ha caducado: inicia sesión de nuevo"))
            else if (code == null || code >= 500 || code == 429) noteSilence()
        } catch (_: Exception) {
            // The server may be restarting or the network changing; the next pass tries again.
            noteSilence()
        }
    }

    private var silentPasses = 0

    /** Every three passes in a row without a good answer: the screen is told, and it looks for the other address of the house again. */
    private fun noteSilence() { silentPasses += 1; if (silentPasses % 3 == 0) _state.update { it.copy(silent = true, silentRound = it.silentRound + 1) } }

    /** The check before arming; null when the server cannot answer it (the person may still arm). */
    suspend fun preflight(origin: String): es.electrohobby3d.armor.model.Preflight? = withContext(Dispatchers.IO) { runCatching { client.preflight(origin) }.getOrNull() }

    /** Arm or disarm. The screen asks the person first; a failure shows as a message and changes nothing. */
    fun setMode(origin: String, mode: String, pin: String? = null) {
        if (viewerRefused(if (mode == "armed") CapabilityAction.ARM else CapabilityAction.DISARM)) return
        confirmed(if (mode == "armed") tr("Armar el sistema") else tr("Desarmar el sistema")) {
            mutating(origin, if (mode == "armed") tr("Sistema ARMADO") else tr("Sistema DESARMADO"), if (mode == "armed") tr("Armar el sistema") else tr("Desarmar el sistema")) {
                require(_state.value.authenticated) { "Sign in first" }
                val after = ordering { client.setMode(origin, mode, pin) }
                _state.update { it.copy(snapshot = after, silent = false, lastReadAt = System.currentTimeMillis()) }
            }
        }
    }

    /**
     * Arms in a mode of the server (Away, Home or Night). Returns null when it was done, else the refusal as a pair of its reason ("no_zones_assigned", "wrong_pin", ... or "failed") and its
     * words, so that the picker can ask for the PIN or for the confirmation and ask again. A phone that asks for its lock before arming is asked first.
     */
    suspend fun armInMode(origin: String, mode: String, pin: String? = null, confirmUnassigned: Boolean = false): Pair<String, String>? {
        if (viewerRefused(CapabilityAction.ARM)) return "viewer" to (_state.value.message ?: tr("Tu usuario solo puede mirar: no puede cambiar nada."))
        val gate = sensitiveGate
        if (gate != null && !gate.allow(tr("Armar el sistema"))) return "gate" to tr("No se ha confirmado con el bloqueo del teléfono: no se ha hecho nada.")
        return withContext(Dispatchers.IO) {
            try {
                require(_state.value.authenticated) { "Sign in first" }
                val snapshot = ordering { client.setArmingMode(origin, mode, pin, confirmUnassigned) }
                val modes = runCatching { client.armingModes(origin) }.getOrNull()
                _state.update { it.copy(snapshot = snapshot, silent = false, lastReadAt = System.currentTimeMillis(), armingModes = modes ?: it.armingModes, message = trf("Sistema armado: %s", es.electrohobby3d.armor.model.ArmingModeText.name(mode))) }
                null
            } catch (error: es.electrohobby3d.armor.model.ArmingModeException) {
                error.reason to error.message.orEmpty()
            } catch (error: ElevationRequiredException) {   // from outside the house: the password again, then the same arming by itself
                retryAfterElevation = {
                    viewModelScope.launch {
                        val refusal = armInMode(origin, mode, pin, confirmUnassigned)
                        if (refusal != null && refusal.first != "elevation") say(refusal.second)
                    }
                }
                _security.update { it.copy(elevationNeeded = true, elevationError = null, elevationOrder = trf("Armar en modo %s", es.electrohobby3d.armor.model.ArmingModeText.name(mode))) }
                "elevation" to ""
            } catch (error: Exception) {
                "failed" to (if (unanswered(error)) unknownOutcome() else error.message ?: tr("No se pudo cambiar el modo."))
            }
        }
    }

    @Volatile private var panicSending = false

    /**
     * The hidden panic gesture was made: asks the server for the silent duress alarm. Nothing shows, whatever happens (no message, no sound, no vibration): the person may be watched. Only while the
     * server offers it and the person may operate; a 404 means the option was turned off since the session began, so the app stops listening; a lost connection is tried once more after two seconds.
     */
    fun panicGesture(origin: String) {
        val now = _state.value
        if (!now.panicGesture || !now.can(CapabilityAction.OPERATE) || panicSending) return
        panicSending = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                var tries = 0
                while (true) {
                    try { client.panicGesture(origin); break }
                    catch (error: ArmorApiException) { if (error.code == 404) _state.update { it.copy(panicGesture = false) }; break }
                    catch (_: java.io.IOException) { if (++tries >= PanicGesture.TRIES) break; delay(PanicGesture.RETRY_MS) }
                }
            } catch (_: Exception) {
            } finally { panicSending = false }
        }
    }

    fun acknowledge(origin: String, alarm: Alarm) = mutating(origin, tr("Alarma confirmada"), tr("Confirmar una alarma"), CapabilityAction.ACKNOWLEDGE) {
        client.acknowledgeAlarm(origin, alarm.id)
        client.alarms(origin).let { pair -> _state.update { it.copy(alarms = pair.first, closedAlarms = pair.second) } }
    }

    /** Marks [alarm] as a false alarm, or takes the mark back when it already has it. */
    fun toggleFalseAlarm(origin: String, alarm: Alarm) = mutating(origin, if (alarm.falseAlarm == true) tr("Marca de falsa alarma quitada") else tr("Marcada como falsa alarma"), tr("Cambiar la marca de falsa alarma"), CapabilityAction.OPERATE) {
        client.markFalseAlarm(origin, alarm.id, if (alarm.falseAlarm == true) null else true)
        client.alarms(origin).let { pair -> _state.update { it.copy(alarms = pair.first, closedAlarms = pair.second) } }
    }

    fun acknowledgeAll(origin: String) = mutating(origin, tr("Alarmas confirmadas"), tr("Confirmar todas las alarmas"), CapabilityAction.ACKNOWLEDGE) {
        client.acknowledgeAllAlarms(origin)
        client.alarms(origin).let { pair -> _state.update { it.copy(alarms = pair.first, closedAlarms = pair.second) } }
    }

    /** "on", "off" or "toggle" to a plug, light, switch, siren, lock or valve. */
    fun command(origin: String, device: SiteDevice, command: String, confirm: Boolean = false) {
        if (viewerRefused()) return
        val send = {
            mutating(origin, trf("%s: orden enviada", device.name), trf("Ordenar a %s", device.name)) {
                client.commandDevice(origin, device.id, command, confirm)
                val devices = client.devices(origin)
                _state.update { it.copy(devices = devices) }
            }
        }
        // a lock, a circuit of the board and a critical device are not a click: they ask for the lock of the phone first
        if (device.kind == "lock" || device.risk != "low") confirmed(trf("Ordenar a %s", device.name)) { send() } else send()
    }

    fun loadOlderEvents(origin: String) = action(origin, tr("Historial ampliado")) {
        val oldest = _state.value.events.lastOrNull()?.id ?: return@action
        val older = client.history(origin, limit = 50, before = oldest)
        _state.update { it.copy(events = it.events + older) }
    }

    fun mjpegUrl(origin: String, camera: CameraView) = client.mjpegUrl(origin, camera.id)

    /**
     * The address to watch a camera at: a stream ticket (the server gives one to every role, and a viewer cannot watch without it), or the plain address when the server cannot give one
     * (an older server, which takes the session cookie).
     */
    suspend fun streamUrl(origin: String, camera: CameraView, quality: String = "auto"): String = withContext(Dispatchers.IO) { runCatching { client.streamTicket(origin, camera.id, quality) }.getOrNull() ?: client.mjpegUrl(origin, camera.id) }
    fun mediaUrl(origin: String, item: es.electrohobby3d.armor.model.MediaItem) = client.mediaUrl(origin, item)

    // ---- the panel of a node through the server ----
    private val _serverPanel = MutableStateFlow<OpenedPanel?>(null)
    val serverPanel: StateFlow<OpenedPanel?> = _serverPanel.asStateFlow()
    fun serverPanelTaken() { _serverPanel.value = null }

    /** Opens the panel of a node: with a ticket on the origin of its own when the server asks for that, under the API otherwise. From outside the house the server may ask for the password first. */
    fun openServerPanel(origin: String, nodeId: String) {
        val under = NodeServerPanel.address(origin, nodeId) ?: return
        val open: suspend () -> Unit = { _serverPanel.value = client.nodePanelTicket(origin, nodeId) ?: OpenedPanel(under, under) }
        val again = { openServerPanel(origin, nodeId) }
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { open() } }.onFailure { error ->
                if (error is ElevationRequiredException) {
                    retryAfterElevation = again
                    _security.update { it.copy(elevationNeeded = true, elevationError = null, elevationOrder = trf("Abrir el panel de %s", nodeId)) }
                } else _state.update { it.copy(message = error.message ?: "Server operation failed") }
            }
        }
    }

    /** No answer at all, or a proxy that could not reach the server: an order sent this way may or may not have been carried out. */
    private fun unanswered(error: Throwable): Boolean = error is java.io.IOException || (error as? ArmorApiException)?.code in 502..504

    private fun unknownOutcome(): String = tr("El servidor no ha contestado: no se sabe si la orden se ha cumplido. Comprueba el estado antes de repetirla.")

    private fun action(origin: String, success: String, order: Boolean = false, what: String = tr("Leer los datos del servidor"), operation: suspend () -> Unit) {
        if (ServerEndpoint.parse(origin) == null) { _state.update { it.copy(message = "Enter a valid HTTPS origin or a private-LAN HTTP origin") }; return }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, message = null) }
            runCatching { withContext(Dispatchers.IO) { operation() } }
                .onSuccess { _state.update { it.copy(loading = false, message = success) } }
                .onFailure { error ->
                    if (error is ElevationRequiredException) {   // from outside the house: the password again, then the same action by itself
                        retryAfterElevation = { action(origin, success, order, what, operation) }
                        _security.update { it.copy(elevationNeeded = true, elevationError = null, elevationOrder = what) }
                        _state.update { it.copy(loading = false) }
                    } else if (order && unanswered(error)) {
                        _state.update { it.copy(loading = false, message = unknownOutcome(), silent = true) }   // what is on screen is old until the next reading
                        runCatching { withContext(Dispatchers.IO) { refreshInternal(origin, false) } }
                    } else _state.update { it.copy(loading = false, message = error.message ?: "Server operation failed") }
                }   // the error, not the (empty) message of the state: a wrong PIN, a lock and a refusal are told as they are
        }
    }

    // ---- the two addresses of the house: at home and away ----

    /** An answer of any kind from the server (even a refusal) means the address is the right one; only silence (no HTTP status) means it is not. */
    private fun answers(origin: String, failed: (Exception) -> Unit): Boolean = try { client.sessionFacts(origin); true }
        catch (error: ArmorApiException) { val silent = error.code == null || error.code in 502..504; if (silent) failed(error); !silent } catch (error: Exception) { failed(error); false }

    /**
     * Chooses the address to use (the private one at home, the one for outside away, and the other when the chosen one is silent) and reports it. [pinMismatch] tells whether the rules of the
     * certificate refused something meanwhile, so that the message can say the certificate changed instead of "unreachable".
     */
    fun reach(addresses: ServerAddresses, place: NetworkPlace, networkAvailable: Boolean, pinMismatch: () -> Boolean = { TrustPins.takeMismatch() }, quiet: Boolean = false, done: (Selection) -> Unit) {
        viewModelScope.launch {
            if (!quiet) _state.update { it.copy(loading = true, message = null) }
            var cause: ReachProblem? = null   // the first cause an error showed, so that the message says it instead of only "no answer"
            val selection = withContext(Dispatchers.IO) {
                Connector.select(addresses, place, networkAvailable, pinMismatch, { cause }) { endpoint -> answers(endpoint.origin) { error -> cause = cause ?: ReachProblem.causeOf(error) } }
            }
            if (!quiet) _state.update { it.copy(loading = false, message = (selection as? Selection.Failed)?.problem?.message) }
            done(selection)
        }
    }

    /**
     * The phone changed place and the address in use is not the one for it: the session is the server's, not the address's, so the cookie is copied to the new address and the session is
     * checked there; only if it holds is the new address taken. [done] gets the new origin, or null when the session could not be carried over (the old address stays).
     */
    fun moveTo(old: String, new: String, move: HomeWifi.Move = HomeWifi.Move.Carry, kept: Pair<String, String>? = null, done: (String?) -> Unit) {
        if (old == new || ServerEndpoint.parse(new) == null) return
        if (move == HomeWifi.Move.Refuse) { done(null); return }
        viewModelScope.launch {
            val moved = withContext(Dispatchers.IO) {
                val session = if (move == HomeWifi.Move.Carry) client.sessionCookie(old) else kept
                session?.let { client.restoreSessionCookie(new, it.first, it.second) }
                runCatching { client.studioSessionActive(new) }.getOrDefault(false)
            }
            done(if (moved) new else null)
            if (moved) runCatching { withContext(Dispatchers.IO) { refreshInternal(new, false) } }
        }
    }

    /** When the last live notice of the server arrived (0: none yet): the polling of the screen asks less often while notices flow. */
    @Volatile var lastNoticeAt: Long = 0L
        private set
    private val noticeRead = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * A small notice of the live channel: something the app may be showing changed. A burst is one read, a little later; an alarm or a device reads everything the screen follows, a solar plant or the
     * network only itself, and a design nothing (the plans are read when they are opened).
     */
    fun liveNotice(origin: String, notice: LiveNotice) {
        lastNoticeAt = System.currentTimeMillis()
        if (notice.type == "design" || !noticeRead.compareAndSet(false, true)) return
        viewModelScope.launch {
            delay(300)
            noticeRead.set(false)
            runCatching {
                when (notice.type) {
                    "solar" -> pollSolar(origin)
                    "network" -> pollNetwork(origin)
                    else -> withContext(Dispatchers.IO) { refreshInternal(origin, false) }
                }
            }
        }
    }

    private fun refreshInternal(origin: String, loadMedia: Boolean) {
        val epoch = orderEpoch.get()
        val status = client.status(origin)
        val cameras = client.cameraViews(origin)
        val alarms = runCatching { client.alarms(origin) }.getOrNull()
        val devices = runCatching { client.devices(origin) }.getOrNull()
        val solar = runCatching { client.solar(origin) }.getOrNull()
        val electrical = runCatching { client.electrical(origin) }.getOrNull()
        val network = runCatching { client.network(origin) }.getOrNull()
        val media = if (loadMedia) client.media(origin) else null
        silentPasses = 0
        // a reading that failed keeps what was there: a lost request must not empty the alarms or say that all is calm
        _state.update { it.copy(solar = solar ?: it.solar, electrical = electrical ?: it.electrical, network = network ?: it.network, snapshot = if (epoch == orderEpoch.get()) status else it.snapshot, cameras = cameras, alarms = alarms?.first ?: it.alarms, closedAlarms = alarms?.second ?: it.closedAlarms, devices = devices ?: it.devices, media = media ?: it.media, silent = false, lastReadAt = System.currentTimeMillis()) }
    }
}
