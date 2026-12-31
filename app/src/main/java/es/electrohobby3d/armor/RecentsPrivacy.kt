// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/RecentsPrivacy.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - what the system shows of the app in the list of recent apps.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import android.app.Activity
import android.os.Build
import android.view.WindowManager

/** Cameras, the state of the alarm and the VPN configuration must not stay in the miniature of a locked app. */
object RecentsPrivacy {
    /** Hidden while opening the app asks for the lock of the phone, and always while the key of the second factor or the recovery codes are on screen. */
    fun hidden(openRequired: Boolean, secretShown: Boolean = false): Boolean = openRequired || secretShown

    /** Android 13 can hide the miniature alone; before it, the only way also refuses screenshots of the app. */
    fun apply(activity: Activity, hidden: Boolean) {
        if (Build.VERSION.SDK_INT >= 33) activity.setRecentsScreenshotEnabled(!hidden)
        else if (hidden) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}
