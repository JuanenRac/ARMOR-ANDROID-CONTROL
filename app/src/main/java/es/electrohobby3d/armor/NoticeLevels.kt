// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/NoticeLevels.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the notice level (1 to 10, 10 the most serious) under which this phone is not told. The server keeps one minimum for the house and, for each person, their own;
// the watch and the open app apply the same one the server applies to the push messages. A server without notice levels answers 404 and nothing is filtered.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import android.content.Context
import es.electrohobby3d.armor.network.ArmorApiException
import es.electrohobby3d.armor.network.ArmorApi
import org.json.JSONObject

/** [own] is the choice of the person (null: the one of the server), [server] the minimum of the house and [effective] the one that applies. */
data class NoticeLevels(val own: Int?, val server: Int, val effective: Int) {
    companion object {
        fun parse(json: JSONObject): NoticeLevels {
            fun level(key: String): Int? = if (json.isNull(key)) null else json.optInt(key, 0).takeIf { it in 1..10 }
            val server = level("server_min_level") ?: throw IllegalArgumentException("not the notice levels of a server")
            return NoticeLevels(level("min_level"), server, level("effective_min_level") ?: server)
        }
    }
}

object NoticeLevelStore {
    private const val PREFERENCES = "armor-control"
    private const val REFRESH_MS = 5 * 60_000L
    private val asked = java.util.concurrent.ConcurrentHashMap<String, Long>()

    fun cached(context: Context, origin: String): Int? =
        context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getInt("notice_min|$origin", 0).takeIf { it in 1..10 }

    fun keep(context: Context, origin: String, level: Int?) {
        val editor = context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
        if (level == null) editor.remove("notice_min|$origin") else editor.putInt("notice_min|$origin", level)
        editor.apply()
    }

    /** The minimum to apply now: what the server said less than five minutes ago, else it is asked again; a server that cannot be asked leaves what was known. */
    fun current(context: Context, client: ArmorApi, origin: String, now: Long = System.currentTimeMillis()): Int? {
        val last = asked[origin]
        if (last == null || now - last >= REFRESH_MS) {
            asked[origin] = now
            try { keep(context, origin, client.noticeLevels(origin).effective) }
            catch (error: ArmorApiException) { if (error.code == 404) keep(context, origin, null) }
            catch (_: Exception) { /* what was known stays */ }
        }
        return cached(context, origin)
    }
}
