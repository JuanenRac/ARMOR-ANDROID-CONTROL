// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/AlarmConfirmLockTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the "Confirm" action of an alarm notice asks for the phone to be unlocked, from Android 12.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmConfirmLockTest {
    @Test fun `the unlock is enforced from Android 12 when the person wants it`() {
        assertTrue(AlarmConfirmLock.enforced(required = true, sdk = 31))
        assertTrue(AlarmConfirmLock.enforced(required = true, sdk = 35))
    }

    @Test fun `it is not enforced when the person turned it off or the system cannot`() {
        assertFalse(AlarmConfirmLock.enforced(required = false, sdk = 35))
        assertFalse(AlarmConfirmLock.enforced(required = true, sdk = 30))
    }

    @Test fun `a confirmation from the watch is refused only while the phone is locked and the unlock is wanted`() {
        assertTrue(AlarmConfirmLock.watchConfirmRefused(required = true, phoneLocked = true))
        assertFalse(AlarmConfirmLock.watchConfirmRefused(required = true, phoneLocked = false))
        assertFalse(AlarmConfirmLock.watchConfirmRefused(required = false, phoneLocked = true))
        assertFalse(AlarmConfirmLock.watchConfirmRefused(required = false, phoneLocked = false))
    }

    @Test fun `the watch service asks the lock before it acknowledges and before Android 12 no window is hidden`() {
        val service = java.io.File("src/main/java/es/electrohobby3d/armor/WatchDataLayer.kt").readText(Charsets.UTF_8)
        assertTrue(service.indexOf("watchConfirmRefused") in 0 until service.indexOf("AlarmActionReceiver.acknowledge"))
        val policy = java.io.File("src/main/java/es/electrohobby3d/armor/ObscuredTouchPolicy.kt").readText(Charsets.UTF_8)
        assertTrue(policy.contains("if (Build.VERSION.SDK_INT >= 31) window.setHideOverlayWindows(enabled)"))
    }
}
