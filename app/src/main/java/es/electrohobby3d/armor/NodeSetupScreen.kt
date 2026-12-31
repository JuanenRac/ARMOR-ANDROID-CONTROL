// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/NodeSetupScreen.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - configure a field node over Bluetooth: find it, sign in (or create its administrator), and set its name, Wi-Fi, address and broker.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
//
// For a node that has no Ethernet cable or no address yet. The operations are those of the node's own web panel; the protocol is ARMOR-NODE-RADAR's docs/BLE_PROVISIONING.md.
// Compiled, never run against a node.
package es.electrohobby3d.armor

import es.electrohobby3d.armor.model.optStr
import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.graphics.asImageBitmap
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import es.electrohobby3d.armor.model.Pairing
import es.electrohobby3d.armor.model.PairingCode
import es.electrohobby3d.armor.model.NodeHello
import es.electrohobby3d.armor.model.NodeOutcome
import es.electrohobby3d.armor.model.NodeProtocol
import es.electrohobby3d.armor.model.NodeSettingsPatch
import es.electrohobby3d.armor.model.SetupCode
import es.electrohobby3d.armor.model.WifiNetwork
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

enum class NodeStep { Search, Connecting, SignIn, Configure, Verify }

data class NodeSetupState(
    val step: NodeStep = NodeStep.Search,
    val scanning: Boolean = false,
    val found: List<FoundNode> = emptyList(),
    val hello: NodeHello? = null,
    val busy: Boolean = false,
    val message: String = "",
    val admin: Boolean = false,
    val networks: List<WifiNetwork> = emptyList(),
    val problems: List<String> = emptyList(),
    val saved: Boolean = false,
    val name: String = "",
    val target: FoundNode? = null,       // the node being configured: it is looked for again after it restarts
    val checking: Boolean = false,       // the app is reading what the node did with its connection
    val outcome: NodeOutcome? = null,
)

class NodeSetupViewModel(application: Application) : AndroidViewModel(application) {
    private val client = NodeBleClient(application)
    private val mutable = MutableStateFlow(NodeSetupState())
    val state: StateFlow<NodeSetupState> = mutable

    private var scanTimeout: kotlinx.coroutines.Job? = null
    private val scanStarts = ArrayDeque<Long>()
    private var checkJob: kotlinx.coroutines.Job? = null

    fun scan() {
        if (!client.bluetoothOn) { mutable.update { it.copy(message = tr("El Bluetooth del teléfono está apagado.")) }; return }
        // Android refuses a scan that is started more than five times in thirty seconds (and says nothing): ask the person to wait instead of failing silently.
        val now = System.currentTimeMillis()
        while (scanStarts.isNotEmpty() && now - scanStarts.first() > 30_000) scanStarts.removeFirst()
        if (scanStarts.size >= 4) { mutable.update { it.copy(message = tr("Espera unos segundos antes de buscar otra vez.")) }; return }
        scanStarts.addLast(now)
        mutable.update { it.copy(scanning = true, found = emptyList(), message = "") }
        // A search does not go on for ever (it uses the battery): after half a minute it stops by itself.
        scanTimeout?.cancel()
        scanTimeout = viewModelScope.launch { delay(30_000); if (mutable.value.scanning) stopScan() }
        val ok = client.startScan { node ->
            mutable.update { s -> s.copy(found = (s.found.filter { it.address != node.address } + node).sortedByDescending { it.rssi }) }
        }
        if (!ok) mutable.update { it.copy(scanning = false, message = tr("No se pudo empezar la búsqueda.")) }
    }

    fun stopScan() { scanTimeout?.cancel(); client.stopScan(); mutable.update { it.copy(scanning = false) } }

    fun connect(node: FoundNode) {
        stopScan()
        mutable.update { it.copy(step = NodeStep.Connecting, message = trf("Conectando con %s… (Android puede pedir emparejar)", node.name)) }
        viewModelScope.launch {
            if (!client.connect(node)) { mutable.update { it.copy(step = NodeStep.Search, message = trf("No se pudo conectar con %s.", node.name)) }; return@launch }
            val reply = client.request("hello")
            if (!reply.ok) { client.disconnect(); mutable.update { it.copy(step = NodeStep.Search, message = NodeProtocol.errorText(reply.error)) }; return@launch }
            val hello = NodeHello.from(reply.data)
            mutable.update { it.copy(step = NodeStep.SignIn, hello = hello, message = "", name = hello.name, target = node) }
        }
    }

