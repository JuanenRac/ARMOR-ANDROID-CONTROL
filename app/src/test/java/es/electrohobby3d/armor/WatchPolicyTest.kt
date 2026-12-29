// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/WatchPolicyTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
package es.electrohobby3d.armor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchPolicyTest {
    private val home = ServerEndpoint.parse("http://192.168.0.10:8080")!!
    private val away = ServerEndpoint.parse("https://house.example.org")!!
    private val both = ServerAddresses(home, away)

    @Test fun `away from home the watch asks the outside address, with the screen closed`() {
        assertEquals(away, WatchAddress.choose(both, NetworkPlace.Away, home, 0))
        assertEquals(home, WatchAddress.choose(both, NetworkPlace.Home, away, 0))
    }

    @Test fun `an address that does not answer gives way to the other one and back`() {
        assertEquals(home, WatchAddress.choose(both, NetworkPlace.Home, home, WatchAddress.TRY_OTHER_AFTER - 1))
        assertEquals(away, WatchAddress.choose(both, NetworkPlace.Home, home, WatchAddress.TRY_OTHER_AFTER))
        assertEquals(home, WatchAddress.choose(both, NetworkPlace.Home, home, 2 * WatchAddress.TRY_OTHER_AFTER))
    }

    @Test fun `with one address, or another installation, nothing changes`() {
        assertEquals(home, WatchAddress.choose(ServerAddresses(home, null), NetworkPlace.Away, home, 10))
        val other = ServerEndpoint.parse("http://10.0.0.5:8080")!!
        assertEquals(other, WatchAddress.choose(both, NetworkPlace.Away, other, 0))
    }

    @Test fun `opening the app without a session does not start nor stop the watch`() {
        assertFalse(WatchOnOpen.mustStart(authenticated = false, watching = true))
        assertTrue(WatchOnOpen.mustStart(authenticated = true, watching = true))
    }

    @Test fun `a server that stopped answering is not shown as connected`() {
        assertEquals(LinkStatus.NotAnswering, LinkStatus.of(authenticated = true, silent = true))
        assertEquals(LinkStatus.Connected, LinkStatus.of(authenticated = true, silent = false))
        assertEquals(LinkStatus.Disconnected, LinkStatus.of(authenticated = false, silent = true))
    }
}
