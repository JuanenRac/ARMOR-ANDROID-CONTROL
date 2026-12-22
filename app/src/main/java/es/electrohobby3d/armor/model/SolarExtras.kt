// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/model/SolarExtras.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - what the server says of the solar equipment beyond the readings: the cell gap at the last full charges (GET /api/v1/solar/full-charges), the state of the reader of an
// inverter's Wi-Fi dongle (GET /api/v1/solar/dongle) and how long a battery has left, worked out on the phone from what it reports. Read only.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor.model

import es.electrohobby3d.armor.tr
import es.electrohobby3d.armor.trf
import org.json.JSONObject

/** One full charge of a battery stack: when it ended (milliseconds since 1970), how many minutes were looked at and the mean and widest gap between its cells in them, in millivolts. */
data class FullCharge(val endedMs: Long, val minutes: Int, val meanGapMv: Int, val maxGapMv: Int)

/** A dongle the reader knows; [heardSecondsAgo] is null when it has not been heard. */
data class DongleLink(val address: String, val device: String, val connected: Boolean, val ready: Boolean, val heardSecondsAgo: Int?)

/** `off`, `not_listening` (with the [reason]) or `listening`; [refusedAddress] is the last address that was turned away. */
data class DongleStatus(val state: String, val reason: String, val listen: String, val dongles: List<DongleLink>, val refusedAddress: String?)

/** A battery stack (`node/device`) or one module of it (`node/device/module`) that a person silenced, since when and who. */
data class SilencedBattery(val id: String, val since: String, val by: String)

data class SolarExtras(val fullCharges: Map<String, List<FullCharge>> = emptyMap(), val dongle: DongleStatus? = null, val silenced: List<SilencedBattery> = emptyList()) {
    fun isSilenced(id: String): Boolean = silenced.any { it.id == id }
}

object SolarExtraParser {
    /** The batteries (`node/device`) with their last full charges, the oldest first; a malformed entry is left out. */
    fun fullCharges(root: JSONObject): Map<String, List<FullCharge>> {
        val list = root.optJSONArray("batteries") ?: return emptyMap()
        val out = LinkedHashMap<String, List<FullCharge>>()
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val id = item.optString("id")
            val charges = item.optJSONArray("charges") ?: continue
            if (id.isBlank()) continue
            val parsed = (0 until charges.length()).mapNotNull { n ->
                val c = charges.optJSONObject(n) ?: return@mapNotNull null
                if (!c.has("ended_ms") || !c.has("mean_gap_mv") || !c.has("max_gap_mv")) null
                else FullCharge(c.optLong("ended_ms"), c.optInt("minutes"), c.optInt("mean_gap_mv"), c.optInt("max_gap_mv"))
            }
            if (parsed.isNotEmpty()) out[id] = parsed
        }
        return out
    }

    /** The silenced batteries of GET /api/v1/solar/battery-notices; an entry without an id is left out. */
    fun silenced(root: JSONObject): List<SilencedBattery> {
        val list = root.optJSONArray("silenced") ?: return emptyList()
        return (0 until list.length()).mapNotNull { i ->
            val item = list.optJSONObject(i) ?: return@mapNotNull null
            item.optString("id").takeIf { it.isNotBlank() }?.let { SilencedBattery(it, item.optString("since"), item.optString("by")) }
        }
    }

    fun dongle(root: JSONObject): DongleStatus? {
        val state = root.optString("state")
        if (state !in setOf("off", "not_listening", "listening")) return null
        val dongles = root.optJSONArray("dongles")
        val links = buildList {
            if (dongles != null) for (i in 0 until dongles.length()) dongles.optJSONObject(i)?.let { d ->
                add(DongleLink(d.optString("address"), d.optString("device"), d.optBoolean("connected"), d.optBoolean("ready"), if (d.has("heard_s_ago")) d.optInt("heard_s_ago") else null))
            }
        }
        return DongleStatus(state, root.optString("reason"), root.optString("listen"), links, root.optJSONObject("refused")?.optString("address")?.ifBlank { null })
    }

    /** The reader's state in words: "Escuchando · 1 conectados", "No escucha: sin fichero de dongles". Null while it is off (nothing to say). */
    fun dongleText(status: DongleStatus): String? = when (status.state) {
        "listening" -> tr("Escuchando") + " · " + trf("%s conectados", status.dongles.count { it.connected }) + (status.refusedAddress?.let { " · " + trf("última dirección rechazada: %s", it) } ?: "")
        "not_listening" -> tr("No escucha") + ": " + when (status.reason) {
            "no_file" -> tr("sin fichero de dongles"); "file_not_json", "file_refused" -> tr("fichero de dongles rechazado"); "cannot_listen" -> tr("no puede abrir el puerto"); else -> tr("sin datos")
        }
        else -> null
    }

    /** How long a battery takes to be full (charging) or empty (discharging) at the current of now, in minutes; null while it rests or when it does not say its charge. An estimate. */
    fun timeLeft(reading: SolarBatteryReading): Pair<Boolean, Int>? {
        val current = reading.currentA ?: return null
        val left = reading.capacityAh ?: return null
        if (kotlin.math.abs(current) < 0.5) return null
        return if (current > 0) reading.fullCapacityAh?.let { full -> if (full > left) true to Math.round((full - left) / current * 60).toInt() else null }
        else if (left > 0) false to Math.round(left / -current * 60).toInt() else null
    }

    /** "2 h 05 min". */
    fun duration(minutes: Int): String = String.format(java.util.Locale.US, "%d h %02d min", minutes / 60, minutes % 60)
}
