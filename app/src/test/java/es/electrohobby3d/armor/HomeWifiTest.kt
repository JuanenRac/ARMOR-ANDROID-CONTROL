// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/HomeWifiTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
package es.electrohobby3d.armor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private class WifiStore : KeyValueStore {
    private val values = HashMap<String, String>()
    override fun get(key: String): String? = values[key]
    override fun put(key: String, value: String) { values[key] = value }
    override fun remove(key: String) { values.remove(key) }
}

class HomeWifiTest {
    private val home = ServerEndpoint.parse("http://192.168.0.180:8080")!!
    private val away = ServerEndpoint.parse("https://casa.duckdns.org:443")!!
    private val addresses = ServerAddresses(home, away)

    @Test fun theSessionIsCopiedToTheHomeAddressOnlyOnAnOwnWifi() {
        assertEquals(HomeWifi.Move.Carry, HomeWifi.move(home.origin, addresses, "mine", listOf("mine")))
        assertEquals(HomeWifi.Move.Refuse, HomeWifi.move(home.origin, addresses, "cafe", listOf("mine")))
        assertEquals(HomeWifi.Move.KeptOnly, HomeWifi.move(home.origin, addresses, "cafe", emptyList()))
        assertEquals(HomeWifi.Move.KeptOnly, HomeWifi.move(home.origin, addresses, null, listOf("mine")))
        assertEquals(HomeWifi.Move.Carry, HomeWifi.move(away.origin, addresses, "cafe", listOf("mine")))
    }

    @Test fun anotherWifiCountsAsAwayOnceOneIsMarked() {
        assertEquals(NetworkPlace.Away, HomeWifi.place(NetworkPlace.Home, "cafe", listOf("mine")))
        assertEquals(NetworkPlace.Home, HomeWifi.place(NetworkPlace.Home, "mine", listOf("mine")))
        assertEquals(NetworkPlace.Home, HomeWifi.place(NetworkPlace.Home, "cafe", emptyList()))
        assertEquals(NetworkPlace.Home, HomeWifi.place(NetworkPlace.Home, null, listOf("mine")))
    }

    @Test fun theNetworksAreKeptByNameAndAnUnknownNameIsNoName() {
        val store = WifiStore()
        HomeWifi.add(store, "mine"); HomeWifi.add(store, "shed"); HomeWifi.add(store, "mine")
        assertEquals(listOf("shed", "mine"), HomeWifi.load(store))
        HomeWifi.remove(store, "shed")
        assertEquals(listOf("mine"), HomeWifi.load(store))
        assertEquals("mine", HomeWifi.name("\"mine\""))
        assertNull(HomeWifi.name("<unknown ssid>"))
        assertNull(HomeWifi.name(null))
    }
}
