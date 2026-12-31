// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/AlarmActionReceiver.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the action "Confirm" of a notice that knows its alarm: it acknowledges the alarm with the session the phone keeps, without opening the app.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Whether the "Confirm" action of an alarm notice asks for the phone to be unlocked first (Android 12 and later). On by default; the person can turn it off. */
object AlarmConfirmLock {
    private const val KEY = "alarm_confirm_needs_unlock"
    fun required(context: Context): Boolean = context.applicationContext.getSharedPreferences("armor-control", Context.MODE_PRIVATE).getBoolean(KEY, true)
    fun setRequired(context: Context, on: Boolean) { context.applicationContext.getSharedPreferences("armor-control", Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply() }

    /** The action needs the phone unlocked when the person asked for it and the system can enforce it (it can from Android 12). */
    fun enforced(required: Boolean, sdk: Int): Boolean = required && sdk >= 31

    /** A confirmation that comes from the watch is refused while the phone is locked and the person asked for the unlock (in every Android version: the phone itself checks the lock). */
    fun watchConfirmRefused(required: Boolean, phoneLocked: Boolean): Boolean = required && phoneLocked

    /** True while the phone is locked with a secure lock (PIN, pattern, password or biometrics); a phone with no lock is never locked. */
    fun phoneLocked(context: Context): Boolean = context.getSystemService(KeyguardManager::class.java)?.isDeviceLocked ?: false
}

class AlarmActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ACKNOWLEDGE) return
        val alarm = intent.getStringExtra(EXTRA_ALARM).orEmpty()
        val noticeId = intent.getIntExtra(EXTRA_NOTICE, 0)
        if (!validAlarmId(alarm)) return
        val app = context.applicationContext
        val pending = goAsync()
        Thread {
            try { if (acknowledge(app, alarm)) app.getSystemService(NotificationManager::class.java).cancel(noticeId) } catch (_: Exception) { /* the notice stays: the person can still open the app */ } finally { pending.finish() }
        }.start()
    }

    companion object {
        const val ACTION_ACKNOWLEDGE = "es.electrohobby3d.armor.ACKNOWLEDGE_ALARM"
        private const val EXTRA_ALARM = "alarm_id"
        private const val EXTRA_NOTICE = "notice_id"

        /** An id the server gave: letters, digits and dashes, short. Anything else is not acted on. */
        fun validAlarmId(id: String): Boolean = id.isNotEmpty() && id.length <= 64 && id.all { it.isLetterOrDigit() || it == '-' || it == '_' }

        fun acknowledgeIntent(context: Context, alarm: String, noticeId: Int): PendingIntent {
            val intent = Intent(context, AlarmActionReceiver::class.java).setAction(ACTION_ACKNOWLEDGE).putExtra(EXTRA_ALARM, alarm).putExtra(EXTRA_NOTICE, noticeId)
            return PendingIntent.getBroadcast(context, noticeId, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        /** Acknowledges the alarm with the session the phone keeps; false when there is no address, no session that can be read now, or the server refuses. */
        internal fun acknowledge(context: Context, alarm: String): Boolean {
            val preferences = context.getSharedPreferences("armor-control", Context.MODE_PRIVATE)
            val origin = preferences.getString("origin", "").orEmpty()
            if (ServerEndpoint.parse(origin) == null) return false
            TrustPins.install(PreferencesStore(preferences))
            val vault = KeyBoxes.sessionVault(context)
            if (!vault.has() || !KeyBoxes.sessionBox(context).usable()) return false
            val client = SharedFeed.api
            SharedFeed.keepCookies(context)
            val saved = vault.load(origin) ?: return false
            client.restoreSessionCookie(origin, saved.name, saved.value)
            client.acknowledgeAlarm(origin, alarm)
            return true
        }
    }
}
