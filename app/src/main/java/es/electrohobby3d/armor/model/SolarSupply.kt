/*
 * What an inverter reading says about its AC side, its panel fields and where the house is fed from. Derived on the phone from the reading, never sent by the node; shown only, nothing is written to an inverter.
 * Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
 */
package es.electrohobby3d.armor.model

import es.electrohobby3d.armor.tr

enum class HouseSupply { GRID, SOLAR, SOLAR_BATTERY, BATTERY, OFF, UNKNOWN }

data class PvField(val field: Int, val volts: Double?, val amps: Double?, val watts: Double?)

object SolarSupply {
    /** A unit with no AC side (a charge controller, a shunt) tells zero, or nothing, for all four. */
    fun hasAcSide(r: SolarInverterReading): Boolean = listOf(r.gridV, r.gridHz, r.outV, r.outHz).any { it != null && it != 0.0 }

    /** Where the house is fed from; the first rule that applies wins. */
    fun house(r: SolarInverterReading, stale: Boolean): HouseSupply {
        if (stale || r.mode == "" || r.mode == "unknown" || r.mode == "fault") return HouseSupply.UNKNOWN
        if (r.mode == "standby" || r.mode == "power_on" || r.mode == "shutdown" || !r.loadOn) return HouseSupply.OFF
        if (!hasAcSide(r)) return HouseSupply.UNKNOWN
        if (r.mode == "line") return HouseSupply.GRID
        if (r.outV != null && r.outV < 50) return HouseSupply.OFF
        if ((r.pvW ?: 0.0) <= 20) return HouseSupply.BATTERY
        return if ((r.batteryA ?: 0.0) < -1) HouseSupply.SOLAR_BATTERY else HouseSupply.SOLAR
    }

    /** The words of a supply, in the language of the person; a dash when it cannot be told. */
    fun text(supply: HouseSupply): String = when (supply) {
        HouseSupply.GRID -> tr("Red (bypass)")
        HouseSupply.SOLAR -> tr("Solar")
        HouseSupply.SOLAR_BATTERY -> tr("Solar y batería")
        HouseSupply.BATTERY -> tr("Batería")
        HouseSupply.OFF -> tr("Salida apagada")
        HouseSupply.UNKNOWN -> "—"
    }

    private val REPORTED = setOf("bypass", "charging", "hybrid", "eco", "battery_test")

    /** The mode as the inverter reports it: the finer one when the reading has one the app knows, else the common one. */
    fun shownMode(r: SolarInverterReading): String = if (r.reportedMode in REPORTED) r.reportedMode else r.mode

    /** The output current and whether it is approximate (apparent power over voltage, when the unit gives none); null when it cannot be told. */
    fun outputAmps(r: SolarInverterReading): Pair<Double, Boolean>? {
        if (!hasAcSide(r)) return null
        r.outA?.let { return it to false }
        val volts = r.outV ?: return null
        val va = r.outVa ?: return null
        if (volts < 50 || (va == 0.0 && (r.outW ?: 0.0) > 0)) return null
        return va / volts to true
    }

    /** Output volts, amperes and hertz in one line; a dash for a unit with no AC side. */
    fun outputText(r: SolarInverterReading): String {
        if (!hasAcSide(r)) return "—"
        val amps = outputAmps(r)?.let { (value, approximate) -> (if (approximate) "≈ " else "") + SolarText.amps(value) } ?: "-- A"
        return "${SolarText.volts(r.outV)} · $amps · ${SolarText.hertz(r.outHz)}"
    }

    /** One entry per panel field: the second exists only when the reading names its voltage. pvW is the sum of both. */
    fun pvFields(r: SolarInverterReading): List<PvField> {
        val second = r.pv2V != null
        val first = PvField(1, r.pvV, r.pvA, r.pvW?.let { total -> (total - (if (second) r.pv2W ?: 0.0 else 0.0)).coerceAtLeast(0.0) })
        return if (second) listOf(first, PvField(2, r.pv2V, r.pv2A, r.pv2W)) else listOf(first)
    }
}
