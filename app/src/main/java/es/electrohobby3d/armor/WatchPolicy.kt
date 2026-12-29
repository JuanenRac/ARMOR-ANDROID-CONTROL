// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/WatchPolicy.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the decisions of the background watch and of the state of the link, apart from Android so they can be tested.
package es.electrohobby3d.armor

/** Which address the background watch asks: the one of the place the phone is in, and the other one after it has gone unanswered. */
object WatchAddress {
    const val TRY_OTHER_AFTER = 2

    fun choose(addresses: ServerAddresses, place: NetworkPlace, saved: ServerEndpoint?, failures: Int): ServerEndpoint? {
        // an address that is neither of the two (another installation typed by hand) is left as it is
        if (saved != null && saved != addresses.home && saved != addresses.away) return saved
        val wanted = addresses.chosen(place) ?: return saved
        val other = addresses.alternativeTo(wanted) ?: return wanted
        return if ((failures / TRY_OTHER_AFTER) % 2 == 1) other else wanted
    }
}

/** Opening the app before the session is back says nothing about the watch: only signing out or switching it off stops it. */
object WatchOnOpen {
    fun mustStart(authenticated: Boolean, watching: Boolean): Boolean = authenticated && watching
}

/** What the top bar says about the server: signed in but not answering is not "connected". */
enum class LinkStatus { Connected, NotAnswering, Disconnected;
    companion object {
        fun of(authenticated: Boolean, silent: Boolean): LinkStatus = when {
            !authenticated -> Disconnected
            silent -> NotAnswering
            else -> Connected
        }
    }
}
