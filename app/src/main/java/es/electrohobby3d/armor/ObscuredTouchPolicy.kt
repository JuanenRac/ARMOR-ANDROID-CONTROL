// ARMOR-ANDROID-CONTROL - no button is pressed through another app that draws over this one (tapjacking).
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>. GPL-3.0-or-later.
//
// While the switch is on (it is by default) the system drops a touch that reaches a window covered by another one, the app drops the whole gesture when the window is only partly covered, and
// from Android 12 other apps' windows are not drawn over it at all. It can be switched off in the settings for an overlay that is harmless (a screen filter) and blocks the buttons.
package es.electrohobby3d.armor

import android.os.Build
import android.view.MotionEvent
import android.view.Window

object ObscuredTouchPolicy {
    const val ENABLED_BY_DEFAULT = true

    /** MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED (API 29); the value is the same where the flag is never set. */
    private const val FLAG_PARTIALLY_OBSCURED = 0x2

    /** True when a touch with these MotionEvent [flags] is dropped: the window is covered, wholly or in part, and the switch is on. */
    fun drops(flags: Int, enabled: Boolean): Boolean =
        enabled && (flags and (MotionEvent.FLAG_WINDOW_IS_OBSCURED or FLAG_PARTIALLY_OBSCURED)) != 0

    /** Sets the system's own filters of [window] to the state of the switch. */
    fun apply(window: Window, enabled: Boolean) {
        window.decorView.filterTouchesWhenObscured = enabled
        if (Build.VERSION.SDK_INT >= 31) window.setHideOverlayWindows(enabled)
    }
}

/** Decides gesture by gesture: a gesture that began under a cover is dropped to its end, so that lifting the cover in the middle does not complete the press. */
class ObscuredGesture {
    private var dropping = false

    /** True when this event must not reach the screen. */
    fun drop(action: Int, flags: Int, enabled: Boolean): Boolean {
        if (action == MotionEvent.ACTION_DOWN) dropping = false
        if (ObscuredTouchPolicy.drops(flags, enabled)) dropping = true
        return enabled && dropping
    }
}
