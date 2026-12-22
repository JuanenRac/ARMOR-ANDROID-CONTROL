// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/model/SolarDetail.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - everything else an inverter or a battery stack tells (settings, factory values, options, the battery as the inverter hears it, the BMS switches), as titled rows.
// Only what the equipment said becomes a row: nothing is filled in. Read only.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor.model

import es.electrohobby3d.armor.tr
import es.electrohobby3d.armor.trf
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class DetailRow(val label: String, val value: String, val warn: Boolean = false)

data class DetailSection(val title: String, val rows: List<DetailRow>)

object SolarDetail {
    private fun JSONObject.number(key: String): Double? = if (has(key) && !isNull(key)) optDouble(key).takeIf { !it.isNaN() } else null
    private fun JSONObject.text(key: String): String? = if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotBlank() } else null
    private fun JSONObject.flag(key: String): Boolean? = if (has(key) && !isNull(key)) optBoolean(key) else null
    private fun JSONArray?.words(): List<String> = if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf { word -> word.isNotBlank() } }
    private fun JSONArray?.items(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun plain(value: Double): String = if (value == Math.floor(value)) String.format(Locale.US, "%.0f", value) else String.format(Locale.US, "%.1f", value)
    private fun amount(value: Double?, unit: String): String? = value?.let { "${plain(it)} $unit" }
    private fun yesNo(value: Boolean?): String? = value?.let { if (it) tr("Sí") else tr("No") }
    private fun row(label: String, value: String?, warn: Boolean = false): DetailRow? = value?.let { DetailRow(label, it, warn) }
    private fun section(title: String, rows: List<DetailRow?>): DetailSection? = rows.filterNotNull().takeIf { it.isNotEmpty() }?.let { DetailSection(title, it) }

    internal fun choice(value: String?): String? = when (value) {
        null -> null
        "agm" -> "AGM"
        "flooded" -> tr("Abierta (inundada)")
        "user" -> tr("Definida por el usuario")
        "appliance" -> tr("Electrodomésticos (ancho)")
        "ups" -> tr("SAI (estrecho)")
        "utility_first" -> tr("Primero la red")
        "solar_first" -> tr("Primero el sol")
        "sbu" -> tr("Sol, luego batería, luego red")
        "solar_and_utility" -> tr("Sol y red")
        "solar_only" -> tr("Solo el sol")
        else -> value
    }

    private fun option(name: String): String = when (name) {
        "buzzer" -> tr("Zumbador")
        "overload_bypass" -> tr("Bypass en sobrecarga")
        "feed_to_grid" -> tr("Vertido a la red")
        "power_saving" -> tr("Ahorro de energía")
        "lcd_return_default" -> tr("La pantalla vuelve a la primera página")
        "overload_restart" -> tr("Reinicio tras sobrecarga")
        "temperature_restart" -> tr("Reinicio tras sobrecalentamiento")
        "lcd_backlight" -> tr("Luz de la pantalla")
        "source_interrupt_alarm" -> tr("Aviso al fallar la fuente principal")
        "fault_record" -> tr("Registro de fallos")
        else -> name.replace('_', ' ')
    }

    /** The ratings (or the factory values) the unit said, one row each. */
    private fun ratings(r: JSONObject?): List<DetailRow?> {
        if (r == null) return emptyList()
        return listOf(
            row(tr("Salida nominal (aparente)"), amount(r.number("out_rating_va"), "VA")),
            row(tr("Salida nominal (activa)"), amount(r.number("out_rating_w"), "W")),
            row(tr("Tensión de salida nominal"), amount(r.number("out_rating_v"), "V")),
            row(tr("Frecuencia de salida nominal"), amount(r.number("out_rating_hz"), "Hz")),
            row(tr("Tensión nominal de la red"), amount(r.number("grid_rating_v"), "V")),
            row(tr("Tensión de la batería"), amount(r.number("battery_rating_v"), "V")),
            row(tr("Tensión de carga de absorción"), amount(r.number("battery_bulk_v"), "V")),
            row(tr("Tensión de carga de flotación"), amount(r.number("battery_float_v"), "V")),
            row(tr("Corte por batería baja"), amount(r.number("battery_under_v"), "V")),
            row(tr("Recargar desde la red por debajo de"), amount(r.number("battery_recharge_v"), "V")),
            row(tr("Corriente máxima de carga"), amount(r.number("max_charge_a"), "A")),
            row(tr("Corriente máxima de carga desde la red"), amount(r.number("max_ac_charge_a"), "A")),
            row(tr("Tipo de batería"), choice(r.text("battery_type"))),
            row(tr("Rango de tensión de entrada"), choice(r.text("input_range"))),
            row(tr("Prioridad de la fuente de salida"), choice(r.text("output_priority"))),
            row(tr("Prioridad de la fuente de carga"), choice(r.text("charger_priority"))),
        )
    }

    private fun currents(list: JSONArray?): String? = if (list == null || list.length() == 0) null else (0 until list.length()).joinToString(", ") { plain(list.optDouble(it)) } + " A"

    /** The sections of an inverter, from its reading as the server gives it. */
    fun inverter(r: JSONObject): List<DetailSection> {
        val clamped = r.optJSONArray("clamped").words()
        val unit = section(tr("Datos del equipo"), listOf(
            row(tr("Número de serie"), r.text("serial")),
            row(tr("Firmware"), r.text("firmware")),
            row(tr("Salida"), listOfNotNull(amount(r.number("out_v"), "V"), amount(r.number("out_hz"), "Hz"), amount(r.number("out_va"), "VA")).joinToString(" · ").ifEmpty { null }),
            row(tr("Corriente de los paneles"), listOfNotNull(amount(r.number("pv_a"), "A"), amount(r.number("pv2_a"), "A")).joinToString(" · ").ifEmpty { null }),
            row(tr("Bus de continua"), amount(r.number("bus_v"), "V")),
            row(tr("Potencia aparente del sistema"), amount(r.number("total_out_va"), "VA")),
            row(tr("Carga del sistema"), amount(r.number("total_load_percent"), "%")),
            row(tr("Corriente de carga del sistema"), amount(r.number("total_charging_a"), "A")),
            row(tr("Avisos"), if (r.flag("warnings_known") == false) tr("desconocidos") else null),
            row(tr("Cifras recortadas por imposibles"), clamped.joinToString(", ") { it.replace('_', ' ') }.ifEmpty { null }, true),
        ))
        val units = section(tr("Sistema en paralelo"), r.optJSONArray("units").items().map { u ->
            row(trf("Unidad %s", u.optInt("unit") + 1), listOfNotNull(
                amount(u.number("grid_v"), "V")?.let { tr("Red") + " " + it }, amount(u.number("out_v"), "V")?.let { tr("Salida") + " " + it }, amount(u.number("out_va"), "VA"),
                amount(u.number("battery_percent"), "%")?.let { tr("Batería") + " " + it }, amount(u.number("pv_v"), "V")?.let { tr("Paneles") + " " + it }, amount(u.number("charging_a"), "A"), u.text("serial"),
            ).joinToString(" · ").ifEmpty { null })
        })
        val settings = section(tr("Ajustes del equipo"), ratings(r.optJSONObject("ratings")) + listOf(
            row(tr("Opciones activadas"), r.optJSONArray("options_on").words().joinToString(", ") { option(it) }.ifEmpty { null }),
            row(tr("Opciones desactivadas"), r.optJSONArray("options_off").words().joinToString(", ") { option(it) }.ifEmpty { null }),
            row(tr("Corrientes de carga que admite el equipo"), currents(r.optJSONArray("charge_current_options_a"))),
            row(tr("Corrientes de carga desde la red que admite"), currents(r.optJSONArray("ac_charge_current_options_a"))),
        ))
        val factory = section(tr("Ajustes de fábrica del equipo"), ratings(r.optJSONObject("defaults")))
        val heard = r.optJSONObject("bms")?.let { bms ->
            section(tr("La batería según la oye el inversor"), if (bms.flag("connected") != true) {
                listOf(DetailRow(tr("Estado"), tr("El inversor no oye ninguna batería en su línea de batería.")))
            } else listOf(
                row(tr("Carga"), amount(bms.number("soc_percent"), "%")),
                row(tr("Pide carga forzada"), yesNo(bms.flag("force_charge"))),
                row(tr("Pide parar la carga"), yesNo(bms.flag("stop_charge"))),
                row(tr("Pide parar la descarga"), yesNo(bms.flag("stop_discharge"))),
                row(tr("Tensión de carga recomendada"), amount(bms.number("bulk_v"), "V")),
                row(tr("Tensión de carga de flotación"), amount(bms.number("float_v"), "V")),
                row(tr("Tensión de corte en descarga"), amount(bms.number("cutoff_v"), "V")),
                row(tr("Límite de corriente de carga"), amount(bms.number("max_charge_a"), "A")),
                row(tr("Límite de corriente de descarga"), amount(bms.number("max_discharge_a"), "A")),
            ))
        }
        return listOfNotNull(unit, units, settings, factory, heard)
    }

    /** What a battery stack says beyond its figures: the switches of its BMS and what the first battery counts of the whole stack. */
    fun battery(r: JSONObject): List<DetailRow> {
        val charge = r.number("charge_mos")
        val mos = charge?.let { "${plain(it)} / ${r.number("discharge_mos")?.let(::plain) ?: "–"}" }
        val system = r.optJSONObject("bms_system")
        val total = system?.number("modules_total")
        val present = system?.number("modules_present")
        return listOfNotNull(
            if (r.flag("protecting") == true) DetailRow(tr("Una protección ha cortado un MOSFET"), mos ?: "–", true) else row(tr("MOSFET carga / descarga (código de estado)"), mos),
            row(tr("Celdas equilibrándose"), r.number("balancing")?.let(::plain)),
            row(tr("Módulos presentes"), present?.let { if (total != null) "${plain(it)} / ${plain(total)}" else plain(it) }),
            row(tr("Carga restante"), amount(system?.number("remaining_ah"), "Ah")),
            row(tr("Capacidad a plena carga"), amount(system?.number("full_capacity_ah"), "Ah")),
        )
    }

    /** The batteries that stopped answering (the node counts them out and says so), by their number. */
    fun absent(r: JSONObject): List<Int> = r.optJSONArray("stack").items().filter { !it.optBoolean("present") && it.optBoolean("absent") }.map { it.optInt("n") }
}
