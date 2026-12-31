// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/ArmorActivity.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - mobile operator client: the shell (top bar, bottom bar, dialogs) around the screens.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import es.electrohobby3d.armor.network.CapabilityAction
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.LocalContext
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import es.electrohobby3d.armor.model.CameraView
import es.electrohobby3d.armor.model.EnrolmentCode
import es.electrohobby3d.armor.network.EnrolmentReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import es.electrohobby3d.armor.model.Alarm
import es.electrohobby3d.armor.update.AppUpdateState
import es.electrohobby3d.armor.update.AppUpdateViewModel
import es.electrohobby3d.armor.update.ServerAppUpdateViewModel
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.URI

class ArmorActivity : ComponentActivity() {
    /** The phone's own question (fingerprint, face, PIN); it has to be made while the activity is created. */
    lateinit var deviceAuth: AndroidDeviceAuth
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        deviceAuth = AndroidDeviceAuth(this)
        Tr.init(this)
        TrustPins.install(PreferencesStore(getSharedPreferences("armor-control", Context.MODE_PRIVATE)))
        filterObscuredTouches(LockSettings(PreferencesStore(getSharedPreferences("armor-control", Context.MODE_PRIVATE))).blockObscured)
        OpenCamera.fromIntent(intent)
        setContent { ArmorScreen() }
    }

    private var obscuredFilterOn = ObscuredTouchPolicy.ENABLED_BY_DEFAULT
    private val obscuredGesture = ObscuredGesture()

    /** Switches the protection against a touch given through another app's window. */
    fun filterObscuredTouches(on: Boolean) {
        obscuredFilterOn = on
        ObscuredTouchPolicy.apply(window, on)
    }

    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean =
        if (obscuredGesture.drop(event.actionMasked, event.flags, obscuredFilterOn)) true else super.dispatchTouchEvent(event)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        OpenCamera.fromIntent(intent)
    }
}

