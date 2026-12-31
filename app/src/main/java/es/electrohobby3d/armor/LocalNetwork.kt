// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/LocalNetwork.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the permission Android 17 asks for before an app may talk to the devices of the local network.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

/** From Android 17 (API 37) an app that targets it needs ACCESS_LOCAL_NETWORK to reach the server of the house by its private address. */
object LocalNetwork {
    const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
    const val FIRST_SDK = 37

    /** Whether the permission has to be asked before talking to [origin] on a phone of Android [sdk]. */
    fun needed(sdk: Int, origin: String): Boolean {
        if (sdk < FIRST_SDK) return false
        val host = ServerEndpoint.parse(origin)?.let { runCatching { java.net.URI(it.origin).host }.getOrNull() } ?: return false
        return ServerEndpoint.isPrivateLanHost(host)
    }
}