    /** Creates the administrator of a new node with its set-up code, or signs in to a node that has users. */
    fun signIn(code: String, secret: String, user: String, password: String) {
        val hello = mutable.value.hello ?: return
        mutable.update { it.copy(busy = true, message = "") }
        viewModelScope.launch {
            val args = JSONObject().put("user", user).put("password", password)
            val reply = if (hello.setup) {
                val effective = code.ifBlank { SetupCode.derive(secret, hello.mac).orEmpty() }
                client.request("setup", args.put("code", effective.trim().uppercase()))
            } else client.request("login", args)
            if (reply.ok) {
                val isAdmin = hello.setup || reply.data.optStr("role") == "admin"
                mutable.update { it.copy(busy = false, step = NodeStep.Configure, admin = isAdmin, message = "") }
            } else mutable.update { it.copy(busy = false, message = NodeProtocol.errorText(reply.error)) }
        }
    }

    fun searchNetworks() {
        mutable.update { it.copy(busy = true, message = tr("Buscando redes Wi-Fi… (unos segundos)")) }
        viewModelScope.launch {
            val reply = client.request("wifi.scan", timeoutMs = 40_000)
            mutable.update {
                if (reply.ok) it.copy(busy = false, networks = WifiNetwork.list(reply.data), message = if (WifiNetwork.list(reply.data).isEmpty()) tr("No se oyó ninguna red.") else "")
                else it.copy(busy = false, message = NodeProtocol.errorText(reply.error))
            }
        }
    }

    fun apply(form: NodeSettingsPatch.Form) {
        val wrong = NodeSettingsPatch.problems(form)
        if (wrong.isNotEmpty()) { mutable.update { it.copy(message = "", problems = wrong, saved = false) }; return }
        mutable.update { it.copy(busy = true, message = "", problems = emptyList(), saved = false) }
        viewModelScope.launch {
            val reply = client.request("config.put", JSONObject().put("config", NodeSettingsPatch.build(form)))
            mutable.update {
                if (reply.ok) it.copy(busy = false, saved = true, message = tr("Guardado. Reinicia el nodo para aplicarlo."))
                else it.copy(busy = false, message = NodeProtocol.errorText(reply.error), problems = reply.problems())
            }
        }
    }

    fun reboot() {
        mutable.update { it.copy(busy = true) }
        viewModelScope.launch {
            val reply = client.request("reboot")
            client.disconnect()
            if (!reply.ok) { mutable.update { it.copy(busy = false, message = NodeProtocol.errorText(reply.error)) }; return@launch }
            check(firstWaitMs = 15_000)
        }
    }

    /** Looks for the node again over Bluetooth (it keeps advertising while it has no address) and reads what it did with its connection. */
    fun check(firstWaitMs: Long = 0) {
        val target = mutable.value.target ?: return
        mutable.update { it.copy(step = NodeStep.Verify, busy = true, checking = true, outcome = null, saved = false, message = tr("El nodo se reinicia. Comprobando su conexión…")) }
        checkJob?.cancel()
        checkJob = viewModelScope.launch {
            if (firstWaitMs > 0) delay(firstWaitMs)
            var last: NodeOutcome = NodeOutcome.Waiting
            var seen = false
            var failures = 0
            for (attempt in 1..12) {
                val node = findAgain(target)
                if (node != null && client.connect(node)) {
                    val reply = client.request("hello", timeoutMs = 10_000)
                    client.disconnect()
                    if (reply.ok) {
                        seen = true
                        val hello = NodeHello.from(reply.data)
                        last = NodeOutcome.of(hello)
                        mutable.update { it.copy(hello = hello) }
                        if (last is NodeOutcome.Online) break
                        if (last is NodeOutcome.Failed && ++failures >= 2) break   // the second time the same reason is not a coincidence
                    }
                }
                mutable.update { it.copy(message = trf("Comprobando la conexión… (intento %s de 12)", attempt)) }
                delay(6_000)
            }
            mutable.update {
                it.copy(busy = false, checking = false, outcome = last,
                    message = if (seen) "" else tr("No se volvió a ver el nodo por Bluetooth. Con cable Ethernet, búscalo en tu red o en Studio. Sin cable y sin Wi-Fi guardado, a los 90 s de arrancar abre su Wi-Fi ARMOR-SETUP-… (la contraseña es su código de configuración)."))
            }
        }
    }

