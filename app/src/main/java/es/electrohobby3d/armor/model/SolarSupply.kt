// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/model/SolarSupply.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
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

    /** One entry per panel field: the second and the third exist only when the reading names their voltage. pvW is the sum of them all. */
    fun pvFields(r: SolarInverterReading): List<PvField> {
        val others = listOfNotNull(
            r.pv2V?.let { PvField(2, it, r.pv2A, r.pv2W) },
            r.pv3V?.let { PvField(3, it, r.pv3A, r.pv3W) },
        )
        val first = PvField(1, r.pvV, r.pvA, r.pvW?.let { total -> (total - others.sumOf { it.watts ?: 0.0 }).coerceAtLeast(0.0) })
        return listOf(first) + others
    }
}
