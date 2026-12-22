// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/NoticeLockScreen.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - what a notice shows on the lock screen: the whole text (the default) or only that a new one arrived.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import android.app.Notification
import android.content.Context

object NoticeLockScreen {
    private const val KEY = "notice_hide_on_lock_screen"

    /** Whether the text and the picture of a notice are kept off the lock screen. Off by default: until the person turns it on, the setting of the phone alone decides. */
    fun hidden(context: Context): Boolean = context.applicationContext.getSharedPreferences("armor-control", Context.MODE_PRIVATE).getBoolean(KEY, false)
    fun setHidden(context: Context, on: Boolean) { context.applicationContext.getSharedPreferences("armor-control", Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply() }

    /** The visibility of the notice on the lock screen: private (the system shows the public version instead) when the person asked for it, otherwise left to the phone. */
    fun visibility(hidden: Boolean): Int = if (hidden) Notification.VISIBILITY_PRIVATE else Notification.VISIBILITY_PUBLIC

    /** Whether a public version, with no text of the alarm, is attached to the notice. */
    fun needsPublicVersion(hidden: Boolean): Boolean = hidden

    /** What the voice says of a notice: its title and text, or only the neutral words while the text is hidden (the voice is heard whether the phone is locked or not). */
    fun spoken(hidden: Boolean, title: String, text: String, neutral: String): String = if (hidden) neutral else "$title. $text"
}
