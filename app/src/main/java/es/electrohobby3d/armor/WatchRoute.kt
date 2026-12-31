// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/WatchRoute.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - which of the two addresses of the house the background watch asks, with the screen closed.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

/** The choice of address for the watch: the one for the place the phone is in, and the other one in turns while nothing answers. */
object WatchRoute {
    /** After this many passes without an answer the other address is tried; they keep taking turns until one answers. */
    const val TRY_OTHER_AFTER = 2

    /** The address to ask now. [saved] is the one the app keeps; it stays when the two addresses of the house do not include it, or when the place is unknown. */
    fun next(addresses: ServerAddresses, place: NetworkPlace, saved: String, failures: Int): String {
        val current = ServerEndpoint.parse(saved) ?: return saved
        if (current != addresses.home && current != addresses.away) return saved
        val wanted = (if (place == NetworkPlace.Unknown) current else addresses.chosen(place)) ?: return saved
        val other = addresses.alternativeTo(wanted)
        return if (other != null && (failures / TRY_OTHER_AFTER) % 2 == 1) other.origin else wanted.origin
    }
}
