// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/NoticeLockScreenTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - a notice can keep its text off the lock screen.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import android.app.Notification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticeLockScreenTest {
    @Test fun `the text is hidden on the lock screen only when the person asked`() {
        assertEquals(Notification.VISIBILITY_PRIVATE, NoticeLockScreen.visibility(hidden = true))
        assertEquals(Notification.VISIBILITY_PUBLIC, NoticeLockScreen.visibility(hidden = false))
    }

    @Test fun `a public version with no text is attached only when hiding`() {
        assertTrue(NoticeLockScreen.needsPublicVersion(true))
        assertFalse(NoticeLockScreen.needsPublicVersion(false))
        assertEquals("New notice", NoticeLockScreen.spoken(true, "Smoke", "Kitchen", "New notice"))
        assertEquals("Smoke. Kitchen", NoticeLockScreen.spoken(false, "Smoke", "Kitchen", "New notice"))
    }
}
