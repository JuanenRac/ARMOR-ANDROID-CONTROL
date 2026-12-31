// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/HomeWifi.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// The Wi-Fi networks the person marked as their own. The address of home is a private one that any other network may also have, so the session is only taken to it on one of these.
package es.electrohobby3d.armor

import android.content.Context
import android.net.wifi.WifiManager

object HomeWifi {
    private const val KEY = "own_wifi"

    /** What the phone says of the Wi-Fi it is on, as a name; null when it does not say (no Wi-Fi, no permission or location off). */
    fun name(raw: String?): String? = raw?.removeSurrounding("\"")?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }

    @Suppress("DEPRECATION")
    fun current(context: Context): String? = name(runCatching { context.applicationContext.getSystemService(WifiManager::class.java)?.connectionInfo?.ssid }.getOrNull())

    fun load(store: KeyValueStore): List<String> = store.get(KEY).orEmpty().split('\n').filter { it.isNotEmpty() }
    fun add(store: KeyValueStore, wifi: String) = store.put(KEY, (load(store) - wifi + wifi).joinToString("\n"))
    fun remove(store: KeyValueStore, wifi: String) = store.put(KEY, (load(store) - wifi).joinToString("\n"))

    /** What may be done with the session when the app goes to another address. */
    enum class Move {
        /** The session in use may be copied to the new address. */
        Carry,
        /** Only a session already kept for that address is used: it is the address of home and the Wi-Fi is not known to be the person's. */
        KeptOnly,
        /** The address of home is not asked at all: the person marked their networks and this is another one. */
        Refuse,
    }

    fun move(to: String, addresses: ServerAddresses, wifi: String?, own: Collection<String>): Move = when {
        ServerEndpoint.parse(to).let { it != null && it != addresses.home } || (wifi != null && wifi in own) -> Move.Carry
        wifi != null && own.isNotEmpty() -> Move.Refuse
        else -> Move.KeptOnly
    }

    /** A Wi-Fi that is not one of those marked counts as away from home, once the person has marked any. */
    fun place(seen: NetworkPlace, wifi: String?, own: Collection<String>): NetworkPlace =
        if (seen == NetworkPlace.Home && wifi != null && own.isNotEmpty() && wifi !in own) NetworkPlace.Away else seen
}
