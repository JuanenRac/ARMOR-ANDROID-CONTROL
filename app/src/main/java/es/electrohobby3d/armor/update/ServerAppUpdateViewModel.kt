// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/update/ServerAppUpdateViewModel.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the state of the updates that come from the server: asked when the app connects, downloaded and installed only when the person presses.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor.update

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import es.electrohobby3d.armor.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where the update of the watch stands. */
enum class WatchStep { NONE, AVAILABLE, SENDING, WAITING_ON_WATCH, FAILED }

data class ServerUpdateState(
    /** The newer phone app the server holds, or null. */
    val phone: ServerApp? = null,
    /** The person closed the notice: the card in Updates stays. */
    val noticeClosed: Boolean = false,
    /** The percent of the download that runs, or null. */
    val progress: Int? = null,
    val needsPermission: Boolean = false,
    val message: String? = null,
    val watch: ServerApp? = null,
    val watchStep: WatchStep = WatchStep.NONE,
    /** The version the watch said it has. */
    val watchInstalled: String = "",
)

class ServerAppUpdateViewModel(application: Application) : AndroidViewModel(application) {
    private val updater = ServerAppUpdater(application)
    private val installer = GitHubReleaseUpdater(application)   // the permission and the system installer are the same for any source
    private val mutableState = MutableStateFlow(ServerUpdateState())
    val state: StateFlow<ServerUpdateState> = mutableState.asStateFlow()
    private val busy = java.util.concurrent.atomic.AtomicBoolean(false)
    private var origin = ""
    private var watchNode = ""
    private var watchFile: java.io.File? = null   // downloaded and waiting for the watch to say "send"

    private val watchListener = MessageClient.OnMessageReceivedListener { event ->
        if (event.path == WatchUpdateProtocol.PATH_STATE) onWatchReply(event.sourceNodeId, String(event.data, Charsets.UTF_8))
    }

    init {
        runCatching { Wearable.getMessageClient(application).addListener(watchListener) }   // a phone without the Data Layer has no watch to update
    }

    override fun onCleared() {
        runCatching { Wearable.getMessageClient(getApplication<Application>()).removeListener(watchListener) }
    }

    /** Called when the app is connected to [server]: it only reads what the server holds. A server without this, or that cannot be reached, offers nothing. */
    fun check(server: String) {
        if (server != origin) { origin = server; mutableState.value = ServerUpdateState() }
        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) {
                runCatching {
                    val apps = updater.apps(server)
                    val signers = updater.installedSigners()
                    ServerAppParser.newerPhone(apps, updater.packageName, updater.installedVersionCode(), signers) to ServerAppParser.watch(apps, updater.packageName, signers)
                }.getOrNull()
            } ?: return@launch
            if (server != origin) return@launch
            val (phone, watch) = found
            mutableState.update { it.copy(phone = phone, watch = watch, noticeClosed = it.noticeClosed && it.phone == phone) }
            // The watch is offered its newer app whether or not its alerts are on: updating it is not one of them.
            if (watch != null) withContext(Dispatchers.IO) { updater.watches().forEach { updater.offer(it, watch) } }
        }
    }

    fun forget() {
        origin = ""
        mutableState.value = ServerUpdateState()
    }

    fun closeNotice() = mutableState.update { it.copy(noticeClosed = true) }

    /** The person pressed "download and install". */
    fun downloadAndInstall() {
        val release = mutableState.value.phone ?: return
        val server = origin
        if (!busy.compareAndSet(false, true)) return
        mutableState.update { it.copy(progress = 0, message = null, needsPermission = false, noticeClosed = true) }
        viewModelScope.launch {
            try {
                val apk = withContext(Dispatchers.IO) { runCatching { updater.download(server, release) { percent -> mutableState.update { it.copy(progress = percent) } } } }
                val file = apk.getOrNull()
                when {
                    apk.isFailure -> mutableState.update { it.copy(message = tr("No se pudo descargar la actualización del servidor.")) }
                    file == null -> mutableState.update { it.copy(message = tr("El archivo del servidor no pasó las comprobaciones: no se instala.")) }
                    installer.canRequestPackageInstalls() -> installer.launchSystemInstaller(file)
                    else -> mutableState.update { it.copy(needsPermission = true) }
                }
            } finally {
                busy.set(false)
                mutableState.update { it.copy(progress = null) }
            }
        }
    }

    fun openInstallPermissionSettings() = installer.openInstallPermissionSettings()

    /** Back from the permission screen: the file is checked again before the installer is opened. */
    fun resumeInstallAfterPermissionApproval() {
        val current = mutableState.value
        if (!current.needsPermission || !installer.canRequestPackageInstalls()) return
        val release = current.phone ?: return
        val apk = updater.downloaded(release)
        mutableState.update { it.copy(needsPermission = false, message = if (apk == null) tr("El archivo del servidor no pasó las comprobaciones: no se instala.") else null) }
        if (apk != null) installer.launchSystemInstaller(apk)
    }

    /** The person pressed "update the watch": the file is downloaded and offered again; it is sent when the watch answers that it wants it. */
    fun updateWatch() {
        val release = mutableState.value.watch ?: return
        val server = origin
        val node = watchNode
        if (node.isEmpty() || !busy.compareAndSet(false, true)) return
        mutableState.update { it.copy(watchStep = WatchStep.SENDING, message = null) }
        viewModelScope.launch {
            try {
                val offered = withContext(Dispatchers.IO) {
                    val apk = runCatching { updater.download(server, release) {} }.getOrNull() ?: return@withContext false
                    watchFile = apk
                    updater.offer(node, release)
                }
                if (!offered) { watchFile = null; mutableState.update { it.copy(watchStep = WatchStep.FAILED) } }
            } finally { busy.set(false) }
        }
    }

    private fun onWatchReply(node: String, raw: String) {
        val reply = WatchUpdateProtocol.parseReply(raw) ?: return
        val release = mutableState.value.watch ?: return
        if (reply.versionCode != release.versionCode) return
        when (reply.status) {
            WatchUpdateProtocol.SEND -> {
                val file = watchFile
                if (file != null && node == watchNode) {
                    watchFile = null
                    viewModelScope.launch {
                        val sent = withContext(Dispatchers.IO) { updater.sendFile(node, file) }
                        if (!sent) mutableState.update { it.copy(watchStep = WatchStep.FAILED) }
                    }
                } else if (mutableState.value.watchStep != WatchStep.SENDING) {
                    watchNode = node
                    mutableState.update { it.copy(watchStep = WatchStep.AVAILABLE, watchInstalled = reply.installedVersionName) }
                }
            }
            WatchUpdateProtocol.READY -> if (node == watchNode) mutableState.update { it.copy(watchStep = WatchStep.WAITING_ON_WATCH) }
            WatchUpdateProtocol.FAILED, WatchUpdateProtocol.REFUSED -> if (node == watchNode || watchNode.isEmpty()) mutableState.update { it.copy(watchStep = WatchStep.FAILED) }
            WatchUpdateProtocol.NOT_NEWER -> if (node == watchNode) mutableState.update { it.copy(watchStep = WatchStep.NONE) }
        }
    }
}