/** The six places of the bottom bar: an icon each, and the word only under the one that is open. */
private enum class Section(private val key: String, val icon: ImageVector) {
    Status("Estado", Icons.Filled.Shield), Radar("Radar", Icons.Filled.Radar), Alarms("Alarmas", Icons.Filled.NotificationsActive), Devices("Dispositivos", Icons.Filled.Sensors),
    Cameras("Cámaras", Icons.Filled.Videocam), More("Más", Icons.Filled.GridView);
    val label: String get() = tr(key)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArmorScreen(viewModel: ArmorViewModel = viewModel(), updateViewModel: AppUpdateViewModel = viewModel(), serverUpdates: ServerAppUpdateViewModel = viewModel()) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember { context.getSharedPreferences("armor-control", Context.MODE_PRIVATE) }
    // The server's session is kept (sealed in the Keystore) so the app opens signed in; the password never is.
    // With the option "tie the key to the unlocking of the phone" (off by default) the key is one Android lets be used only while the phone is unlocked.
    var keyBound by remember { mutableStateOf(KeyBoxes.bound(context)) }
    val vault = remember(keyBound) { KeyBoxes.sessionVault(context, keyBound) }
    // "Remember me" is off until the person turns it on: then the user and the password are sealed in the Keystore with a key of their own, for this server only.
    val credentials = remember(keyBound) { KeyBoxes.credentialVault(context, keyBound) }
    var rememberMe by rememberSaveable { mutableStateOf(credentials.has()) }
    // The lock of the phone: before the sensitive actions (on by default on a phone that has any lock) and, if the person or the server wants it, to open the app.
    val lockSettings = remember { LockSettings(PreferencesStore(context.getSharedPreferences("armor-control", Context.MODE_PRIVATE))) }
    val phoneAuth: DeviceAuth = remember { (context as? ArmorActivity)?.deviceAuth ?: NoDeviceAuth }
    val lockPolicy = remember { LockPolicy(lockSettings, phoneAuth::availability, SystemClock::elapsedRealtime) }
    // A trusted phone (off until the person turns it on): a key that never leaves the phone renews the session by signing a challenge.
    val trustedSettings = remember { TrustedPhoneSettings(PreferencesStore(context.getSharedPreferences("armor-control", Context.MODE_PRIVATE))) }
    var trustedOn by remember { mutableStateOf(trustedSettings.enabled) }
    remember(viewModel) { viewModel.trusted = TrustedPhone(SharedFeed.api, KeystoreSigner(), trustedSettings) { android.os.Build.MODEL.orEmpty() } }
    val lockGate = remember { LockGate(lockPolicy, phoneAuth) }
    var locked by rememberSaveable { mutableStateOf(lockPolicy.openRequired()) }
    var lockStatus by remember { mutableStateOf(lockPolicy.status()) }
    var blockObscured by remember { mutableStateOf(lockSettings.blockObscured) }
    val lockScope = rememberCoroutineScope()
    var pendingRemember by remember { mutableStateOf<StoredCredentials?>(null) }   // typed with the box on; kept only once the server has accepted the sign-in
    var origin by rememberSaveable { mutableStateOf(preferences.getString("origin", "") ?: "") }
    val savedUri = remember(origin) { runCatching { URI(origin) }.getOrNull() }
    var serverHost by rememberSaveable { mutableStateOf(savedUri?.host.orEmpty()) }
    var serverPort by rememberSaveable { mutableStateOf(if (savedUri?.port in 1..65535) savedUri?.port.toString() else "8080") }
    // The two addresses of the house: the private one used at home and the one for away from home (optional); the place of the phone says which is in use.
    val addressStore = remember { PreferencesStore(preferences) }
    val networkWatcher = remember { NetworkWatcher(context) }
    DisposableEffect(networkWatcher) { networkWatcher.start(); onDispose { networkWatcher.stop() } }
    val place by networkWatcher.place.collectAsStateWithLifecycle()
    val networkAvailable by networkWatcher.available.collectAsStateWithLifecycle()
    val savedAway = remember { ServerAddresses.load(addressStore).away?.let { runCatching { URI(it.origin) }.getOrNull() } }
    var awayHost by rememberSaveable { mutableStateOf(savedAway?.let { (if (it.scheme == "https") "https://" else "") + it.host }.orEmpty()) }
    var awayPort by rememberSaveable { mutableStateOf(if ((savedAway?.port ?: -1) in 1..65535) savedAway?.port.toString() else "443") }
    var addresses by remember { mutableStateOf(ServerAddresses.load(addressStore)) }
    var username by rememberSaveable { mutableStateOf(preferences.getString("user", "") ?: "") }
    var password by rememberTyped("signin.password")   // in memory only, through a rotation: never handed to the saved state of the screen
    var section by rememberSaveable { mutableStateOf(Section.Status) }
    var closedBanner by rememberSaveable { mutableStateOf<String?>(null) }
    var moreTab by rememberSaveable { mutableStateOf<MoreTab?>(null) }
    // The weather's place, remembered between launches; nothing is asked of Open-Meteo until one is chosen.
    val savedPlace = remember {
        val name = preferences.getString("wx_name", null)
        val lat = preferences.getString("wx_lat", null)?.toDoubleOrNull()
        val lon = preferences.getString("wx_lon", null)?.toDoubleOrNull()
        if (name != null && lat != null && lon != null) es.electrohobby3d.armor.model.Place(name, preferences.getString("wx_region", null), preferences.getString("wx_country", null), lat, lon) else null
    }
    var weatherRestored by rememberSaveable { mutableStateOf(false) }
    var confirmMode by remember { mutableStateOf<String?>(null) }
    var armingPicker by remember { mutableStateOf(false) }   // the picker of the arming modes of the server (Away, Home, Night), while the server has them on
    var confirmCommand by remember { mutableStateOf<Pair<es.electrohobby3d.armor.model.SiteDevice, String>?>(null) }   // a command to a device that asks first (a circuit of the board, a critical one)
    var grid by rememberSaveable { mutableIntStateOf(4) }
    var expanded by remember { mutableStateOf<CameraView?>(null) }
    var about by remember { mutableStateOf(false) }
    var profile by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    var splash by rememberSaveable { mutableStateOf(true) }
    var restoring by rememberSaveable { mutableStateOf(true) }   // trying the session kept from last time, before the sign-in is shown
    var nodeSetup by rememberSaveable { mutableStateOf(false) }   // configuring a field node over Bluetooth, with or without a server
    val state by viewModel.state.collectAsStateWithLifecycle()
    val noticeLevels by viewModel.noticeLevels.collectAsStateWithLifecycle()
    val voiceState by viewModel.voice.collectAsStateWithLifecycle()
    val spokenState by viewModel.spoken.collectAsStateWithLifecycle()
    val securityState by viewModel.security.collectAsStateWithLifecycle()
    val reportsState by viewModel.reports.collectAsStateWithLifecycle()
    val batteryState by viewModel.battery.collectAsStateWithLifecycle()
    val serviceState by viewModel.service.collectAsStateWithLifecycle()
    val controlState by viewModel.control.collectAsStateWithLifecycle()
    val machineState by viewModel.machine.collectAsStateWithLifecycle()
    var loginCode by rememberSaveable { mutableStateOf("") }
    // The panel of a node that is open (null: the list), and the addresses opened lately.
    var nodePanel by rememberSaveable { mutableStateOf<String?>(null) }
    var panelFirst by remember { mutableStateOf<String?>(null) }   // not saved: it may hold a one-use ticket
    val serverPanel by viewModel.serverPanel.collectAsStateWithLifecycle()
    LaunchedEffect(serverPanel) { serverPanel?.let { panelFirst = it.first; nodePanel = it.address; viewModel.serverPanelTaken() } }
    var recentNodes by remember { mutableStateOf((preferences.getString("recent_nodes", "") ?: "").split(",").mapNotNull { NodeAddress.parse(it) }) }
    var watching by rememberSaveable { mutableStateOf(preferences.getBoolean("watch", false)) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val lifecycleOwner = LocalLifecycleOwner.current
    val validOrigin = ServerEndpoint.parse(origin) != null
    val currentOrigin = ServerEndpoint.parse(origin)?.origin.orEmpty()
    LaunchedEffect(state.authenticated, state.trustedDevices, trustedOn, currentOrigin) { if (state.authenticated && trustedOn && state.trustedDevices && currentOrigin.isNotBlank()) viewModel.registerTrustedQuietly(currentOrigin) }
    val snackbar = remember { SnackbarHostState() }
    val updateState by updateViewModel.state.collectAsStateWithLifecycle()
    val serverUpdate by serverUpdates.state.collectAsStateWithLifecycle()
    // On connecting, the server of the house is asked whether it holds a newer app (for this phone or its watch). It only asks: downloading and installing need a tap.
    LaunchedEffect(state.authenticated, currentOrigin) { if (state.authenticated && currentOrigin.isNotBlank()) serverUpdates.check(currentOrigin) else serverUpdates.forget() }

    // When the person turned it on: one check per cold start against GitHub's own release feed - never
    // automatic beyond that: download and install both need an explicit tap
    // from the operator (see MoreScreens.kt's UpdateScreen and the dialog
    // below).
    var checkUpdatesOnStart by remember { mutableStateOf(preferences.getBoolean("check_updates_on_start", false)) }
    // Off unless the person turned it on: nothing asks GitHub on its own otherwise.
    LaunchedEffect(Unit) { if (checkUpdatesOnStart) updateViewModel.checkForUpdate() }
    LaunchedEffect(state.authenticated, currentOrigin) {
        if (state.authenticated && currentOrigin.isNotBlank() && Push.available) Push.token(context.applicationContext) { token -> val sentTo = currentOrigin; viewModel.registerPush(sentTo, token) { WatchPace.markRegistered(context.applicationContext, sentTo) } }
    }
    // With the lock to open the app, its content is not left in the miniature of the recent apps either.
    val activity = LocalContext.current as? android.app.Activity
    val secretShown = securityState.setupSecret != null || securityState.recoveryCodes.isNotEmpty()
    LaunchedEffect(lockStatus, secretShown) { activity?.let { RecentsPrivacy.apply(it, RecentsPrivacy.hidden(lockPolicy.openRequired(), secretShown)) } }
    // What the server asks of the lock is kept, so it also holds when the app opens before the sign-in.
    LaunchedEffect(state.deviceLock, state.authenticated, state.factsKnown) {
        if (state.authenticated && state.factsKnown) { lockSettings.server = ServerLock.parse(state.deviceLock); lockStatus = lockPolicy.status() }
    }
    DisposableEffect(viewModel, lockGate) {
        viewModel.sensitiveGate = lockGate
        onDispose { if (viewModel.sensitiveGate === lockGate) viewModel.sensitiveGate = null }
    }
    // A notice about a camera asked to open it: once the person is signed in and the camera is known, the app goes to the Cameras place with it in full screen.
    val openCamera by OpenCamera.requested.collectAsStateWithLifecycle()
    LaunchedEffect(openCamera, state.authenticated, state.cameras) {
        val id = openCamera ?: return@LaunchedEffect
        if (!state.authenticated) return@LaunchedEffect
        val found = state.cameras.firstOrNull { it.id == id }
        if (found != null) { section = Section.Cameras; moreTab = null; expanded = found }
        if (found != null || state.cameras.isNotEmpty()) OpenCamera.taken()
    }
    // The session kept from last time is tried only once the person is recognised.
    LaunchedEffect(locked) {
        if (locked) return@LaunchedEffect
        if (restoring && !state.authenticated && currentOrigin.isNotBlank()) viewModel.tryRestore(currentOrigin, vault.load(currentOrigin)) { vault.forget(currentOrigin) }
        restoring = false
    }

    // Resumes a pending install after the operator grants the one-time
    // "install unknown apps" permission and returns to A.R.M.O.R. Control -
    // no second network download, no re-trusting a stale cache file (see
    // AppUpdateViewModel.resumeInstallAfterPermissionApproval's own doc).
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) { updateViewModel.resumeInstallAfterPermissionApproval(); serverUpdates.resumeInstallAfterPermissionApproval(); lockStatus = lockPolicy.status() }
            if (event == Lifecycle.Event.ON_STOP) lockPolicy.left()
            if (event == Lifecycle.Event.ON_START && lockPolicy.returned()) locked = true
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // The widget of the home screen follows what the app reads.
    LaunchedEffect(state.snapshot.mode, state.authenticated) { if (state.snapshot.mode != "unknown") StatusWidget.refresh(context) }
    // While the app is on screen everything refreshes every ten seconds and alarms are announced.
    var lastSavedCookie by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(state.authenticated, currentOrigin) {
        if (state.authenticated && currentOrigin.isNotBlank()) lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.pollOnce(currentOrigin, context.applicationContext)
                // The server renews a session that is in use: keep the renewed cookie.
                // (only when it changed: sealing it with the Keystore and writing it every ten seconds for nothing wears the flash)
                viewModel.sessionCookie(currentOrigin)?.let { cookie -> if (cookie != lastSavedCookie) { vault.save(currentOrigin, cookie.first, cookie.second); lastSavedCookie = cookie } }
                delay(LiveNotices.pollDelay(viewModel.lastNoticeAt, System.currentTimeMillis()))
            }
        }
    }
    // The live channel of the server: small notices of what changed make the screens read it at once, and the asking above slows down while they arrive (it stays as the net under the channel).
    LaunchedEffect(state.authenticated, currentOrigin) {
        if (state.authenticated && currentOrigin.isNotBlank()) lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val channel = LiveChannel(currentOrigin, { viewModel.sessionCookie(currentOrigin) }, { notice -> viewModel.liveNotice(currentOrigin, notice) }, { })
            channel.start()
            try { awaitCancellation() } finally { channel.stop() }
        }
    }
    // The phone changed place (home Wi-Fi, mobile data, VPN): the address for the new place is taken, carrying the session over, only if the session holds there. The old address stays otherwise.
    fun takeAddress(moved: String?) {
        if (moved == null) return
        origin = moved
        preferences.edit().putString("origin", moved).apply()
        if (watching) AlarmWatcherService.start(context)   // the watch reads the address again
    }
    // The address of home may be anyone's on a Wi-Fi that is not the person's own.
    fun placeHere(): NetworkPlace = HomeWifi.place(place, HomeWifi.current(context), HomeWifi.load(addressStore))
    fun moveSession(from: String, to: String) {
        val move = HomeWifi.move(to, addresses, HomeWifi.current(context), HomeWifi.load(addressStore))
        viewModel.moveTo(from, to, move, vault.load(to)?.let { it.name to it.value }) { takeAddress(it) }
    }
    LaunchedEffect(place, state.authenticated, addresses) {
        if (!state.authenticated || place == NetworkPlace.Unknown) return@LaunchedEffect
        val wanted = addresses.chosen(placeHere())
        val now = ServerEndpoint.parse(origin)
        if (wanted != null && now != null && wanted != now) moveSession(now.origin, wanted.origin)
    }
    // Android 17 asks before an app may reach the devices of the local network, the server of the house among them.
    val localNetworkPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) viewModel.say(tr("Sin permiso de red local no se puede llegar al servidor de casa. Concédelo en los ajustes de la aplicación."))
    }
    LaunchedEffect(currentOrigin) {
        if (LocalNetwork.needed(android.os.Build.VERSION.SDK_INT, currentOrigin) && context.checkSelfPermission(LocalNetwork.PERMISSION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            localNetworkPermission.launch(LocalNetwork.PERMISSION)
        }
    }
    // Several passes without an answer of any kind: the address in use may be the wrong one for where the phone is, so the other one is tried (or the person is told what fails).
    LaunchedEffect(state.silent, state.silentRound, place, networkAvailable) {
        if (state.silent && state.authenticated) viewModel.reach(addresses, placeHere(), networkAvailable, quiet = state.silentRound > 1) { selection ->
            if (selection is Selection.Reached && selection.endpoint.origin != currentOrigin) moveSession(currentOrigin, selection.endpoint.origin)
        }
    }
    LaunchedEffect(state.authenticated) {
        if (state.authenticated && android.os.Build.VERSION.SDK_INT >= 33 && !AlarmNotifier.canNotify(context)) notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        // Not being signed in yet (no network, server down, phone still locked) never stops the watch: only signing out and the switch do.
        if (state.authenticated && watching) AlarmWatcherService.start(context)
    }
    // The Radar tab: the design of the site once, and the nodes' targets every second and a half while it is open and the app is on screen.
    LaunchedEffect(section, state.authenticated, currentOrigin) {
        if (state.authenticated && currentOrigin.isNotBlank() && section == Section.Radar) {
            if (!state.siteLoaded) viewModel.loadSite(currentOrigin)
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { viewModel.pollRadar(currentOrigin); delay(1_500) } }
        }
    }
    // The status screen summarises the alarm panels, the services and the security: they are asked every ten seconds while it is open and the app is on screen.
    LaunchedEffect(section, state.authenticated, currentOrigin) {
        if (state.authenticated && currentOrigin.isNotBlank() && section == Section.Status) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) { viewModel.pollAlarmPanels(currentOrigin); viewModel.pollServices(currentOrigin); viewModel.loadSecurity(currentOrigin); delay(10_000) }
            }
        }
    }
    // The Electrical screen (in the More menu): the meters every five seconds while it is open and the app is on screen.
    LaunchedEffect(section, moreTab, state.authenticated, currentOrigin) {
        if (state.authenticated && currentOrigin.isNotBlank() && section == Section.More && moreTab == MoreTab.Electrical) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { viewModel.pollElectrical(currentOrigin); delay(5_000) } }
        }
    }
    // The Alarm panels screen (in the More menu): the panels every three seconds while it is open and the app is on screen.
    LaunchedEffect(section, moreTab, state.authenticated, currentOrigin) {
        if (state.authenticated && currentOrigin.isNotBlank() && section == Section.More && moreTab == MoreTab.AlarmPanels) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { viewModel.pollAlarmPanels(currentOrigin); delay(3_000) } }
        }
    }
    // The Network screen (in the More menu): the internet and the devices every five seconds while it is open and the app is on screen.
    LaunchedEffect(section, moreTab, state.authenticated, currentOrigin) {
        if (state.authenticated && currentOrigin.isNotBlank() && section == Section.More && moreTab == MoreTab.Network) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { viewModel.pollNetwork(currentOrigin); delay(5_000) } }
        }
    }
    // The Solar screen (in the More menu): its equipment every five seconds while it is open and the app is on screen.
    LaunchedEffect(section, moreTab, state.authenticated, currentOrigin) {
        if (state.authenticated && currentOrigin.isNotBlank() && section == Section.More && moreTab == MoreTab.Solar) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { viewModel.pollSolar(currentOrigin); delay(5_000) } }
        }
    }
    // The Battery maintenance screen (in the More menu): the operation under way and the list every two seconds while it is open and the app is on screen.
    LaunchedEffect(section, moreTab, state.authenticated, currentOrigin) {
        if (state.authenticated && currentOrigin.isNotBlank() && section == Section.More && moreTab == MoreTab.Batteries) {
            viewModel.loadBattery(currentOrigin)
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { viewModel.pollBattery(currentOrigin); delay(2_000) } }
        }
    }
    // The events of the battery service mode go to the watch as the screen reads them (the background watch reads them too, at its own pace; both feed the same tracker, so nothing is told twice).
    LaunchedEffect(serviceState.board) { serviceState.board?.let { WatchRelay.onServiceBoard(context, it) } }
    // The battery service mode screen (in the More menu): the sessions every three seconds and the solar equipment (the groups to choose from) every six, while it is open and the app is on screen.
    LaunchedEffect(section, moreTab, state.authenticated, currentOrigin) {
        if (state.authenticated && currentOrigin.isNotBlank() && section == Section.More && moreTab == MoreTab.BatteryService) {
            viewModel.loadService(currentOrigin)
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { var pass = 0; while (true) { viewModel.pollService(currentOrigin); if (pass++ % 2 == 0) viewModel.pollSolar(currentOrigin); delay(3_000) } }
        }
    }
    // The Node control screen (in the More menu): the nodes, the order under way and the list every two seconds while it is open and the app is on screen.
    LaunchedEffect(section, moreTab, state.authenticated, currentOrigin) {
        if (state.authenticated && currentOrigin.isNotBlank() && section == Section.More && moreTab == MoreTab.NodeControl) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { viewModel.pollNodeHealth(currentOrigin); viewModel.pollControl(currentOrigin); delay(2_000) } }
        }
    }
    // The Update the machine screen (in the More menu): the switch and the programs once, then the job under way every two seconds while it is open and the app is on screen.
    LaunchedEffect(section, moreTab, state.authenticated, currentOrigin) {
        if (state.authenticated && currentOrigin.isNotBlank() && section == Section.More && moreTab == MoreTab.MachineUpdate) {
            viewModel.loadMachineUpdate(currentOrigin)
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { viewModel.pollMachineJob(currentOrigin); delay(2_000) } }
        }
    }
    // The Services screen (in the More menu): every service every eight seconds while it is open and the app is on screen.
    LaunchedEffect(section, moreTab, state.authenticated, currentOrigin) {
        if (state.authenticated && currentOrigin.isNotBlank() && section == Section.More && moreTab == MoreTab.Services) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { viewModel.pollServices(currentOrigin); delay(8_000) } }
        }
    }
    // The Node health screen (in the More menu): the report of every node every ten seconds while it is open and the app is on screen.
    LaunchedEffect(section, moreTab, state.authenticated, currentOrigin) {
        if (state.authenticated && currentOrigin.isNotBlank() && section == Section.More && moreTab == MoreTab.NodeHealth) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { viewModel.pollNodeHealth(currentOrigin); delay(10_000) } }
        }
    }
    // The Weather screen (in the More menu): load the remembered place once, the first time it is opened.
    LaunchedEffect(section, moreTab) {
        if (section == Section.More && moreTab == MoreTab.Weather && !weatherRestored) {
            weatherRestored = true
            savedPlace?.let { viewModel.loadWeather(it) }
        }
    }
    var reloadSite by remember { mutableIntStateOf(0) }
    LaunchedEffect(reloadSite) { if (reloadSite > 0 && currentOrigin.isNotBlank()) viewModel.loadSite(currentOrigin) }
    // Messages of the app appear briefly at the bottom, in plain words, once signed in (the sign-in screen shows its own).
    LaunchedEffect(state.message, state.authenticated) {
        val text = Friendly.message(state.message)
        if (text != null && state.authenticated) { snackbar.showSnackbar(text, duration = SnackbarDuration.Short); viewModel.dismissMessage() }
    }
    // A sign-in the server accepted with the box on is kept; and while the sign-in is shown, what was kept is filled in.
    LaunchedEffect(state.authenticated) {
        val pending = pendingRemember
        if (state.authenticated && pending != null) { credentials.save(pending.origin, pending.username, pending.password); pendingRemember = null }
    }
    LaunchedEffect(state.authenticated, currentOrigin, rememberMe) {
        if (!state.authenticated && rememberMe && currentOrigin.isNotBlank()) credentials.load(currentOrigin)?.let { username = it.username; password = it.password }
    }
    // The back button goes up one level instead of leaving the app.
    BackHandler(enabled = state.authenticated && (moreTab != null || section != Section.Status)) { if (moreTab != null) moreTab = null else section = Section.Status }

    // Turning the lock on proves that the phone can ask (so the person is not shut out by a switch that cannot be answered); turning it off proves it is the person.
    fun changeLock(turnOn: Boolean, wasRequired: Boolean, apply: () -> Unit) {
        if (!turnOn && !wasRequired) { apply(); lockStatus = lockPolicy.status(); return }
        lockScope.launch {
            val result = lockGate.prove()
            if (result == AuthResult.Success || (!turnOn && result == AuthResult.Unavailable)) apply()
            else viewModel.say(tr("No se ha cambiado: no se pudo comprobar con el bloqueo del teléfono."))
            lockStatus = lockPolicy.status()
        }
    }

    fun logout() {
        vault.clear()
        Push.forget(context)   // the token is dropped at Firebase too: if the server could not be told, its next message to this phone finds no one and the server forgets it
        AlarmWatcherService.stop(context)
        viewModel.logout(currentOrigin)
        profile = false; confirmLogout = false; section = Section.Status; moreTab = null
    }

    ArmorTheme {
        Surface(Modifier.fillMaxSize(), color = ArmorColors.Background) {
            if (splash) { ArmorSplash { splash = false }; return@Surface }
            if (locked) {
                LockScreen(
                    gate = lockGate, onUnlocked = { locked = false },
                    onPasswordInstead = { logout(); credentials.clear(); rememberMe = false; locked = false },   // the way out: the session and the remembered sign-in on the phone are forgotten
                )
                return@Surface
            }
            if (restoring && !state.authenticated && currentOrigin.isNotBlank()) { RestoringScreen(); return@Surface }
            if (nodeSetup) { NodeSetupScreen(onClose = { nodeSetup = false }, origin = currentOrigin); return@Surface }
            if (!state.authenticated) {
                val homeEndpoint = if (serverHost.isBlank()) null else ServerEndpoint.fromHostAndPort(serverHost, serverPort)
                val awayEndpoint = if (awayHost.isBlank()) null else ServerEndpoint.fromHostAndPort(awayHost, awayPort)
                val typedAddresses = ServerAddresses(homeEndpoint, awayEndpoint)
                val validAddresses = !typedAddresses.isEmpty && (serverHost.isBlank() || homeEndpoint != null) && (awayHost.isBlank() || awayEndpoint != null)
                LoginScreen(
                    host = serverHost, port = serverPort, username = username, password = password, busy = state.loading, message = state.message,
                    onHost = { serverHost = it.trim() }, onPort = { serverPort = it }, onUsername = { username = it }, onPassword = { password = it },
                    onLogin = {
                        if (validAddresses) {
                            typedAddresses.save(addressStore)
                            addresses = typedAddresses
                            val typedUser = username.trim(); val typedPassword = password; val remembered = rememberMe
                            // the address for this place is chosen (and the other one tried if it is silent) before the password is sent anywhere
                            viewModel.reach(typedAddresses, place, networkAvailable) { selection ->
                                if (selection is Selection.Reached) {
                                    val endpoint = selection.endpoint
                                    origin = endpoint.origin
                                    preferences.edit().putString("origin", endpoint.origin).putString("user", typedUser).apply()
                                    pendingRemember = if (remembered) StoredCredentials(endpoint.origin, typedUser, typedPassword) else null
                                    viewModel.login(endpoint.origin, typedUser, typedPassword)
                                }
                            }
                            password = ""
                        }
                    },
                    canLogin = validAddresses && username.isNotBlank() && password.isNotBlank(),
                    servers = remember(currentOrigin, state.loading) { ServerChoice.offered(vault.origins(), currentOrigin) }, serverInUse = currentOrigin,
                    onScanEnrolment = {
                        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
                        GmsBarcodeScanning.getClient(context, options).startScan()
                            .addOnSuccessListener { barcode ->
                                val read = EnrolmentCode.parse(barcode.rawValue)
                                val fields = read?.let { ServerChoice.fields(it.origin) }
                                val endpoint = read?.let { ServerEndpoint.parse(it.origin) }
                                if (read == null || fields == null || endpoint == null) { viewModel.say(tr("Ese código no es un código de alta de A.R.M.O.R.")); return@addOnSuccessListener }
                                lockScope.launch {
                                    val host = runCatching { java.net.URI(read.origin).host }.getOrNull().orEmpty()
                                    // the authority the code names is waited for by the connection that asks the server for its facts, so a private authority can be paired without installing it
                                    if (read.caFingerprint.isNotEmpty()) TrustPins.store()?.expectAuthority(host, read.caFingerprint)
                                    val facts = withContext(Dispatchers.IO) { runCatching { EnrolmentReader.read(read) }.getOrNull() }
                                    TrustPins.store()?.clearExpected(host)
                                    if (facts == null || !EnrolmentReader.agrees(read, facts)) { viewModel.say(tr("No se pudo comprobar el código de alta: ha caducado, ya se usó o el servidor no responde.")); return@launch }
                                    serverHost = fields.first; serverPort = fields.second; awayHost = ""; awayPort = "443"
                                    ServerAddresses(endpoint, null).also { it.save(addressStore); addresses = it }
                                    origin = endpoint.origin
                                    preferences.edit().putString("origin", endpoint.origin).apply()
                                    viewModel.say(trf("Servidor añadido: %s. Escribe tu usuario y tu contraseña.", ServerChoice.label(endpoint.origin)))
                                }
                            }
                            .addOnCanceledListener { }
                            .addOnFailureListener { viewModel.say(tr("No se pudo abrir el lector de códigos en este teléfono.")) }
                    },
                    onPickServer = { picked ->
                        val fields = ServerChoice.fields(picked)
                        val endpoint = ServerEndpoint.parse(picked)
                        if (fields != null && endpoint != null) {
                            val next = addresses.afterPicking(endpoint)
                            if (next != addresses) { serverHost = fields.first; serverPort = fields.second; awayHost = ""; awayPort = "443" }   // the away address belonged to the server before
                            next.save(addressStore); addresses = next
                            origin = endpoint.origin
                            preferences.edit().putString("origin", endpoint.origin).apply()
                            lockScope.launch { viewModel.tryRestore(endpoint.origin, vault.load(endpoint.origin)) { vault.forget(endpoint.origin) } }
                        }
                    },
                    awayHost = awayHost, awayPort = awayPort, onAwayHost = { awayHost = it.trim() }, onAwayPort = { awayPort = it },
                    onNodeSetup = { nodeSetup = true }, onAbout = { about = true },
                    challenge = securityState.loginChallenge != null, code = loginCode, onCode = { loginCode = it },
                    onSubmitCode = { if (currentOrigin.isNotBlank()) { viewModel.submitCode(currentOrigin, loginCode); loginCode = "" } },
                    onCancelCode = { loginCode = ""; viewModel.cancelCode() },
                    needsSecure = ServerEndpoint.needsSecureConnection(serverHost), publicIpNote = ServerEndpoint.usesPublicIpAddress(serverHost), onUseHttps = { serverHost = "https://" + serverHost.removePrefix("http://") },
                    remember = rememberMe, onRemember = { on -> rememberMe = on; if (!on) { credentials.clear(); pendingRemember = null } },
                )
            } else {
                Scaffold(
                    containerColor = ArmorColors.Background,
                    snackbarHost = { SnackbarHost(snackbar) },
                    topBar = {
                        TopBar(
                            host = savedUri?.host.orEmpty(), armed = state.snapshot.mode == "armed", known = state.snapshot.mode != "unknown", connected = state.authenticated, silentSince = if (state.silent) Friendly.clock(java.time.Instant.ofEpochMilli(state.lastReadAt).toString()) else null,
                            where = if (addresses.home != null && addresses.away != null) ServerEndpoint.parse(origin)?.let { if (addresses.isAway(it)) tr("Fuera de casa") else tr("En casa") }.orEmpty() else "",
                            onProfile = { profile = true }, onAbout = { about = true }, onLogout = { confirmLogout = true },
                            onPanic = if (state.panicGesture && state.can(CapabilityAction.OPERATE)) ({ viewModel.panicGesture(origin) }) else null,
                        )
                    },
                    bottomBar = {
                        NavigationBar(containerColor = ArmorColors.Surface, tonalElevation = 0.dp) {
                            Section.entries.forEach { item ->
                                val waiting = if (item == Section.Alarms) AlarmBannerPolicy.waiting(state.alarms).size else 0
                                NavigationBarItem(
                                    selected = section == item, onClick = { section = item; if (item == Section.More) moreTab = null }, alwaysShowLabel = false,
                                    icon = { if (waiting > 0) BadgedBox(badge = { Badge { Text(waiting.toString()) } }) { Icon(item.icon, contentDescription = item.label) } else Icon(item.icon, contentDescription = item.label) },
                                    label = { Text(item.label, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                                    colors = NavigationBarItemDefaults.colors(selectedIconColor = ArmorColors.Cyan, selectedTextColor = ArmorColors.Cyan, indicatorColor = Color0f3540, unselectedIconColor = ArmorColors.Muted),
                                )
                            }
                        }
                    },
                ) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 14.dp)) {
                        // The alarm window: while an alarm waits, a pulsing banner sits over every screen but the alarms themselves; the app stays usable under it.
                        if (section != Section.Alarms) AlarmBannerPolicy.from(state.alarms, closedBanner)?.let { banner ->
                            AlarmBanner(banner, canConfirm = state.can(CapabilityAction.ACKNOWLEDGE), onOpen = { val target = AlarmRoute.of(banner.alarm); section = Section.values().firstOrNull { it.name == target.screen } ?: Section.Alarms; moreTab = target.more }, onConfirm = { viewModel.acknowledge(currentOrigin, it) }, onClose = { closedBanner = it })
                        }
                        when (section) {
                            Section.Status -> StatusScreen(
                                armed = state.snapshot.mode == "armed", known = state.snapshot.mode != "unknown", armingMode = state.snapshot.armingMode.takeIf { state.armingModes?.enabled == true }, panelSync = state.snapshot.panelSync.takeIf { state.armingModes?.enabled == true }, updated = if (state.lastReadAt > 0) java.time.Instant.ofEpochMilli(state.lastReadAt).toString() else "", nodes = state.snapshot.nodes, cameras = state.cameras.size,
                                camerasDown = state.cameraHealth.count { it.value == "offline" }, pendingAlarms = AlarmBannerPolicy.waiting(state.alarms).size, batteryMark = BatteryMark.of(state.alarms), devices = state.devices,
                                onMode = { if (!viewModel.viewerRefused(if (state.snapshot.mode == "armed") CapabilityAction.DISARM else CapabilityAction.ARM)) { if (state.armingModes?.enabled == true) armingPicker = true else confirmMode = if (state.snapshot.mode == "armed") "disarmed" else "armed" } }, onAlarms = { section = Section.Alarms },
                                onDevices = { section = Section.Devices }, onCameras = { section = Section.Cameras }, onRadar = { section = Section.Radar },
                                onRefresh = { viewModel.refresh(currentOrigin) }, enabled = validOrigin && !state.loading,
                                solar = state.solar, onSolar = { section = Section.More; moreTab = MoreTab.Solar },
                                electrical = state.electrical, onElectrical = { section = Section.More; moreTab = MoreTab.Electrical },
                                network = state.network, onNetwork = { section = Section.More; moreTab = MoreTab.Network },
                                alarmPanels = state.alarmPanels, onAlarmPanels = { section = Section.More; moreTab = MoreTab.AlarmPanels },
                                services = state.services, onServices = { section = Section.More; moreTab = MoreTab.Services },
                                recording = state.media.activeCameraIds.size, onRecordings = { section = Section.More; moreTab = MoreTab.Evidence; viewModel.loadMedia(currentOrigin) },
                                security = securityState, onSecurity = { section = Section.More; moreTab = MoreTab.Security; viewModel.loadSecurity(currentOrigin) },
                                nodeHealth = state.nodeHealth, onNodeHealth = { section = Section.More; moreTab = MoreTab.NodeHealth; viewModel.reloadNodeHealth(currentOrigin) },
                            )
                            Section.Radar -> RadarScreen(state.site, state.siteLoaded, state.snapshot.nodes, onReload = { reloadSite++ })
                            Section.Alarms -> AlarmsScreen(
                                state.alarms, state.closedAlarms, state.devices, state.cameras.associate { it.id to it.name },
                                onAcknowledge = { viewModel.acknowledge(currentOrigin, it) }, onAcknowledgeAll = { viewModel.acknowledgeAll(currentOrigin) }, enabled = validOrigin && !state.loading && state.can(CapabilityAction.ACKNOWLEDGE),
                                solarNames = state.solar?.let { s -> s.devices.associate { "${it.nodeId}/${it.device}" to it.name } + s.waiting.associate { "${it.nodeId}/${it.device}" to it.name } }.orEmpty(),
                                onFalseAlarm = if (validOrigin && !state.loading && state.can(CapabilityAction.OPERATE)) { alarm: Alarm -> viewModel.toggleFalseAlarm(currentOrigin, alarm) } else null,
                            )
                            Section.Devices -> DevicesScreen(state.devices, onCommand = { device, command -> if (es.electrohobby3d.armor.model.DeviceText.confirmQuestion(device, command) == null) viewModel.command(currentOrigin, device, command) else confirmCommand = device to command }, enabled = validOrigin && !state.loading && !state.readOnly)
                            Section.Cameras -> CamerasScreen(
                                state.cameras, grid, onGrid = { grid = it }, origin = currentOrigin, viewModel = viewModel, authenticated = state.authenticated,
                                recordingIds = state.media.activeCameraIds, health = state.cameraHealth, onExpand = { expanded = it }, readOnly = !state.can(CapabilityAction.CAMERA_CONTROL), away = ServerEndpoint.parse(origin)?.let { addresses.isAway(it) } == true,
                            )
                            Section.More -> when (moreTab) {
                                null -> MoreMenu(
                                    onOpen = { tab -> moreTab = tab; if (tab == MoreTab.Evidence) viewModel.loadMedia(currentOrigin); if (tab == MoreTab.Voice) viewModel.checkVoice(currentOrigin); if (tab == MoreTab.Security) viewModel.loadSecurity(currentOrigin) },
                                    onNodeSetup = { nodeSetup = true }, onAbout = { about = true }, onLogout = { confirmLogout = true },
                                    updateAvailable = updateState is AppUpdateState.Available, isAdmin = state.isAdmin, canReports = state.can(CapabilityAction.OPERATE), canService = state.can(CapabilityAction.OPERATE),
                                )
                                MoreTab.Security -> SubScreen(Icons.Filled.Lock, tr("Seguridad"), onBack = { moreTab = null }, actions = {
                                    IconButton(onClick = { viewModel.loadSecurity(currentOrigin) }) { Icon(Icons.Filled.Refresh, contentDescription = tr("Actualizar"), tint = ArmorColors.Cyan) }
                                }) {
                                    SecurityScreen(
                                        securityState, lock = LockCardActions(
                                            status = lockStatus,
                                            onSensitive = { on -> changeLock(on, lockPolicy.sensitiveRequired()) { lockSettings.setSensitive(on) } },
                                            onOpen = { on -> changeLock(on, lockPolicy.openRequired()) { lockSettings.openApp = on } },
                                            onGrace = { seconds -> lockSettings.graceSeconds = seconds; lockStatus = lockPolicy.status() },
                                            keyBound = keyBound,
                                            onKeyBound = { on -> changeLock(on, true) { KeyBoxes.rebind(context, on); keyBound = on } },
                                            trusted = trustedOn, trustedOffered = state.trustedDevices,
                                            blockObscured = blockObscured,
                                            onBlockObscured = { on -> changeLock(on, true) { lockSettings.blockObscured = on; blockObscured = on; (context as? ArmorActivity)?.filterObscuredTouches(on) } },
                                            onTrusted = { on -> trustedSettings.enabled = on; trustedOn = on; if (on) viewModel.trustThisPhone(currentOrigin) else viewModel.untrustThisPhone(currentOrigin) },
                                        ), onStart = { viewModel.startSecondFactor(currentOrigin, it) }, onEnable = { viewModel.enableSecondFactor(currentOrigin, it) }, onDisable = { viewModel.disableSecondFactor(currentOrigin, it) },
                                        onEndSession = { viewModel.endSession(currentOrigin, it) }, onEndOthers = { viewModel.endOtherSessions(currentOrigin) }, onCheck = { viewModel.checkRemote(currentOrigin) },
                                        remoteActions = RemoteSetupActions(
                                            onVpnSetup = { endpoint, port, lan, route -> viewModel.setupVpn(currentOrigin, endpoint, port, lan, route) },
                                            onAddPeer = { name, full -> viewModel.addVpnDevice(currentOrigin, name, full) },
                                            onShowPeer = { viewModel.showVpnDevice(currentOrigin, it.name) },
                                            onRemovePeer = { viewModel.removeVpnDevice(currentOrigin, it.name) },
                                            onDdnsSetup = { provider, domain, token, zone, record, url -> viewModel.setupDdns(currentOrigin, provider, domain, token, zone, record, url) },
                                            onDdnsUpdate = { viewModel.updateDdns(currentOrigin) },
                                            onDdnsStop = { viewModel.stopDdns(currentOrigin) },
                                            onCloseConfig = { viewModel.closeVpnConfig() },
                                        ),
                                    )
                                }
                                MoreTab.Solar -> SubScreen(Icons.Filled.WbSunny, tr("Solar"), onBack = { moreTab = null }, actions = {
                                    IconButton(onClick = { viewModel.reloadSolar(currentOrigin) }) { Icon(Icons.Filled.Refresh, contentDescription = tr("Actualizar"), tint = ArmorColors.Cyan) }
                                }) { SolarScreen(state.solar, state.network, onScanNetwork = { viewModel.scanNetworkNow(currentOrigin) }, scanning = state.loading, history = { viewModel.solarHistory(currentOrigin, it) }, refused = state.refusedBatteries, extras = state.solarExtras, energy = EnergyLoaders({ viewModel.energySubjects(currentOrigin) }, { viewModel.energyHistory(currentOrigin, it) }, { viewModel.energyTopology(currentOrigin) }), topology = TopologyLoaders({ viewModel.energyTopology(currentOrigin) }, { viewModel.energyCheck(currentOrigin) })) }
                                MoreTab.Batteries -> SubScreen(Icons.Filled.BatteryChargingFull, tr("Mantenimiento de baterías"), onBack = { moreTab = null }, actions = {
                                    IconButton(onClick = { viewModel.loadBattery(currentOrigin) }) { Icon(Icons.Filled.Refresh, contentDescription = tr("Actualizar"), tint = ArmorColors.Cyan) }
                                }) {
                                    BatteryScreen(
                                        batteryState, es.electrohobby3d.armor.model.BatteryParser.nodes(state.solar), state.isAdmin,
                                        onArm = { node, port, op, output, onOff, serial -> viewModel.armBattery(currentOrigin, node, port, op, output, onOff, serial) },
                                        onExecute = { serial -> viewModel.executeBattery(currentOrigin, serial) }, onCancel = { viewModel.cancelBattery(currentOrigin) },
                                        onNew = { viewModel.newBatteryOperation() }, onOpen = { viewModel.openBattery(it) },
                                    )
                                }
                                MoreTab.BatteryService -> SubScreen(Icons.Filled.Build, tr("Modo mantenimiento de baterías"), onBack = { moreTab = null }, actions = {
                                    IconButton(onClick = { viewModel.loadService(currentOrigin) }) { Icon(Icons.Filled.Refresh, contentDescription = tr("Actualizar"), tint = ArmorColors.Cyan) }
                                }) {
                                    BatteryServiceScreen(
                                        serviceState, es.electrohobby3d.armor.model.ServiceRules.groups(state.solar), state.isAdmin, state.can(CapabilityAction.OPERATE),
                                        onScan = { onText ->
                                            // the camera of the phone reads the sticker (the code scanner of Google: no camera permission of its own); what is read goes to the screen as text
                                            val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
                                            GmsBarcodeScanning.getClient(context, options).startScan()
                                                .addOnSuccessListener { barcode -> barcode.rawValue?.let(onText) }
                                                .addOnCanceledListener { }
                                                .addOnFailureListener { viewModel.serviceMessage(tr("No se pudo abrir el lector de códigos en este teléfono.")) }
                                        },
                                        onOrder = { body -> viewModel.giveServiceOrder(currentOrigin, body) },
                                    )
                                }
                                MoreTab.NodeControl -> SubScreen(Icons.Filled.SettingsPower, tr("Control de nodos"), onBack = { moreTab = null }, actions = {
                                    IconButton(onClick = { viewModel.reloadNodeHealth(currentOrigin) }) { Icon(Icons.Filled.Refresh, contentDescription = tr("Actualizar"), tint = ArmorColors.Cyan) }
                                }) {
                                    NodeControlScreen(
                                        controlState, state.nodeHealth?.nodes.orEmpty(), state.isAdmin,
                                        onOrderNode = { node, operation, confirm, seconds -> viewModel.orderNode(currentOrigin, node, operation, confirm, seconds) },
                                        onOrderAll = { operation, mode, confirm, seconds -> viewModel.orderAllNodes(currentOrigin, operation, mode, confirm, seconds) },
                                        onClose = { viewModel.closeControl() }, onOpen = { viewModel.openControl(it) },
                                    )
                                }
                                MoreTab.MachineUpdate -> SubScreen(Icons.Filled.Update, tr("Actualizar el equipo"), onBack = { moreTab = null }, actions = {
                                    IconButton(onClick = { viewModel.loadMachineUpdate(currentOrigin) }) { Icon(Icons.Filled.Refresh, contentDescription = tr("Actualizar"), tint = ArmorColors.Cyan) }
                                }) {
                                    MachineUpdateScreen(
                                        machineState, state.isAdmin,
                                        onCheck = { project -> viewModel.previewMachineUpdate(currentOrigin, project) },
                                        onApply = { project, plan, confirm, code -> viewModel.applyMachineUpdate(currentOrigin, project, plan, confirm, code) },
                                        onClose = { viewModel.closeMachineUpdate() },
                                    )
                                }
                                MoreTab.Electrical -> SubScreen(Icons.Filled.ElectricBolt, tr("Eléctrica"), onBack = { moreTab = null }, actions = {
                                    IconButton(onClick = { viewModel.reloadElectrical(currentOrigin) }) { Icon(Icons.Filled.Refresh, contentDescription = tr("Actualizar"), tint = ArmorColors.Cyan) }
                                }) { ElectricalScreen(state.electrical, state.network, onScanNetwork = { viewModel.scanNetworkNow(currentOrigin) }, scanning = state.loading) }
                                MoreTab.AlarmPanels -> SubScreen(Icons.Filled.Shield, tr("Centrales de alarma"), onBack = { moreTab = null }, actions = {
                                    IconButton(onClick = { viewModel.reloadAlarmPanels(currentOrigin) }) { Icon(Icons.Filled.Refresh, contentDescription = tr("Actualizar"), tint = ArmorColors.Cyan) }
                                }) {
                                    AlarmPanelsScreen(
                                        state.alarmPanels, state.alarmCommands, canCommand = state.authenticated && state.isAdmin, network = state.network, onScanNetwork = { viewModel.scanNetworkNow(currentOrigin) }, scanning = state.loading,
                                        onArm = { panel, mode, force -> viewModel.alarmCommand(currentOrigin, panel.nodeId, mode, force) }, profiles = state.armProfiles, onArmProfile = { panel, mode, force -> viewModel.alarmCommand(currentOrigin, panel.nodeId, mode.base, force, profile = mode.id) }, onDisarm = { panel, pin -> viewModel.alarmCommand(currentOrigin, panel.nodeId, null, pin = pin) }, onSilence = { panel, pin -> viewModel.silenceAlarm(currentOrigin, panel.nodeId, pin) },
                                    )
                                }
                                MoreTab.Network -> SubScreen(Icons.Filled.Router, tr("Red"), onBack = { moreTab = null }, actions = {
                                    IconButton(onClick = { viewModel.reloadNetwork(currentOrigin) }) { Icon(Icons.Filled.Refresh, contentDescription = tr("Actualizar"), tint = ArmorColors.Cyan) }
                                }) { NetworkScreen(state.network) }
                                MoreTab.Services -> SubScreen(Icons.Filled.Dns, tr("Servicios"), onBack = { moreTab = null }, actions = {
                                    IconButton(onClick = { viewModel.reloadServices(currentOrigin) }) { Icon(Icons.Filled.Refresh, contentDescription = tr("Actualizar"), tint = ArmorColors.Cyan) }
                                }) { ServicesScreen(state.services, System.currentTimeMillis()) }
                                MoreTab.NodeHealth -> SubScreen(Icons.Filled.MonitorHeart, tr("Salud de los nodos"), onBack = { moreTab = null }, actions = {
                                    IconButton(onClick = { viewModel.reloadNodeHealth(currentOrigin) }) { Icon(Icons.Filled.Refresh, contentDescription = tr("Actualizar"), tint = ArmorColors.Cyan) }
                                }) { NodeHealthScreen(state.nodeHealth) }
                                MoreTab.Nodes -> SubScreen(Icons.Filled.Tune, if (nodePanel == null) tr("Configurar nodos") else nodePanel!!.removePrefix("http://").trimEnd('/'), onBack = { if (nodePanel != null) { nodePanel = null; panelFirst = null } else moreTab = null }) {
                                    val panel = nodePanel
                                    if (panel == null) NodesScreen(
                                        state.network, recentNodes,
                                        onOpen = { address ->
                                            recentNodes = (listOf(address) + recentNodes.filter { it != address }).take(5)
                                            preferences.edit().putString("recent_nodes", recentNodes.joinToString(",")).apply()
                                            panelFirst = null
                                            nodePanel = address
                                        },
                                        serverNodes = state.nodeHealth?.nodes?.map { it.nodeId }.orEmpty(),
                                        onOpenViaServer = { id -> viewModel.openServerPanel(currentOrigin, id) },
                                        onForget = { address ->
                                            recentNodes = recentNodes.filter { it != address }
                                            preferences.edit().putString("recent_nodes", recentNodes.joinToString(",")).apply()
                                        },
                                        onScan = { viewModel.scanNetworkNow(currentOrigin) }, scanning = state.loading,
                                        canForgetServerNode = state.authenticated && state.isAdmin, onForgetServerNode = { id -> viewModel.forgetNode(currentOrigin, id) },
                                    ) else NodePanelView(panel, onClose = { nodePanel = null; panelFirst = null }, sessionCookie = if (NodeServerPanel.isViaServer(panel, currentOrigin)) viewModel.sessionCookie(currentOrigin) else null, first = panelFirst)
                                }
                                MoreTab.Voice -> SubScreen(Icons.Filled.Mic, tr("Asistente"), onBack = { moreTab = null }) {
                                    VoiceScreen(
                                        voiceState, enabled = validOrigin && state.authenticated,
                                        onSend = { text, speak -> viewModel.sendVoice(currentOrigin, text, spoken = speak) },
                                        onConfirm = { pending, speak -> viewModel.sendVoice(currentOrigin, pending.text, confirm = pending, spoken = speak) },
                                        onClear = { viewModel.clearVoice() }, onCancel = { viewModel.cancelVoice() },
                                        spokenOn = SpokenTurnKit.settings(context).enabled, spoken = spokenState,
                                        onSpokenStart = { say -> viewModel.startSpokenTurn(currentOrigin, SpokenTurnKit.controller(context), say) },
                                        onSpokenStop = { viewModel.stopSpokenTurn() }, onSpokenRefused = { viewModel.spokenTurnRefused(SpokenTurnKit.controller(context)) },
                                        onChallengeGone = { viewModel.clearChallenge() },
                                    )
                                }
                                MoreTab.Weather -> SubScreen(Icons.Filled.Cloud, tr("Meteorología"), onBack = { moreTab = null }) {
                                    WeatherScreen(
                                        state.weather, onSearch = { viewModel.searchPlaces(it) },
                                        onPick = { place ->
                                            preferences.edit().putString("wx_name", place.name).putString("wx_region", place.region).putString("wx_country", place.country)
                                                .putString("wx_lat", place.latitude.toString()).putString("wx_lon", place.longitude.toString()).apply()
                                            viewModel.loadWeather(place)
                                        },
                                        onRefresh = { viewModel.reloadWeather() },
                                        onChangePlace = { preferences.edit().remove("wx_name").remove("wx_region").remove("wx_country").remove("wx_lat").remove("wx_lon").apply(); viewModel.clearWeatherPlace() },
                                    )
                                }
                                MoreTab.Evidence -> SubScreen(Icons.Filled.VideoLibrary, tr("Grabaciones"), onBack = { moreTab = null }, actions = {
                                    IconButton(onClick = { viewModel.loadMedia(currentOrigin) }) { Icon(Icons.Filled.Refresh, contentDescription = tr("Actualizar"), tint = ArmorColors.Cyan) }
                                }) { EvidenceScreen(state.media.items, state.cameras, currentOrigin, viewModel, state.authenticated, canDelete = !state.readOnly) }
                                MoreTab.Reports -> SubScreen(Icons.Filled.Assessment, tr("Informes"), onBack = { moreTab = null }) {
                                    ReportsScreen(reportsState, state.cameras.map { it.id to it.name }, onSummary = { date -> viewModel.loadSummary(currentOrigin, date, Tr.language.takeIf { it in es.electrohobby3d.armor.model.ReportsParser.LANGUAGES } ?: "en") }, onHeatmap = { camera -> viewModel.loadHeatmap(currentOrigin, camera) })
                                }
                                MoreTab.History -> SubScreen(Icons.Filled.History, tr("Historial"), onBack = { moreTab = null }) { HistoryWithConnections(state.events, state.connections, onMore = { viewModel.loadOlderEvents(currentOrigin) }, poll = { viewModel.pollConnections(currentOrigin) }) }
                                MoreTab.Settings -> SubScreen(Icons.Filled.Settings, tr("Ajustes"), onBack = { moreTab = null }) {
                                    SettingsScreen(
                                        origin, state.authenticated,
                                        onConnect = { typed -> ServerEndpoint.parse(typed)?.let { endpoint ->
                                            if (state.authenticated && endpoint.origin != currentOrigin) logout()
                                            // the address typed here replaces the one it belongs to: a private one is the address of the house, any other is the one for away
                                            val isHome = runCatching { ServerEndpoint.isPrivateLanHost(URI(endpoint.origin).host) }.getOrDefault(true)
                                            addresses = if (isHome) ServerAddresses(endpoint, addresses.away) else ServerAddresses(addresses.home, endpoint)
                                            addresses.save(addressStore)
                                            TrustPins.schemeMemory()?.forget(runCatching { URI(endpoint.origin).host }.getOrNull().orEmpty())
                                            origin = endpoint.origin; preferences.edit().putString("origin", endpoint.origin).apply(); viewModel.refresh(endpoint.origin) } },
                                        watching = watching, onWatching = { on -> watching = on; setWatching(context, preferences, on) { notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS) } },
                                        noticeLevels = noticeLevels, onLoadNoticeLevels = { viewModel.loadNoticeLevels(currentOrigin, context.applicationContext) }, onNoticeLevel = { level -> viewModel.setNoticeLevel(currentOrigin, context.applicationContext, level) },
                                    )
                                }
                                MoreTab.Updates -> SubScreen(Icons.Filled.SystemUpdate, tr("Actualizaciones"), onBack = { moreTab = null }) {
                                    UpdateScreen(
                                        updateState,
                                        onCheck = { updateViewModel.checkForUpdate() },
                                        onDownload = { update -> updateViewModel.downloadAndInstall(update) },
                                        onOpenInstallSettings = { updateViewModel.openInstallPermissionSettings() },
                                        checkOnStart = checkUpdatesOnStart,
                                        onCheckOnStart = { on -> checkUpdatesOnStart = on; preferences.edit().putBoolean("check_updates_on_start", on).apply() },
                                        fromServer = { ServerUpdateCard(serverUpdate, onInstall = { serverUpdates.downloadAndInstall() }, onOpenInstallSettings = { serverUpdates.openInstallPermissionSettings() }, onUpdateWatch = { serverUpdates.updateWatch() }) },
                                    )
                                }
                            }
                        }
                    }
                }
                if (armingPicker) state.armingModes?.takeIf { it.enabled }?.let { modes ->
                    ArmingModeDialog(
                        modes = modes, armed = state.snapshot.mode == "armed",
                        arm = { mode, pin, confirm -> viewModel.armInMode(currentOrigin, mode, pin, confirm) },
                        preflight = { viewModel.preflight(currentOrigin) },
                        onDisarm = { armingPicker = false; confirmMode = "disarmed" }, onDismiss = { armingPicker = false },
                    )
                }
                confirmMode?.let { mode ->
                    val arming = mode == "armed"
                    if (arming) {
                        val asked by produceState<Pair<Boolean, es.electrohobby3d.armor.model.Preflight?>>(false to null, mode) { value = true to viewModel.preflight(currentOrigin) }
                        val check = asked.second
                        val unchecked = asked.first && check == null
                        val blocked = check?.ready == false || unchecked
                        AlertDialog(
                            onDismissRequest = { confirmMode = null }, containerColor = ArmorColors.SurfaceRaised,
                            icon = { IconBadge(Icons.Filled.Shield, if (blocked) ArmorColors.Amber else ArmorColors.Ok, size = 56.dp) },
                            title = { Text(tr("¿Armar el sistema?")) },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(tr("Puertas, ventanas y movimiento harán sonar la alarma."))
                                    when {
                                        unchecked -> Text(tr("No se ha podido comprobar el perímetro: puede haber puertas abiertas o nodos sin responder."), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Amber)
                                        check == null -> Text(tr("Comprobando el perímetro…"), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
                                        check.issues.isEmpty() -> Text(tr("✓ Todo listo: los nodos responden y no hay zonas abiertas."), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Ok)
                                        else -> check.issues.forEach { issue ->
                                            Text((if (issue.blocks) "⛔ " else "⚠ ") + es.electrohobby3d.armor.model.PreflightText.describe(issue), style = MaterialTheme.typography.bodySmall, color = if (issue.blocks) ArmorColors.Amber else ArmorColors.Muted)
                                        }
                                    }
                                }
                            },
                            confirmButton = { Button(onClick = { viewModel.setMode(currentOrigin, mode); confirmMode = null }) { Text(if (blocked) tr("Armar igualmente") else tr("Armar")) } },
                            dismissButton = { TextButton(onClick = { confirmMode = null }) { Text(tr("Cancelar")) } },
                        )
                    } else {
                        PinAlertDialog(
                            title = tr("¿Desarmar el sistema?"),
                            text = tr("Puertas, ventanas y movimiento dejan de avisar. El humo, el gas, el agua y el pánico siguen avisando."),
                            confirmLabel = tr("Desarmar"), onConfirm = { pin -> viewModel.setMode(currentOrigin, mode, pin); confirmMode = null }, onDismiss = { confirmMode = null },
                        )
                    }
                }
                confirmCommand?.let { (device, command) ->
                    AlertDialog(
                        onDismissRequest = { confirmCommand = null }, containerColor = ArmorColors.SurfaceRaised,
                        icon = { IconBadge(Icons.Filled.Warning, ArmorColors.Amber, size = 56.dp) },
                        title = { Text(trf("¿Ordenar «%s»?", device.name)) },
                        text = { Text(es.electrohobby3d.armor.model.DeviceText.confirmQuestion(device, command).orEmpty()) },
                        confirmButton = { Button(onClick = { viewModel.command(currentOrigin, device, command, confirm = true); confirmCommand = null }) { Text(tr("Sí, ordenar")) } },
                        dismissButton = { TextButton(onClick = { confirmCommand = null }) { Text(tr("Cancelar")) } },
                    )
                }
                if (confirmLogout) AlertDialog(
                    onDismissRequest = { confirmLogout = false }, containerColor = ArmorColors.SurfaceRaised,
                    icon = { IconBadge(Icons.AutoMirrored.Filled.Logout, ArmorColors.Alert, size = 56.dp) },
                    title = { Text(tr("¿Cerrar sesión?")) },
                    text = { Text(tr("Dejarás de recibir avisos en este móvil hasta que vuelvas a entrar.")) },
                    confirmButton = { Button(onClick = ::logout, colors = ButtonDefaults.buttonColors(containerColor = ArmorColors.Alert)) { Text(tr("Cerrar sesión")) } },
                    dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text(tr("Cancelar")) } },
                )
                if (profile) ProfileDialog(
                    username = username, server = savedUri?.let { "${it.host}:${it.port}" } ?: origin, connected = state.authenticated, watching = watching,
                    onWatching = { on -> watching = on; setWatching(context, preferences, on) { notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS) } },
                    onLogout = { profile = false; confirmLogout = true }, onDismiss = { profile = false },
                    extra = { PresenceCard() },
                )
                expanded?.let { camera -> FullscreenCamera(camera, currentOrigin, viewModel, state.authenticated && state.can(CapabilityAction.CAMERA_CONTROL), state.media.activeCameraIds.contains(camera.id), onDismiss = { expanded = null }, away = ServerEndpoint.parse(origin)?.let { addresses.isAway(it) } == true) }
                // Startup checks only fetch release metadata from GitHub. The
                // actual APK transfer and Android's own installer are both
                // started explicitly by the operator, from this prompt or
                // from Más > Actualizaciones. Suppressed while that same
                // screen is already open, to avoid a dialog over itself.
                val availableUpdate = (updateState as? AppUpdateState.Available)?.update
                if (availableUpdate != null && moreTab != MoreTab.Updates) {
                    AlertDialog(
                        onDismissRequest = { updateViewModel.dismiss() }, containerColor = ArmorColors.SurfaceRaised,
                        icon = { IconBadge(Icons.Filled.SystemUpdate, ArmorColors.Cyan, size = 56.dp) },
                        title = { Text(tr("Nueva versión disponible")) },
                        text = { UpdateAvailableContent(availableUpdate, onDownload = { updateViewModel.downloadAndInstall(availableUpdate); section = Section.More; moreTab = MoreTab.Updates }) },
                        confirmButton = {},
                        dismissButton = { TextButton(onClick = { updateViewModel.dismiss() }) { Text(tr("Más tarde")) } },
                    )
                }
                // The same for the server of the house; one notice at a time.
                val newerOnServer = serverUpdate.phone
                if (newerOnServer != null && !serverUpdate.noticeClosed && availableUpdate == null && state.authenticated && moreTab != MoreTab.Updates) {
                    ServerUpdateNotice(newerOnServer.versionName, onInstall = { serverUpdates.downloadAndInstall(); section = Section.More; moreTab = MoreTab.Updates }, onLater = { serverUpdates.closeNotice() })
                }
            }
            if (securityState.elevationNeeded && state.authenticated) ElevationDialog(securityState.elevationOrder, securityState.elevationError, securityState.busy, onConfirm = { password, code -> viewModel.elevate(currentOrigin, password, code) }, onDismiss = { viewModel.dismissElevation() })
            if (about) AboutDialog(onDismiss = { about = false }, origin = currentOrigin, role = state.role)
        }
    }
}

