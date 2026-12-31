// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/WatchRouteTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the watch with the screen closed: the address it asks, what never stops it and the local network permission.
package es.electrohobby3d.armor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WatchRouteTest {
    private val home = ServerEndpoint.parse("http://192.168.1.10:8080")!!
    private val away = ServerEndpoint.parse("https://house.example.org")!!
    private val both = ServerAddresses(home, away)

    @Test fun `leaving the house moves the watch to the address for outside`() {
        assertEquals(away.origin, WatchRoute.next(both, NetworkPlace.Away, home.origin, 0))
        assertEquals(home.origin, WatchRoute.next(both, NetworkPlace.Home, away.origin, 0))
    }

    @Test fun `a silent address takes turns with the other one`() {
        val asked = (0..5).map { WatchRoute.next(both, NetworkPlace.Home, home.origin, it) }
        assertEquals(listOf(home.origin, home.origin, away.origin, away.origin, home.origin, home.origin), asked)
    }

    @Test fun `an unknown place or a single address changes nothing`() {
        assertEquals(away.origin, WatchRoute.next(both, NetworkPlace.Unknown, away.origin, 0))
        assertEquals(home.origin, WatchRoute.next(ServerAddresses(home, null), NetworkPlace.Away, home.origin, 7))
        assertEquals("http://10.0.0.9:8080", WatchRoute.next(both, NetworkPlace.Away, "http://10.0.0.9:8080", 0))
    }

    @Test fun `the screen stops the watch only when the person signs out or turns it off`() {
        val screen = File("src/main/java/es/electrohobby3d/armor/ArmorActivity.kt").readText(Charsets.UTF_8)
        assertEquals("sign out and the switch are the only two places", 2, screen.split("AlarmWatcherService.stop(context)").size - 1)
        assertFalse(screen.contains("else if (!state.authenticated) AlarmWatcherService.stop"))
    }

    @Test fun `the local network permission is asked from Android 17 for a private address only`() {
        assertFalse(LocalNetwork.needed(36, home.origin))
        assertTrue(LocalNetwork.needed(37, home.origin))
        assertFalse(LocalNetwork.needed(37, away.origin))
        assertTrue(File("src/main/AndroidManifest.xml").readText(Charsets.UTF_8).contains(LocalNetwork.PERMISSION))
    }
}
