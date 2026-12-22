// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/model/SolarDayGap.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - where today's widest cell gap of a battery came from, and the readings the server left out of it. Read only: the day is started again in Studio.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor.model

import es.electrohobby3d.armor.tr
import es.electrohobby3d.armor.trf
import org.json.JSONObject

/** One end of the widest gap: which module, which cell and its volts. */
data class GapEnd(val module: Int, val cell: Int, val volts: Double)

/** The moment of the widest gap of the bank and its two ends. */
data class WidestGap(val atMs: Long, val low: GapEnd, val high: GapEnd)

/** A reading left out of the day: an impossible voltage ("range") or a wide gap the next reading did not repeat ("unconfirmed"). */
data class LeftOutReading(val atMs: Long, val module: Int, val cell: Int?, val volts: Double?, val deltaV: Double?, val reason: String)

data class DayGapNote(val widest: WidestGap? = null, val leftOut: List<LeftOutReading> = emptyList())

object DayGap {
    private fun end(o: JSONObject?): GapEnd? {
        if (o == null || !o.has("module") || !o.has("cell")) return null
        val volts = o.optDouble("v")
        return if (volts.isNaN()) null else GapEnd(o.optInt("module"), o.optInt("cell"), volts)
    }

    private fun number(o: JSONObject, key: String): Double? = o.optDouble(key).takeUnless { it.isNaN() }

    /** Of the `day_cells` of a battery: what a server does not send is left out, never invented. */
    fun parse(day: JSONObject): DayGapNote {
        val bank = day.optJSONObject("bank")
        val low = end(bank?.optJSONObject("low"))
        val high = end(bank?.optJSONObject("high"))
        val widest = if (bank != null && low != null && high != null) WidestGap(bank.optLong("at"), low, high) else null
        val list = day.optJSONArray("discarded")
        val leftOut = (0 until (list?.length() ?: 0)).mapNotNull { index ->
            val item = list?.optJSONObject(index) ?: return@mapNotNull null
            if (!item.has("module")) return@mapNotNull null
            LeftOutReading(item.optLong("at"), item.optInt("module"), if (item.has("cell")) item.optInt("cell") else null, number(item, "v"), number(item, "delta_v"), item.optString("reason"))
        }
        return DayGapNote(widest, leftOut)
    }

    private fun clock(atMs: Long): String = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(atMs))
    private fun volts(value: Double): String = String.format(java.util.Locale.US, "%.3f V", value)
    private fun end(item: GapEnd): String = listOf(trf("Módulo %s", item.module), trf("Celda %s", item.cell), volts(item.volts)).joinToString(" · ")

    fun widestLine(widest: WidestGap): String = trf("Mayor diferencia a las %s", clock(widest.atMs)) + ": " + end(widest.low) + " / " + end(widest.high)

    fun leftOutLine(item: LeftOutReading): String = listOfNotNull(
        clock(item.atMs), trf("Módulo %s", item.module), item.cell?.let { trf("Celda %s", it) }, item.volts?.let { volts(it) },
        item.deltaV?.let { "Δ ${Math.round(it * 1000)} mV" },
        when (item.reason) { "range" -> tr("tensión imposible"); "unconfirmed" -> tr("no se repitió en la lectura siguiente"); else -> item.reason },
    ).joinToString(" · ")
}
