// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/AlarmWatcherService.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - optional background watch for alarms.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import es.electrohobby3d.armor.network.ArmorApiException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlin.random.Random
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Polls the server for events while the operator's session is valid and turns the ones that
 * matter into notifications. It never stores the password: when the session expires (or Android
 * ends a data-sync service after its time limit) it says so in a notification and stops, and the
 * operator signs in again from the app.
 */
class AlarmWatcherService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Tr.init(this)
        val savedOrigin = getSharedPreferences("armor-control", Context.MODE_PRIVATE).getString("origin", "").orEmpty()
        val notification = AlarmNotifier.watchNotification(this, trf("Comprobando eventos cada %s s", WatchPace.nextIntervalMs(this, savedOrigin) / 1000))
        // From Android 14 the watch is a "special use" service, which Android 15 does not stop after six hours as it does a data-sync one.
        when {
            Build.VERSION.SDK_INT >= 34 -> startForeground(AlarmNotifier.WATCH_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            Build.VERSION.SDK_INT >= 29 -> startForeground(AlarmNotifier.WATCH_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else -> startForeground(AlarmNotifier.WATCH_ID, notification)
        }
        if (job?.isActive != true) job = scope.launch { watch() }
        // If Android ends the process to get memory back, the watch comes back by itself (the session is read again from the vault).
        return START_STICKY
    }

    private suspend fun watch() {
        // The address is chosen again on every pass, also with the screen closed: the one for the place the phone is in, and the other one while nothing answers.
        val preferences = getSharedPreferences("armor-control", Context.MODE_PRIVATE)
        fun savedOrigin() = preferences.getString("origin", "").orEmpty()
        var origin = savedOrigin()
        if (ServerEndpoint.parse(origin) == null) { stopWith(tr("Configura el servidor en la app.")); return }
        TrustPins.install(PreferencesStore(getSharedPreferences("armor-control", Context.MODE_PRIVATE)))
        val client = SharedFeed.api
        SharedFeed.keepCookies(this)
        val trusted = TrustedPhone(client, KeystoreSigner(), TrustedPhoneSettings(PreferencesStore(preferences))) { Build.MODEL.orEmpty() }
        // The phone may have closed the app's process: the watcher carries the session kept by the app.
        val vault = KeyBoxes.sessionVault(this)
        // With the key tied to the unlocking of the phone, the session can be read only after the person has unlocked it: until then the watch waits (and says so by hearing nothing).
        while (scope.isActive && vault.has() && !KeyBoxes.sessionBox(this).usable()) delay(WAIT_FOR_UNLOCK_MS)
        vault.load(origin)?.let { client.restoreSessionCookie(origin, it.name, it.value) }
        var failures = 0
        var firstFailureAt = 0L
        var answered = origin   // the last address that answered: only its refusal means the session is over
        val network = NetworkWatcher(this).also { it.start() }
        try {
        while (scope.isActive) {
            try {
                val addresses = ServerAddresses.load(PreferencesStore(preferences))
                val wifi = HomeWifi.current(this)
                val ownWifi = HomeWifi.load(PreferencesStore(preferences))
                val next = WatchRoute.next(addresses, HomeWifi.place(network.place.value, wifi, ownWifi), savedOrigin(), failures)
                if (ServerEndpoint.parse(next) != null && next != origin) {
                    // The session is the server's, not the address's: the one kept for the new address, else the one in use is carried over.
                    // It goes to the address of home only on a Wi-Fi the person marked: without a session for the new address, the old one stays.
                    val move = HomeWifi.move(next, addresses, wifi, ownWifi)
                    val session = if (move == HomeWifi.Move.Refuse) null
                        else vault.load(next)?.let { it.name to it.value } ?: client.sessionCookie(next) ?: if (move == HomeWifi.Move.Carry) client.sessionCookie(origin) else null
                    if (session != null) {
                        client.restoreSessionCookie(next, session.first, session.second)
                        origin = next
                    }
                }
                val asked = !SharedFeed.appIsReading()   // while the screen reads, it also moves the address itself
                AlarmNotifier.poll(this, client, origin)
                WatchRelay.refreshSolar(this, client, origin)   // the very short solar view of a watch, every few minutes and only while its option is on
                WatchRelay.followAlarms(this, client, origin)   // an alarm confirmed elsewhere leaves the watch
                WatchRelay.refreshService(this, client, origin)   // the events of the battery service mode, only while the option of the watch is on
                failures = 0
                firstFailureAt = 0L
                if (asked) {
                    answered = origin
                    if (origin != savedOrigin()) {   // kept for the buttons of the notices and for the app
                        preferences.edit().putString("origin", origin).apply()
                        client.sessionCookie(origin)?.let { vault.save(origin, it.first, it.second) }
                    }
                }
            } catch (error: ArmorApiException) {
                if (error.code == 401 && origin == answered && !runCatching { trusted.renew(origin) }.getOrDefault(false)) { stopWith(tr("La sesión ha caducado: abre la app e inicia sesión.")); return }
                failures += 1
                if (failures == 1) firstFailureAt = System.currentTimeMillis()
            } catch (error: Exception) {
                failures += 1
                if (failures == 1) firstFailureAt = System.currentTimeMillis()
            }
            // A server that stays unreachable is itself worth knowing about, once.
            if (failures == UNREACHABLE_AFTER) AlarmNotifier.post(this, AlarmNotice(System.currentTimeMillis() % 1_000_000, tr("Servidor sin respuesta"), trf("ARMOR-SERVER no responde desde hace %s s", (System.currentTimeMillis() - firstFailureAt) / 1000)))
            delay(nextDelayMs(failures, origin))
        }
        } finally { network.stop() }
    }

    /**
     * The normal interval while all goes well: a slow one (the person's choice) while the push messages work, the fast one when they do not (see [WatchPace]). After failures it doubles
     * (up to a minute) with a little jitter, so a server that is down is not hammered.
     */
    private fun nextDelayMs(failures: Int, origin: String): Long {
        if (failures == 0) return WatchPace.nextIntervalMs(this, origin)
        val backoff = (WatchPace.FAST_MS shl failures.coerceAtMost(3)).coerceAtMost(MAX_BACKOFF_MS)
        return backoff + Random.nextLong(0, 1_000)
    }

    private fun stopWith(reason: String) {
        AlarmNotifier.post(this, AlarmNotice(System.currentTimeMillis() % 1_000_000, tr("Vigilancia detenida"), reason))
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Android 15 ends a data-sync foreground service after a few hours; tell the operator instead of dying silently. */
    override fun onTimeout(startId: Int, fgsType: Int) { stopWith(tr("Android detuvo la vigilancia en segundo plano; vuelve a activarla en la app.")) }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object {
        private const val WAIT_FOR_UNLOCK_MS = 15_000L
        private const val MAX_BACKOFF_MS = 60_000L
        private const val UNREACHABLE_AFTER = 6

        fun start(context: Context) {
            AlarmNotifier.ensureChannels(context)
            context.startForegroundService(Intent(context, AlarmWatcherService::class.java))
        }
        fun stop(context: Context) { context.stopService(Intent(context, AlarmWatcherService::class.java)) }
    }
}
