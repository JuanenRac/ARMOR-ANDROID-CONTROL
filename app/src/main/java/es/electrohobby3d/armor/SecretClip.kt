// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/SecretClip.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - copying a secret (a private key) to the clipboard: marked as sensitive and cleared soon after.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle

object SecretClip {
    const val LIFETIME_MS = 60_000L
    /** The name Android 13 reads to hide the preview of what was copied; older systems ignore it. */
    const val SENSITIVE_EXTRA = "android.content.extra.IS_SENSITIVE"

    /** Whether the clipboard is still to be cleared: always when it cannot be read (the app is not in front), else only while it holds the secret. */
    fun stillOurs(current: CharSequence?, secret: String): Boolean = current == null || current.toString() == secret

    fun copy(context: Context, secret: String) {
        val app = context.applicationContext
        val clipboard = app.getSystemService(ClipboardManager::class.java) ?: return
        val clip = ClipData.newPlainText("A.R.M.O.R.", secret)
        clip.description.extras = PersistableBundle().apply { putBoolean(if (Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE else SENSITIVE_EXTRA, true) }
        clipboard.setPrimaryClip(clip)
        Handler(Looper.getMainLooper()).postDelayed({
            val current = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
            if (stillOurs(current, secret)) {
                if (Build.VERSION.SDK_INT >= 28) clipboard.clearPrimaryClip() else clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }, LIFETIME_MS)
    }
}