    private suspend fun findAgain(target: FoundNode, timeoutMs: Long = 8_000): FoundNode? {
        var found: FoundNode? = null
        if (!client.startScan { node -> if (node.address == target.address || node.name == target.name) found = node }) return null
        val end = System.currentTimeMillis() + timeoutMs
        while (found == null && System.currentTimeMillis() < end) delay(300)
        client.stopScan()
        return found
    }

    /** Leaves the set-up: a check that was still running is stopped too (it would otherwise put the screen back on "Verificar" after it was closed). */
    fun close() { checkJob?.cancel(); scanTimeout?.cancel(); client.stopScan(); client.disconnect(); mutable.value = NodeSetupState() }

    override fun onCleared() { client.stopScan(); client.disconnect() }
}

private fun blePermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT) else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

private fun hasBlePermissions(context: Context): Boolean = blePermissions().all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

@Composable
fun NodeSetupScreen(onClose: () -> Unit, origin: String = "", model: NodeSetupViewModel = viewModel()) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val state by model.state.collectAsStateWithLifecycle()
    var granted by remember { mutableStateOf(hasBlePermissions(context)) }
    var paired by remember { mutableStateOf<Pairing?>(null) }   // the node (and server) of the pairing code that was read
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result -> granted = result.values.all { it }; if (granted) model.scan() }

    // Back goes one step back (to the search, disconnected), and from the search it leaves the set-up: it used to close the app or change the section hidden behind.
    androidx.activity.compose.BackHandler { if (state.step == NodeStep.Search) { model.close(); onClose() } else model.close() }
    Column(Modifier.fillMaxSize().padding(12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(tr("Configurar nodo por Bluetooth"), style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = { model.close(); onClose() }) { Text(tr("Cerrar")) }
        }
        var requireBond by remember { mutableStateOf(es.electrohobby3d.armor.model.BleBond.required(context)) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Switch(requireBond, { requireBond = it; es.electrohobby3d.armor.model.BleBond.setRequired(context, it) })
            Column {
                Text(tr("Exigir Bluetooth emparejado y cifrado"))
                Text(tr("Antes de enviar contraseñas a un nodo por Bluetooth, la app exige que el emparejamiento esté hecho."), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (state.message.isNotBlank()) Text(state.message, color = if (state.saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        when (state.step) {
            NodeStep.Search -> SearchStep(state, granted, origin, paired, onPaired = { paired = it }, onSearch = { if (granted) model.scan() else permission.launch(blePermissions()) }, onStop = model::stopScan, onPick = model::connect)
            NodeStep.Connecting -> Text(tr("Conectando… Si Android pregunta por emparejar, acepta y escribe el PIN que muestra el nodo en su consola USB."))
            NodeStep.SignIn -> SignInStep(state, onSignIn = model::signIn, onBack = { model.close() })
            NodeStep.Configure -> ConfigureStep(state, onScanWifi = model::searchNetworks, onApply = model::apply, onReboot = model::reboot)
            NodeStep.Verify -> VerifyStep(state, onAgain = { model.check() }, onReconfigure = { state.target?.let(model::connect) }, onDone = { model.close(); onClose() })
        }
    }
}

@Composable
private fun SearchStep(state: NodeSetupState, granted: Boolean, origin: String, paired: Pairing?, onPaired: (Pairing) -> Unit, onSearch: () -> Unit, onStop: () -> Unit, onPick: (FoundNode) -> Unit) {
    Text(tr("Para un nodo sin cable Ethernet o sin dirección todavía. El nodo tiene que estar encendido y con el Bluetooth activo (un nodo nuevo lo tiene mientras no tenga usuarios)."), style = MaterialTheme.typography.bodySmall)
    if (!granted) Text(tr("La app necesita el permiso de Bluetooth cercano para buscar nodos."), style = MaterialTheme.typography.bodySmall)
    Button(onClick = if (state.scanning) onStop else onSearch, modifier = Modifier.fillMaxWidth()) { Text(if (state.scanning) tr("Parar la búsqueda") else tr("Buscar nodos")) }
    PairingSection(origin, paired, onPaired)
    val matches = { node: FoundNode -> paired != null && node.name.contains(paired.nodeId, ignoreCase = true) }
    state.found.sortedByDescending { matches(it) }.forEach { node ->
        Card(Modifier.fillMaxWidth().clickable { onPick(node) }) {
            Column(Modifier.padding(12.dp).fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(node.name); Text("${node.rssi} dBm", style = MaterialTheme.typography.labelMedium) }
                if (matches(node)) Text(tr("Este nodo coincide con el código leído"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
    if (state.scanning && state.found.isEmpty()) Text(tr("Buscando…"))
}

@Composable
private fun SignInStep(state: NodeSetupState, onSignIn: (String, String, String, String) -> Unit, onBack: () -> Unit) {
    val hello = state.hello ?: return
    var code by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("admin") }
    var password by remember { mutableStateOf("") }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(hello.name.ifBlank { hello.nodeId }, style = MaterialTheme.typography.titleMedium)
            Text(hello.kind.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(trf("MAC %s · firmware %s", hello.mac, hello.firmware), style = MaterialTheme.typography.bodySmall)
            Text(if (hello.hasIp) trf("Red: %s", hello.ip) else tr("Sin dirección de red todavía"), style = MaterialTheme.typography.bodySmall)
            if (hello.staConnected) Text("Wi-Fi: ${hello.staSsid}", style = MaterialTheme.typography.bodySmall)
        }
    }
    if (hello.setup) {
        Text(tr("Este nodo no tiene usuarios. Escribe el código de configuración (el que muestra por su consola USB, o el de la flota) y elige el administrador."), style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(code, { code = it }, label = { Text(tr("Código de configuración")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        PasswordField(secret, { secret = it }, tr("…o el secreto de la flota (calcula el código desde la MAC)"), modifier = Modifier.fillMaxWidth())
    } else Text(tr("Inicia sesión con un usuario del nodo."), style = MaterialTheme.typography.bodySmall)
    OutlinedTextField(user, { user = it }, label = { Text(tr("Usuario")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
    PasswordField(password, { password = it }, if (hello.setup) tr("Contraseña nueva (8 caracteres o más)") else tr("Contraseña"), modifier = Modifier.fillMaxWidth())
    Button(onClick = { onSignIn(code, secret, user, password) }, enabled = !state.busy && user.isNotBlank() && password.isNotEmpty() && (!hello.setup || code.isNotBlank() || secret.isNotBlank()), modifier = Modifier.fillMaxWidth()) {
        Text(if (hello.setup) tr("Crear administrador") else tr("Entrar"))
    }
    OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text(tr("Elegir otro nodo")) }
}

/** A password field with an eye that shows or hides it while held down... no, while toggled: tap it to see what was typed, tap again to hide it. */
@Composable
private fun PasswordField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value, onValueChange, label = { Text(label) }, singleLine = true, modifier = modifier,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = if (visible) tr("Ocultar contraseña") else tr("Mostrar contraseña"))
            }
        },
    )
}

@Composable
private fun ConfigureStep(state: NodeSetupState, onScanWifi: () -> Unit, onApply: (NodeSettingsPatch.Form) -> Unit, onReboot: () -> Unit) {
    var name by remember(state.name) { mutableStateOf(state.name) }
    var useWifi by remember { mutableStateOf<Boolean?>(null) }
    var ssid by remember { mutableStateOf("") }
    var wifiPassword by remember { mutableStateOf("") }
    var fixed by remember { mutableStateOf<Boolean?>(null) }
    var address by remember { mutableStateOf("") }
    var netmask by remember { mutableStateOf("255.255.255.0") }
    var gateway by remember { mutableStateOf("") }
    var dns by remember { mutableStateOf("") }
    var brokerUri by remember { mutableStateOf("") }
    var brokerUser by remember { mutableStateOf("") }
    var brokerPassword by remember { mutableStateOf("") }
    var bluetooth by remember { mutableStateOf("") }
    val form = NodeSettingsPatch.Form(name, useWifi, ssid, wifiPassword, fixed, address, netmask, gateway, dns, brokerUri, brokerUser, brokerPassword, bluetooth)
    val formProblems = NodeSettingsPatch.problems(form)
    if (!state.admin) { Text(tr("Este usuario sólo puede mirar: para cambiar la configuración hace falta un administrador.")); return }

    state.hello?.let { Text(it.kind.label + " · " + it.nodeId, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
    Text(tr("Nombre y conexión"), style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(name, { name = it }, label = { Text(tr("Nombre del nodo")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
    listOf(null to tr("no cambiar"), false to tr("Conexión por cable Ethernet"), true to tr("Conexión por Wi-Fi (router o punto de acceso)")).forEach { (value, label) ->
        Row(Modifier.clickable { useWifi = value }, verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = useWifi == value, onClick = { useWifi = value }); Text(label) }
    }
    if (useWifi == true) {
        Button(onClick = onScanWifi, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text(tr("Buscar redes Wi-Fi")) }
        state.networks.forEach { network ->
            Card(Modifier.fillMaxWidth().clickable { ssid = network.ssid }) {
                Row(Modifier.padding(10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(network.ssid); Text(trf("%s dBm · canal %s · %s", network.rssi, network.channel, network.security), style = MaterialTheme.typography.labelSmall) }
            }
        }
        OutlinedTextField(ssid, { ssid = it }, label = { Text(tr("Nombre de la red (SSID)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        PasswordField(wifiPassword, { wifiPassword = it }, tr("Contraseña del Wi-Fi"), modifier = Modifier.fillMaxWidth())
        Text(tr("El nodo sólo usa redes de 2,4 GHz. Al reiniciar, la app vuelve a buscarlo por Bluetooth y te dice si se ha conectado o por qué no."), style = MaterialTheme.typography.bodySmall)
    }
    Text(tr("Dirección de red"), style = MaterialTheme.typography.titleMedium)
    listOf(null to tr("no cambiar"), false to tr("Automática (DHCP)"), true to tr("Dirección fija")).forEach { (value, label) ->
        Row(Modifier.clickable { fixed = value }, verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = fixed == value, onClick = { fixed = value }); Text(label) }
    }
    if (fixed == true) {
        OutlinedTextField(address, { address = it }, label = { Text(tr("Dirección IP (por ejemplo 192.168.0.60)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(netmask, { netmask = it }, label = { Text(tr("Máscara de subred")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(gateway, { gateway = it }, label = { Text(tr("Puerta de enlace (el router)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(dns, { dns = it }, label = { Text(tr("DNS (vacío: la puerta de enlace)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
    }
    HorizontalDivider()
    Text(tr("Broker (opcional)"), style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(brokerUri, { brokerUri = it }, label = { Text(tr("Dirección del broker (mqtt://host:puerto)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(brokerUser, { brokerUser = it }, label = { Text(tr("Usuario del broker")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
    PasswordField(brokerPassword, { brokerPassword = it }, tr("Contraseña del broker"), modifier = Modifier.fillMaxWidth())
    HorizontalDivider()
    Text(tr("Bluetooth después del reinicio"), style = MaterialTheme.typography.titleMedium)
    listOf("" to tr("no cambiar"), "setup" to tr("sólo mientras el nodo no tenga usuarios"), "always" to tr("siempre (hace falta iniciar sesión)"), "off" to tr("apagado")).forEach { (value, label) ->
        Row(Modifier.clickable { bluetooth = value }, verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = bluetooth == value, onClick = { bluetooth = value }); Text(label) }
    }
    if (state.problems.isNotEmpty()) Text(tr("Valores que el nodo no acepta: ") + state.problems.joinToString("; "), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    if (formProblems.isNotEmpty()) formProblems.forEach { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    Button(onClick = { onApply(form) }, enabled = !state.busy && formProblems.isEmpty(), modifier = Modifier.fillMaxWidth()) { Text(tr("Guardar en el nodo")) }
    if (state.saved) OutlinedButton(onClick = onReboot, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text(tr("Reiniciar el nodo y comprobar la conexión")) }
}

@Composable
private fun VerifyStep(state: NodeSetupState, onAgain: () -> Unit, onReconfigure: () -> Unit, onDone: () -> Unit) {
    if (state.checking) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(tr("Esto tarda hasta un par de minutos: el nodo se reinicia y se conecta."), style = MaterialTheme.typography.bodySmall)
    }
    when (val outcome = state.outcome) {
        is NodeOutcome.Online -> Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr("El nodo está en la red"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text(trf("Dirección: %s", outcome.ip))
                if (outcome.ssid.isNotBlank()) Text("Wi-Fi: ${outcome.ssid}")
                Text(trf("Ya puedes abrir su panel en http://%s/ o añadirlo en Studio.", outcome.ip), style = MaterialTheme.typography.bodySmall)
            }
        }
        is NodeOutcome.Failed -> Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr("El nodo no se ha conectado"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                Text(outcome.reason)
                Text(tr("Sigue con el Bluetooth encendido mientras no tenga red: puedes corregir el Wi-Fi y probar otra vez."), style = MaterialTheme.typography.bodySmall)
            }
        }
        else -> if (!state.checking && state.message.isNotBlank()) Text(state.message, color = MaterialTheme.colorScheme.error)
    }
    if (state.checking && state.message.isNotBlank()) Text(state.message)
    if (!state.checking) {
        OutlinedButton(onClick = onAgain, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text(tr("Volver a comprobar")) }
        if (state.outcome is NodeOutcome.Failed) Button(onClick = onReconfigure, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) { Text(tr("Cambiar la configuración")) }
        TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(tr("Terminar")) }
    }
}

/** The pairing code of a node: shown as a QR code (the name of the node and the address of the server, no secret) or read with the camera, which marks the node in the list. */
@Composable
private fun PairingSection(origin: String, paired: Pairing?, onPaired: (Pairing) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var open by remember { mutableStateOf(false) }
    var nodeId by remember { mutableStateOf(paired?.nodeId.orEmpty()) }
    var message by remember { mutableStateOf("") }
    val text = PairingCode.build(nodeId.trim(), origin)
    Text(tr("Código de emparejamiento"), style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { open = !open }, modifier = Modifier.weight(1f)) { Text(if (open) tr("Ocultar el código") else tr("Mostrar el código")) }
        OutlinedButton(onClick = {
            val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
            GmsBarcodeScanning.getClient(context, options).startScan()
                .addOnSuccessListener { barcode ->
                    val read = PairingCode.parse(barcode.rawValue)
                    if (read == null) message = tr("Ese código no es un código de emparejamiento de A.R.M.O.R.")
                    else {
                        onPaired(read); nodeId = read.nodeId
                        message = trf("Código leído: nodo %s en %s.", read.nodeId, read.server) +
                            if (origin.isNotBlank() && PairingCode.cleanServer(origin) != read.server) " " + tr("El servidor del código no es el de esta app.") else ""
                    }
                }
                .addOnCanceledListener { }
                .addOnFailureListener { message = tr("No se pudo abrir el lector de códigos en este teléfono.") }
        }, modifier = Modifier.weight(1f)) { Text(tr("Escanear el código")) }
    }
    if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodySmall)
    if (open) {
        OutlinedTextField(nodeId, { nodeId = it.lowercase() }, label = { Text(tr("Nombre del nodo (para el código)")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        val picture = remember(text) { text?.let { qrBitmap(it) } }
        if (picture == null) Text(if (origin.isBlank()) tr("Configura el servidor en Ajustes para mostrar el código.") else tr("El nombre del nodo o la dirección del servidor no es válida."), style = MaterialTheme.typography.bodySmall)
        else {
            androidx.compose.foundation.Image(picture.asImageBitmap(), contentDescription = tr("Código QR de emparejamiento del nodo"), modifier = Modifier.fillMaxWidth().aspectRatio(1f))
            Text(tr("El código lleva solo el nombre del nodo y la dirección del servidor, sin contraseña."), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** The QR code of a text as a picture (black on white, with the quiet border a reader needs), or null when it cannot be drawn. */
private fun qrBitmap(text: String): android.graphics.Bitmap? = try {
    val size = 512
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 2, EncodeHintType.CHARACTER_SET to "UTF-8"))
    val pixels = IntArray(size * size) { if (matrix.get(it % size, it / size)) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    android.graphics.Bitmap.createBitmap(pixels, size, size, android.graphics.Bitmap.Config.ARGB_8888)
} catch (_: Exception) { null }