private val Color0f3540 = androidx.compose.ui.graphics.Color(0xFF0F3540)

private fun setWatching(context: Context, preferences: android.content.SharedPreferences, on: Boolean, askPermission: () -> Unit) {
    preferences.edit().putBoolean("watch", on).apply()
    if (on) {
        if (android.os.Build.VERSION.SDK_INT >= 33 && !AlarmNotifier.canNotify(context)) askPermission()
        AlarmWatcherService.start(context)
    } else AlarmWatcherService.stop(context)
}

/** The mark and the name, the state of the system, and the three account icons: profile, about and sign out. */
@Composable
private fun TopBar(host: String, armed: Boolean, known: Boolean, connected: Boolean, silentSince: String?, where: String, onProfile: () -> Unit, onAbout: () -> Unit, onLogout: () -> Unit, onPanic: (() -> Unit)? = null) {
    Column(Modifier.background(ArmorColors.Background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ArmorLogo(Modifier.panicGesture(onPanic), size = 34.dp)   // the hidden gesture: only while the server offers it
            Text("A.R.M.O.R.", fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp, modifier = Modifier.weight(1f))
            val armedColor = if (silentSince != null || !known) ArmorColors.Muted else if (armed) ArmorColors.Ok else ArmorColors.Amber   // an old reading is not shown as the state of now
            Row(
                Modifier.background(armedColor.copy(alpha = 0.16f), androidx.compose.foundation.shape.RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(if (armed) Icons.Filled.Shield else Icons.Filled.LockOpen, null, tint = armedColor, modifier = Modifier.size(16.dp))
                Text(if (!known) tr("Sin datos") else if (silentSince != null) { if (armed) tr("Armado (dato antiguo)") else tr("Desarmado (dato antiguo)") } else if (armed) tr("Armado") else tr("Desarmado"), color = armedColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            StatusDot(if (!connected) ArmorColors.Alert else if (silentSince != null) ArmorColors.Amber else ArmorColors.Ok)
            Spacer(Modifier.width(8.dp))
            Text(if (connected && silentSince != null) trf("Sin respuesta desde las %s", silentSince) else if (connected) host.ifBlank { tr("Conectado") } + (if (where.isBlank()) "" else " · $where") else tr("Sin conexión"), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IconButton(onClick = onProfile) { Icon(Icons.Filled.Person, contentDescription = tr("Mi cuenta"), tint = ArmorColors.Cyan) }
            IconButton(onClick = onAbout) { Icon(Icons.Filled.Info, contentDescription = tr("Acerca de"), tint = ArmorColors.Cyan) }
            IconButton(onClick = onLogout) { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = tr("Cerrar sesión"), tint = ArmorColors.Alert) }
        }
        HorizontalDivider(color = ArmorColors.Outline)
    }
}
