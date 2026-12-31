// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/BootReceiver.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the watch for alarms starts again when the phone does.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * After a restart of the phone the watch for alarms was dead until somebody opened the app, even though the person had switched it on. This starts it again, but only when it was
 * on and the app still holds a session for the server (without one it would only say, at once, that the session expired).
 */
class BootReceiver : BroadcastReceiver() {
    companion object {
        /** The phone started, or a new version of the app was installed (which ends the watch). */
        fun handles(action: String?): Boolean = action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (!handles(intent.action)) return
        val preferences = context.getSharedPreferences("armor-control", Context.MODE_PRIVATE)
        runCatching { PresenceGeofence.restore(context) }   // the circles around home are forgotten when the phone restarts
        if (!preferences.getBoolean("watch", false)) return
        val origin = preferences.getString("origin", "").orEmpty()
        if (ServerEndpoint.parse(origin) == null) return
        // With the key tied to the unlocking of the phone the session cannot be read yet (the phone has just started): the watch starts and waits for the unlocking.
        val vault = KeyBoxes.sessionVault(context)
        if (if (KeyBoxes.bound(context)) !vault.has() else vault.load(origin) == null) return
        runCatching { AlarmWatcherService.start(context) }
    }
}
