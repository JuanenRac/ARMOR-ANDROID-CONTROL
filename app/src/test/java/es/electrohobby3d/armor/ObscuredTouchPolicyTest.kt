// ARMOR-ANDROID-CONTROL - a touch given through another app's window does not press anything.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>. GPL-3.0-or-later.
package es.electrohobby3d.armor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ObscuredTouchPolicyTest {
    private val down = 0   // MotionEvent.ACTION_DOWN
    private val up = 1     // MotionEvent.ACTION_UP
    private val covered = 0x1
    private val partly = 0x2

    @Test fun `a covered or partly covered window drops the touch, while the switch is on`() {
        assertTrue(ObscuredTouchPolicy.ENABLED_BY_DEFAULT)
        assertTrue(ObscuredTouchPolicy.drops(covered, true))
        assertTrue(ObscuredTouchPolicy.drops(partly, true))
        assertFalse(ObscuredTouchPolicy.drops(0, true))
        assertFalse(ObscuredTouchPolicy.drops(covered or partly, false))
    }

    @Test fun `a gesture that began under a cover is dropped to its end, and the next one is clean`() {
        val gesture = ObscuredGesture()
        assertTrue(gesture.drop(down, partly, true))
        assertTrue(gesture.drop(up, 0, true))        // the cover went away before the finger was lifted
        assertFalse(gesture.drop(down, 0, true))
        assertFalse(gesture.drop(up, 0, true))
    }

    @Test fun `a cover that appears in the middle drops the rest`() {
        val gesture = ObscuredGesture()
        assertFalse(gesture.drop(down, 0, true))
        assertTrue(gesture.drop(up, covered, true))
    }

    @Test fun `switched off nothing is dropped`() {
        val gesture = ObscuredGesture()
        assertFalse(gesture.drop(down, covered, false))
        assertFalse(gesture.drop(up, partly, false))
    }

    @Test fun `the activity applies it and the manifest asks for the permission of Android 12`() {
        val activity = File("src/main/java/es/electrohobby3d/armor/ArmorActivity.kt").readText(Charsets.UTF_8)
        assertTrue(activity.contains("ObscuredTouchPolicy.apply(window") && activity.contains("override fun dispatchTouchEvent"))
        assertTrue(File("src/main/AndroidManifest.xml").readText(Charsets.UTF_8).contains("android.permission.HIDE_OVERLAY_WINDOWS"))
    }
}
