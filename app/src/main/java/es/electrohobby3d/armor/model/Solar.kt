// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/model/Solar.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - solar inverters and batteries: what the server reports, its parsing and its Spanish wording.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor.model

import es.electrohobby3d.armor.tr
import es.electrohobby3d.armor.trf
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** The sums the server makes over the equipment that is reporting (a device that has gone quiet is left out of them). */
data class SolarTotals(
    val inverters: Int = 0,
    val batteries: Int = 0,
    val stale: Int = 0,
    val pvW: Double = 0.0,
    val loadW: Double = 0.0,
    /** Positive while the batteries charge, negative while they discharge; null when nothing reports it. */
    val batteryW: Double? = null,
    val socPercent: Int? = null,
    val capacityAh: Double? = null,
    val fullCapacityAh: Double? = null,
    val energyKwh: Double? = null,
    val gridPresent: Boolean = false,
    val mode: String? = null,
    /** Some stack counts a battery that has not said its full capacity as the others: the capacity is approximate. */
    val fullEstimated: Boolean = false,
)

data class SolarInverterReading(
    val mode: String,
    val gridV: Double?, val gridHz: Double?, val outV: Double?, val outHz: Double?, val outVa: Double?, val outW: Double?, val loadPercent: Double?,
    val batteryV: Double?, val batteryA: Double?, val batteryPercent: Double?, val pvV: Double?, val pvA: Double?, val pvW: Double?, val heatsinkC: Double?,
    val acCharging: Boolean, val pvCharging: Boolean, val loadOn: Boolean, val warnings: List<String>,
    /** A second PV input (pvW is already the sum of both) and, for a parallel system, the units the node reads and the total power of the system. */
    val pv2V: Double? = null, val pv2A: Double? = null, val pv2W: Double? = null, val units: List<SolarUnit> = emptyList(), val totalOutW: Double? = null,
    /** Who made it ("" when not known) and whether its protocol or model tells it instead of the equipment. */
    val manufacturer: String = "", val manufacturerDeduced: Boolean = false,
    /** The configured output source priority (utility_first, solar_first, sbu); "" when the unit did not say. */
    val outputPriority: String = "",
    /** The energy the inverter counts itself; null when it said none. */
    val energy: EnergyCounters? = null,
    /** Everything else the unit tells (its settings, factory values, options, the battery it hears), as titled rows. */
    val details: List<DetailSection> = emptyList(),
    /** The finer mode the unit reports (bypass, charging, hybrid, eco, battery_test), "" when it says no more, and its output current when it says it. */
    val reportedMode: String = "", val outA: Double? = null,
    /** What the unit measures of the grid (gridW positive while taking from it) and of its battery, and a third panel input. */
    val gridA: Double? = null, val gridW: Double? = null, val batteryW: Double? = null, val pv3V: Double? = null, val pv3A: Double? = null, val pv3W: Double? = null,
    /** The panel current is the power over the voltage: the protocol has none. */
    val pvACalculated: Boolean = false,
    /** The required numbers the unit does not have (they are read as null: shown as —, never as 0). */
    val notReported: List<String> = emptyList(),
    /** Which way the power flows at the grid (import, export, idle; "" when not told), the phases of a three-phase unit and whether the owner wrote the maker on the node. */
    val gridDirection: String = "", val phases: List<SolarPhase> = emptyList(), val manufacturerConfigured: Boolean = false,
)

/** One phase of a three-phase inverter: only what it said of it. */
data class SolarPhase(val number: Int, val voltageV: Double?, val currentA: Double?, val va: Double?)

/** The voltages of a cell the node's port warns and alarms at. */
data class PortCellLimits(val lowAlarmV: Double, val lowWarnV: Double, val highWarnV: Double, val highAlarmV: Double)

/** The energy an inverter counts, in watt-hours: of its panels and of its load, today, this month, this year and in all. */
data class EnergyCounters(
    val pvTodayWh: Double? = null, val pvMonthWh: Double? = null, val pvYearWh: Double? = null, val pvTotalWh: Double? = null,
    val loadTodayWh: Double? = null, val loadMonthWh: Double? = null, val loadYearWh: Double? = null, val loadTotalWh: Double? = null,
)

/** What the first battery of a Pylontech stack says of the whole stack, with the limits it recommends. */
data class StackSays(
    val socPercent: Int? = null, val healthPercent: Int? = null, val modulesAsleep: Int? = null,
    val chargeVoltageV: Double? = null, val chargeCurrentA: Double? = null, val dischargeVoltageV: Double? = null, val dischargeCurrentA: Double? = null,
)

/** A state of a battery module or of one of its cells (from 0) that is not the normal one, with the battery's own word. */
data class BatteryState(val column: String, val word: String, val cell: Int? = null) {
    /** 1 a notice (High, Low and the like: not an alarm), 2 a protection or an alarm (a word never seen included), 3 a fault of the battery's electronics. */
    val level: Int get() = when {
        word == "SysError" -> 3
        column != "system" && (word == "High" || word == "Low" || word == "COCAlm" || word == "DOCAlm") -> 1
        else -> 2
    }
}

/** One inverter of a parallel system, as the one on the node's port reports it. */
data class SolarUnit(val unit: Int, val mode: String, val serial: String, val faultCode: String, val outW: Double?, val loadPercent: Double?, val batteryV: Double?)

/** One battery module of a stack; a BMS is one module. */
data class SolarModule(
    val number: Int, val present: Boolean, val voltageV: Double?, val currentA: Double?, val temperatureC: Double?, val socPercent: Int?, val state: String,
    val cellsV: List<Double>, val temperaturesC: List<Double>, val capacityAh: Double?, val fullCapacityAh: Double?, val cycles: Int?, val healthPercent: Int? = null,
    /** The counters of the module's life by the console's own name (bat_ov_times ...); what they mean is not official. */
    val counters: Map<String, Long> = emptyMap(),
    /** What the module says about itself: its model (a stack may mix models), the versions of its board and software, its cells, the current it allows each way (amperes) and its console's speed. */
    val model: String = "", val boardVersion: String = "", val mainSoftVersion: String = "", val softVersion: String = "", val cellCount: Int? = null,
    val maxChargeA: Double? = null, val maxDischargeA: Double? = null, val consoleBaud: Int? = null,
    /** The state of health of each cell, in cell order, and the cells (0-based) the battery's console does not call Normal. */
    val sohCounts: List<Int> = emptyList(), val sohAbnormal: List<Int> = emptyList(),
    /** From the console's info: the serial number (private data, never written to a log), the Board, the chip the node tells from them ("older", "newer", "tm4c123" or "unknown") and the other lines. */
    val serial: String = "", val board: String = "", val chip: String = "", val specification: String = "", val bootVersion: String = "", val commVersion: String = "", val releaseDate: String = "",
    val manufacturer: String = "", val manufacturerDeduced: Boolean = false,
    /** What the battery says is not normal, and the cells (0-based) it does not read: they come as 0 V and are a fault, not a voltage. */
    val states: List<BatteryState> = emptyList(), val cellsUnread: List<Int> = emptyList(),
    /** The figures the node read as impossible and left out of this reading. */
    val leftOut: List<String> = emptyList(),
    /** The cells (0-based) its BMS says it is balancing; empty when none or when the battery does not say which. */
    val cellsBalancing: List<Int> = emptyList(),
    /** Every temperature sensor with what it measures, and the module's own lowest and highest cell temperature. */
    val sensors: List<TemperatureSensor> = emptyList(), val temperatureLowC: Double? = null, val temperatureHighC: Double? = null,
    /** What the shared rules tell from the model and the serial number; null when nothing. */
    val hardware: ModuleHardware? = null,
    /** The node port whose console it answers on, the date it was made and the date and time of its own clock. */
    val consolePort: Int? = null, val manufactureDate: String = "", val batteryTime: String = "", val manufacturerConfigured: Boolean = false,
)

/** A temperature sensor of a module: bms, cells (label 1-5...), mos, ambient or probe, its reading and the battery's own word for it. */
data class TemperatureSensor(val kind: String, val label: String, val celsius: Double, val state: String)

/** The hardware of a module as the shared rules tell it from its model and serial number (always deduced, never what the battery said). */
data class ModuleHardware(val year: Int? = null, val plant: String = "", val revision: String = "", val board: String = "", val part: String = "", val cellsSeries: Int? = null)

/** An entry of a battery's event log: the protection fields are the console's own words (a number and a mnemonic), never decoded. */
data class SolarEvent(
    val index: Int, val time: String, val voltageState: String, val powerEvents: String, val batteryEvents: String, val systemFault: String,
    val baseState: String = "", val currentState: String = "", val temperatureState: String = "", val coulombState: String = "",
)

/** An entry of the log with the module it belongs to and the moment (milliseconds since 1970) the server saw it. */
data class LoggedEvent(val module: Int, val seenAt: Long, val event: SolarEvent)

data class SolarBatteryReading(
    val modules: Int, val model: String, val state: String, val voltageV: Double?, val currentA: Double?, val temperatureMinC: Double?, val temperatureMaxC: Double?,
    val cellMinV: Double?, val cellMaxV: Double?, val socPercent: Int?, val alarm: Boolean, val capacityAh: Double?, val fullCapacityAh: Double?, val energyKwh: Double?,
    val cycles: Int?, val stack: List<SolarModule>, val healthPercent: Int? = null,
    /** [fullCapacityAh] counts a battery that has not said its own as the others. */
    val fullEstimated: Boolean = false,
    val manufacturer: String = "", val manufacturerDeduced: Boolean = false,
    val stackSays: StackSays? = null,
    /** The switches of the BMS and what the first battery counts of the stack, as rows. */
    val details: List<DetailRow> = emptyList(),
    /** The numbers of the batteries that stopped answering, and how many the node counts out. */
    val absent: List<Int> = emptyList(), val modulesAbsent: Int = 0,
    /** What the shared rules say is wrong with the mix of modules (cells_mismatch, family_mismatch, master_older, voltage_mismatch). */
    val mixNotes: List<String> = emptyList(),
    /** The chemistry of the node's port (lfp, lto, li-ion; "" when it is the usual one and not told), its nominal voltage and its cell limits. */
    val chemistry: String = "", val nominalV: Int? = null, val cellLimits: PortCellLimits? = null, val manufacturerConfigured: Boolean = false,
) {
    /** Watts at the battery: positive while charging. */
    val powerW: Double? get() = if (voltageV != null && currentA != null) voltageV * currentA else null
}

/** The lowest and the highest cell of a module today, with the cell number and the moment (milliseconds since 1970), and the widest gap of the module. */
data class ModuleDayCells(val number: Int, val minV: Double, val minCell: Int, val minAt: Long, val maxV: Double, val maxCell: Int, val maxAt: Long, val deltaV: Double)

/** What the server kept of the cells of a battery today (its own day): per module, and the widest gap of the whole bank. */
data class DayCells(val modules: List<ModuleDayCells>, val bankDeltaV: Double, val note: DayGapNote = DayGapNote())

/** A piece of equipment that has reported: exactly one of [inverter] and [battery] is set. */
data class SolarDevice(
    val nodeId: String, val device: String, val name: String, val model: String, val stale: Boolean, val example: Boolean, val receivedAt: String,
    val inverter: SolarInverterReading?, val battery: SolarBatteryReading?, val dayCells: DayCells? = null, val events: List<LoggedEvent> = emptyList(),
) { val isInverter: Boolean get() = inverter != null }

/** Equipment an operator declared in Studio that no gateway node has reported yet. */
data class SolarWaiting(val nodeId: String, val device: String, val name: String, val kind: String, val model: String)

data class SolarOverview(val devices: List<SolarDevice> = emptyList(), val waiting: List<SolarWaiting> = emptyList(), val totals: SolarTotals = SolarTotals()) {
    val isEmpty: Boolean get() = devices.isEmpty() && waiting.isEmpty()
}

object SolarParser {
    private fun JSONObject.number(key: String): Double? = if (has(key) && !isNull(key)) optDouble(key).takeIf { !it.isNaN() } else null
    private fun JSONObject.whole(key: String): Int? = number(key)?.let { Math.round(it).toInt() }
    private fun JSONArray?.objects(): List<JSONObject> = buildList { if (this@objects != null) for (i in 0 until length()) optJSONObject(i)?.let(::add) }
    private fun JSONArray?.numbers(): List<Double> = buildList { if (this@numbers != null) for (i in 0 until length()) optDouble(i).takeIf { !it.isNaN() }?.let(::add) }
    private fun JSONArray?.strings(): List<String> = buildList { if (this@strings != null) for (i in 0 until length()) optStr(i).takeIf { it.isNotBlank() }?.let(::add) }

    fun overview(root: JSONObject): SolarOverview {
        val devices = root.optJSONArray("devices").objects().mapNotNull(::device)
        val stacks = devices.filter { it.battery != null }
        // as the server's sums: a quiet stack is left out, and an example only counts while nothing real is there
        val counted = (stacks.filter { !it.example }.ifEmpty { stacks }).filter { !it.stale }
        val totals = root.optJSONObject("totals")?.let(::totals) ?: SolarTotals()
        return SolarOverview(
            devices = devices,
            waiting = root.optJSONArray("waiting").objects().mapNotNull(::waiting),
            totals = totals.copy(fullEstimated = counted.any { it.battery?.fullEstimated == true }),
        )
    }

    /**
     * The full capacity to take for a battery that has not said its own: that of the others of the stack, only when every one that said it said the same and no two batteries name
     * different models. Null: nothing is assumed. The node and the server count the same way; an older node does not.
     */
    fun sharedCapacity(present: List<SolarModule>): Double? {
        val models = present.map { it.model }.filter { it.isNotBlank() }.toSet()
        val said = present.mapNotNull { it.fullCapacityAh }
        return if (models.size <= 1 && said.isNotEmpty() && said.all { kotlin.math.abs(it - said[0]) <= 0.005 }) said[0] else null
    }

    fun totals(json: JSONObject) = SolarTotals(
        inverters = json.optInt("inverters"), batteries = json.optInt("batteries"), stale = json.optInt("stale"),
        pvW = json.number("pv_w") ?: 0.0, loadW = json.number("load_w") ?: 0.0, batteryW = json.number("battery_w"), socPercent = json.whole("soc_percent"),
        capacityAh = json.number("capacity_ah"), fullCapacityAh = json.number("full_capacity_ah"), energyKwh = json.number("energy_kwh"),
        gridPresent = json.optBoolean("grid_present"), mode = if (json.has("mode") && !json.isNull("mode")) json.optStr("mode") else null,
    )

    private fun waiting(json: JSONObject): SolarWaiting? {
        val node = json.optStr("node_id"); val device = json.optStr("device")
        if (node.isBlank() || device.isBlank()) return null
        return SolarWaiting(node, device, json.optStr("name").ifBlank { device }, json.optStr("kind"), json.optStr("model"))
    }

    fun device(json: JSONObject): SolarDevice? {
        val node = json.optStr("node_id"); val device = json.optStr("device")
        val reading = json.optJSONObject("reading") ?: return null
        if (node.isBlank() || device.isBlank()) return null
        val registered = json.optJSONObject("registered")
        val name = registered?.optStr("name").orEmpty().ifBlank { device }
        val model = registered?.optStr("model").orEmpty()
        val common = { inverter: SolarInverterReading?, battery: SolarBatteryReading? ->
            SolarDevice(node, device, name, model, json.optBoolean("stale"), json.optBoolean("example"), json.optStr("received_at"), inverter, battery, if (battery != null) dayCells(json.optJSONObject("day_cells")) else null, if (battery != null) events(json.optJSONArray("events")) else emptyList())
        }
        return when (json.optStr("kind")) {
            "inverter" -> common(inverter(reading), null)
            "battery" -> common(null, battery(reading))
            else -> null
        }
    }

    private fun events(list: JSONArray?): List<LoggedEvent> = list.objects().mapNotNull { item ->
        val e = item.optJSONObject("event") ?: return@mapNotNull null
        val module = item.optInt("n", -1)
        if (module < 1 || e.optStr("time").isBlank()) null
        else LoggedEvent(module, item.optLong("seen_at"), SolarEvent(e.optInt("index"), e.optStr("time"), e.optStr("voltage_state"), e.optStr("power_events"), e.optStr("battery_events"), e.optStr("system_fault"),
            e.optStr("base_state"), e.optStr("current_state"), e.optStr("temperature_state"), e.optStr("coulomb_state")))
    }

    private fun JSONArray?.ints(): List<Int> = buildList { if (this@ints != null) for (i in 0 until length()) optInt(i, -1).takeIf { it >= 0 }?.let(::add) }

    private fun dayCells(d: JSONObject?): DayCells? {
        if (d == null) return null
        val modules = d.optJSONArray("modules").objects().mapNotNull { m ->
            val low = m.optJSONObject("min"); val high = m.optJSONObject("max")
            val minV = low?.number("v"); val maxV = high?.number("v")
            if (low == null || high == null || minV == null || maxV == null) null
            else ModuleDayCells(m.optInt("n"), minV, low.optInt("cell"), low.optLong("at"), maxV, high.optInt("cell"), high.optLong("at"), m.number("delta_v") ?: (maxV - minV))
        }
        return DayCells(modules, d.number("bank_delta_v") ?: 0.0, DayGap.parse(d))
    }

    private fun inverter(json: JSONObject): SolarInverterReading {
        // what the unit does not have is taken out before it is read: it is then null, so "—", and never a 0 that looks measured
        val notReported = json.optJSONArray("not_reported").strings().filter { it in REQUIRED_NUMBERS }
        val r = JSONObject(json.toString()).apply { notReported.forEach { remove(it) } }
        return inverterOf(r, notReported)
    }

    private val REQUIRED_NUMBERS = setOf("grid_v", "grid_hz", "out_v", "out_hz", "out_va", "out_w", "load_percent", "battery_v", "battery_a", "battery_percent", "pv_v", "pv_a", "pv_w", "heatsink_c")

    private fun inverterOf(r: JSONObject, notReported: List<String>) = SolarInverterReading(
        mode = r.optStr("mode", "unknown"),
        gridV = r.number("grid_v"), gridHz = r.number("grid_hz"), outV = r.number("out_v"), outHz = r.number("out_hz"), outVa = r.number("out_va"), outW = r.number("out_w"),
        loadPercent = r.number("load_percent"), batteryV = r.number("battery_v"), batteryA = r.number("battery_a"), batteryPercent = r.number("battery_percent"),
        pvV = r.number("pv_v"), pvA = r.number("pv_a"), pvW = r.number("pv_w"), heatsinkC = r.number("heatsink_c"),
        acCharging = r.optBoolean("ac_charging"), pvCharging = r.optBoolean("pv_charging"), loadOn = r.optBoolean("load_on"), warnings = r.optJSONArray("warnings").strings(),
        pv2V = r.number("pv2_v"), pv2A = r.number("pv2_a"), pv2W = r.number("pv2_w"), totalOutW = r.number("total_out_w"),
        manufacturer = r.optStr("manufacturer"), manufacturerDeduced = r.optStr("manufacturer_source") == "deduced",
        units = r.optJSONArray("units").objects().map { SolarUnit(it.optInt("unit"), it.optStr("mode", "unknown"), it.optStr("serial"), it.optStr("fault_code"), it.number("out_w"), it.number("load_percent"), it.number("battery_v")) },
        outputPriority = r.optJSONObject("ratings")?.optStr("output_priority") ?: "",
        energy = energy(r),
        details = SolarDetail.inverter(r),
        reportedMode = r.optStr("reported_mode").takeIf { it in setOf("bypass", "charging", "hybrid", "eco", "battery_test") } ?: "",
        outA = r.number("out_a"), gridA = r.number("grid_a"), gridW = r.number("grid_w"), batteryW = r.number("battery_w"),
        pv3V = r.number("pv3_v"), pv3A = r.number("pv3_a"), pv3W = r.number("pv3_w"), pvACalculated = r.optStr("pv_a_source") == "calculated", notReported = notReported,
        gridDirection = r.optStr("grid_direction").takeIf { it in setOf("import", "export", "idle") } ?: "",
        phases = r.optJSONArray("phases").objects().map { SolarPhase(it.optInt("n"), it.number("voltage_v"), it.number("current_a"), it.number("va")) }.filter { it.number in 1..3 },
        manufacturerConfigured = r.optStr("manufacturer_source") == "configured",
    )

    private fun energy(r: JSONObject): EnergyCounters? {
        val e = r.optJSONObject("energy") ?: JSONObject()
        return EnergyCounters(
            pvTodayWh = e.number("pv_today_wh"), pvMonthWh = e.number("pv_month_wh"), pvYearWh = e.number("pv_year_wh"), pvTotalWh = r.number("pv_energy_total_wh"),
            loadTodayWh = e.number("load_today_wh"), loadMonthWh = e.number("load_month_wh"), loadYearWh = e.number("load_year_wh"), loadTotalWh = e.number("load_total_wh"),
        ).takeIf { it != EnergyCounters() }
    }

    private fun stackSays(s: JSONObject?): StackSays? = s?.let {
        StackSays(
            socPercent = it.whole("soc_percent"), healthPercent = it.whole("health_percent"), modulesAsleep = it.whole("modules_sleep"),
            chargeVoltageV = it.number("charge_voltage_v"), chargeCurrentA = it.number("charge_current_a"),
            dischargeVoltageV = it.number("discharge_voltage_v"), dischargeCurrentA = it.number("discharge_current_a"),
        ).takeIf { said -> said != StackSays() }
    }

    private fun module(m: JSONObject) = SolarModule(
        number = m.optInt("n"), present = m.optBoolean("present"), voltageV = m.number("voltage_v"), currentA = m.number("current_a"), temperatureC = m.number("temperature_c"),
        socPercent = m.whole("soc_percent"), state = m.optStr("state"), cellsV = m.optJSONArray("cells_v").numbers(), temperaturesC = m.optJSONArray("temperatures_c").numbers(),
        capacityAh = m.number("capacity_ah"), fullCapacityAh = m.number("full_capacity_ah"), cycles = m.whole("cycles"), healthPercent = m.whole("health_percent"),
        counters = m.optJSONObject("counters")?.let { c -> c.keys().asSequence().mapNotNull { k -> c.optLong(k, -1L).takeIf { v -> v >= 0 }?.let { v -> k to v } }.toMap() } ?: emptyMap(),
        model = m.optStr("model"), boardVersion = m.optStr("board_version"), mainSoftVersion = m.optStr("main_soft_version"), softVersion = m.optStr("soft_version"), cellCount = m.whole("cell_count"),
        maxChargeA = m.number("max_charge_a"), maxDischargeA = m.number("max_discharge_a"), consoleBaud = m.whole("console_baud"),
        sohCounts = m.optJSONArray("soh_counts").ints(), sohAbnormal = m.optJSONArray("soh_abnormal").ints(),
        manufacturer = m.optStr("manufacturer"), manufacturerDeduced = m.optStr("manufacturer_source") == "deduced", cellsUnread = m.optJSONArray("cells_unread").ints(),
        leftOut = m.optJSONArray("left_out").strings(), cellsBalancing = m.optJSONArray("cells_balancing").ints(),
        states = m.optJSONArray("flags").objects().map { BatteryState(it.optStr("column"), it.optStr("word"), it.optInt("cell", -1).takeIf { cell -> cell >= 0 }) }.filter { it.word.isNotBlank() },
        serial = m.optStr("serial"), board = m.optStr("board"), chip = m.optStr("chip"), specification = m.optStr("specification"), bootVersion = m.optStr("boot_version"), commVersion = m.optStr("comm_version"), releaseDate = m.optStr("release_date"),
        sensors = m.optJSONArray("temperature_sensors").objects().mapNotNull { s ->
            val c = s.number("c")
            if (c == null || s.optStr("kind") !in setOf("bms", "cells", "mos", "ambient", "probe")) null else TemperatureSensor(s.optStr("kind"), s.optStr("label"), c, s.optStr("state"))
        },
        temperatureLowC = m.number("temperature_low_c"), temperatureHighC = m.number("temperature_high_c"),
        consolePort = m.whole("console_port")?.takeIf { it in 1..10 }, manufactureDate = m.optStr("manufacture_date"), batteryTime = m.optStr("battery_time"),
        manufacturerConfigured = m.optStr("manufacturer_source") == "configured",
        hardware = m.optJSONObject("hardware")?.let { h -> ModuleHardware(h.whole("year"), h.optStr("plant"), h.optStr("revision"), h.optStr("board"), h.optStr("part"), h.whole("cells_series")) },
    )

    private fun battery(r: JSONObject): SolarBatteryReading {
        val stack = r.optJSONArray("stack").objects().map(::module).filter { it.present }
        val said = stack.count { it.fullCapacityAh != null }
        val each = if (said < stack.size) sharedCapacity(stack) else null
        return SolarBatteryReading(
            manufacturer = r.optStr("manufacturer"), manufacturerDeduced = r.optStr("manufacturer_source") == "deduced",
            modules = r.optInt("modules"), model = r.optStr("model"), state = r.optStr("state"), voltageV = r.number("voltage_v"), currentA = r.number("current_a"),
            temperatureMinC = r.number("temperature_min_c"), temperatureMaxC = r.number("temperature_max_c"), cellMinV = r.number("cell_min_v"), cellMaxV = r.number("cell_max_v"),
            socPercent = r.whole("soc_percent"), alarm = r.optBoolean("alarm"), capacityAh = r.number("capacity_ah"), fullCapacityAh = if (each != null) each * stack.size else r.number("full_capacity_ah"),
            energyKwh = r.number("energy_kwh"), cycles = r.whole("cycles"), stack = stack, healthPercent = r.whole("health_percent"), fullEstimated = each != null,
            stackSays = stackSays(r.optJSONObject("bms_system")),
            details = SolarDetail.battery(r), absent = SolarDetail.absent(r), modulesAbsent = r.optInt("modules_absent"),
            mixNotes = r.optJSONArray("mix_notes").strings().filter { it in setOf("cells_mismatch", "family_mismatch", "master_older", "voltage_mismatch") },
            chemistry = r.optStr("chemistry").takeIf { it in setOf("lfp", "lto", "li-ion") } ?: "", nominalV = r.whole("nominal_v"),
            cellLimits = r.optJSONObject("cell_limits")?.let { l ->
                val v = listOf("low_alarm_v", "low_warn_v", "high_warn_v", "high_alarm_v").map { l.number(it) }
                if (v.any { it == null } || v[3]!! <= v[0]!!) null else PortCellLimits(v[0]!!, v[1]!!, v[2]!!, v[3]!!)
            },
            manufacturerConfigured = r.optStr("manufacturer_source") == "configured",
        )
    }
}

/** The wording of solar equipment, in plain Spanish. */
object SolarText {
    /** The counters of protections and errors: above zero they are worth a look (the same list the server tells a rise of). */
    val severeCounters: Set<String> = setOf(
        "lifealarm_times", "bat_ov_times", "bat_hv_times", "bat_uv_times", "input_ov_times", "pwr_ov_times", "pwr_hv_times", "pwr_uv_times", "coc_times", "coc2_times", "doc_times", "doc2_times",
        "sc_times", "cot_times", "dot_times", "bmicerr_times", "system_error_times",
    )
    private val acronyms = setOf("ov", "hv", "lv", "uv", "coc", "coc2", "doc", "doc2", "sc", "coca", "doca", "cot", "cut", "dot", "dut", "cht", "clt", "dht", "dlt", "ht", "lt", "slp", "rv", "bmicerr")

    /** "bat_ov_times" -> "Bat OV Times": the name as the battery's console prints it. */
    fun counterLabel(key: String): String = key.split("_").joinToString(" ") { word -> if (word in acronyms) word.uppercase() else word.replaceFirstChar { it.uppercase() } }

    /** The protection counters of a module that are above zero, as "Bat OV Times 755 · COC Times 1"; empty when there are none. */
    fun raisedCounters(counters: Map<String, Long>): String =
        counters.filter { it.key in severeCounters && it.value > 0 }.toSortedMap().entries.joinToString(" · ") { counterLabel(it.key) + " " + it.value }

    /** How new a model is, from the model a module reports: 1 the older ones, 2 the C, UP and US5000 models, 0 a model nobody knows. */
    fun generation(model: String): Int {
        val name = model.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
        return when {
            name in setOf("US2000", "US2000B", "US2000BPLUS", "US2000PLUS", "US2KBPL", "US3000") -> 1
            name in setOf("US2000C", "US3000C", "US5000", "US5000B", "UP2500", "UP5000") -> 2
            else -> 0
        }
    }

    /**
     * What the makers' manuals say about mixing models in a group: the master (module 1) is the newest model, from the 9th module on only the C, UP and US5000 models are accepted, and a 24 V model
     * (UP2500) does not share a group with 48 V ones. A warning (code to the modules it is about), never a block; a model nobody knows is not judged.
     */
    fun composition(stack: List<SolarModule>): List<Pair<String, List<Int>>> {
        val known = stack.filter { it.present && it.model.isNotBlank() }
        val out = mutableListOf<Pair<String, List<Int>>>()
        known.filter { it.number >= 9 && generation(it.model) == 1 }.map { it.number }.takeIf { it.isNotEmpty() }?.let { out += "beyond8" to it }
        val master = known.firstOrNull { it.number == 1 }
        if (master != null && generation(master.model) > 0) known.filter { it.number != 1 && generation(it.model) > generation(master.model) }.map { it.number }.takeIf { it.isNotEmpty() }?.let { out += "master" to it }
        val small = known.filter { it.model.uppercase().filter { c -> c in 'A'..'Z' || c in '0'..'9' } == "UP2500" }
        val big = known.filter { it !in small && generation(it.model) > 0 }
        if (small.isNotEmpty() && big.isNotEmpty()) out += "voltage" to small.map { it.number }
        return out
    }

    /** The warning of [composition] in words. */
    fun compositionText(code: String): String = when (code) {
        "beyond8" -> tr("A partir del 9.º módulo solo se admiten modelos C, UP y US5000; estos son modelos antiguos:")
        "master" -> tr("El maestro (módulo 1) debería ser el modelo más nuevo del grupo, pero hay un modelo más nuevo entre los esclavos:")
        else -> tr("Un modelo de 24 V (UP2500) no puede compartir grupo con modelos de 48 V:")
    }

    /** The cells (counted from 1, as a person counts them) the battery's console calls abnormal in its state of health. */
    fun abnormalCells(module: SolarModule): List<Int> = module.sohAbnormal.map { it + 1 }

    /** "3.312 V (celda 5, 14:02)"
: a cell extreme of the day as a line; the time is the phone's own clock. */
    fun reach(volts: Double, cell: Int, atMs: Long, cellWord: String): String =
        String.format(java.util.Locale.US, "%.3f V (%s %d, %s)", volts, cellWord, cell, java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(atMs)))

    fun mode(mode: String?) = when (mode) {
        "power_on" -> tr("Arrancando"); "standby" -> tr("En espera"); "line" -> tr("Con la red"); "battery" -> tr("Con la batería"); "fault" -> tr("Avería")
        "power_saving" -> tr("Ahorro de energía"); "shutdown" -> tr("Apagado"); else -> tr("Sin dato")
    }

    /** The finer mode the inverter reports, in words; "" when it says none. */
    fun reportedMode(mode: String) = when (mode) {
        "bypass" -> tr("Bypass"); "charging" -> tr("Cargando"); "hybrid" -> tr("Híbrido"); "eco" -> tr("Eco"); "battery_test" -> tr("Prueba de batería"); else -> ""
    }

    /** The name of a temperature sensor: what it measures and its label ("Celdas 1-5"). */
    fun sensorName(sensor: TemperatureSensor) = when (sensor.kind) {
        "bms" -> tr("Placa BMS"); "cells" -> tr("Celdas"); "mos" -> tr("MOS"); "ambient" -> tr("Ambiente"); else -> tr("Sonda")
    } + if (sensor.label.isNotBlank()) " ${sensor.label}" else ""

    /** The hardware the shared rules tell, as one line (only what is known). */
    fun hardware(h: ModuleHardware): String = listOfNotNull(
        h.year?.let { trf("año %s", it) }, h.plant.takeIf { it.isNotBlank() }?.let { trf("planta %s", it) }, h.revision.takeIf { it.isNotBlank() }?.let { trf("revisión %s", it) },
        h.board.takeIf { it.isNotBlank() }?.let { trf("placa %s", it) }, h.part.takeIf { it.isNotBlank() }?.let { trf("chip %s", it) }, h.cellsSeries?.let { trf("%s celdas en serie", it) },
    ).joinToString(" · ")

    /** What is wrong with the mix of a stack, in words. */
    fun mixNote(note: String) = when (note) {
        "cells_mismatch" -> tr("Módulos con distinto número de celdas en serie"); "family_mismatch" -> tr("Familias que no deben compartir pila")
        "master_older" -> tr("La maestra es más antigua que otro módulo"); else -> tr("Módulos de 24 V y 48 V juntos")
    }

    fun batteryState(state: String?) = when (state) { "charging" -> tr("Cargando"); "discharging" -> tr("Descargando"); "idle" -> tr("En reposo"); else -> tr("Sin dato") }

    /** The names of the models the server's catalogue lists (brands are the same in every language). An unknown model is its own identifier. */
    private val models = mapOf(
        "voltronic" to "Voltronic", "mpp-solar" to "MPP Solar", "axpert-vm-ii" to "Voltronic Axpert VM II", "axpert-vm-iii" to "Voltronic Axpert VM III",
        "axpert-mks" to "Voltronic Axpert MKS / MKS II", "axpert-mks-iv" to "Voltronic Axpert MKS IV / MKS V", "axpert-king" to "Voltronic Axpert King",
        "pip-ms" to "MPP Solar PIP MS / MSD / MSE / MSX", "pip-hs" to "MPP Solar PIP HS / HSE / LV", "pip-gk" to "MPP Solar PIP-GK / MK",
        "easun-isolar" to "EASun iSolar SMG II / SMH II", "must-ph18" to "Must PV18 / PH18", "revo-vm-iii" to "Revo VM III / Revo II",
        "infinisolar-v" to "MPP Solar InfiniSolar V", "lv5048-hybrid" to "MPP Solar LV5048 Hybrid / LV6048", "sungoldpower" to "SunGoldPower SPH / SPF",
        "pylontech-us2000" to "Pylontech US2000", "pylontech-us2000c" to "Pylontech US2000C", "pylontech-us2000b-plus" to "Pylontech US2000B Plus",
        "pylontech-us2kbpl" to "Pylontech US2KBPL", "pylontech-us3000" to "Pylontech US3000", "pylontech-us3000c" to "Pylontech US3000C",
        "pylontech-us5000" to "Pylontech US5000", "pylontech-up2500" to "Pylontech UP2500", "pylontech-up5000" to "Pylontech UP5000",
        "pylontech-force-l1" to "Pylontech Force L1", "pylontech-force-l2" to "Pylontech Force L2", "pytes-e-box" to "Pytes E-Box 48100R", "ant-bms" to "ANT-BMS",
    )
    private val antVariant = Regex("""^ant-bms-(\d{1,2})s-(\d{2,3})a${'$'}""")

    fun model(model: String): String {
        if (model == "other" || model.isEmpty()) return ""
        models[model]?.let { return it }
        antVariant.find(model)?.let { return "ANT-BMS ${it.groupValues[1].toInt()}S · ${it.groupValues[2].toInt()} A" }
        return model
    }

    /** A warning name of the inverter ("line_fail") as words. */
    fun warning(name: String) = name.replace('_', ' ')

    fun watts(value: Double?): String = when {
        value == null -> "—"
        Math.abs(value) >= 1000 -> String.format(Locale.US, "%.2f kW", value / 1000.0)
        else -> String.format(Locale.US, "%.0f W", value)
    }
    fun volts(value: Double?, digits: Int = 1): String = if (value == null) "—" else String.format(Locale.US, "%.${digits}f V", value)
    fun amps(value: Double?, digits: Int = 1): String = if (value == null) "—" else String.format(Locale.US, "%.${digits}f A", value)
    fun percent(value: Number?): String = if (value == null) "—" else "${Math.round(value.toDouble())} %"
    fun kwh(wattHours: Double): String = String.format(Locale.US, "%.1f kWh", wattHours / 1000.0)

    /** "hoy 1.2 kWh · este mes 30.0 kWh": only the periods that were said; null when none was. */
    fun periods(todayWh: Double?, monthWh: Double?, yearWh: Double?, totalWh: Double?): String? = listOfNotNull(
        todayWh?.let { trf("hoy %s", kwh(it)) }, monthWh?.let { trf("este mes %s", kwh(it)) }, yearWh?.let { trf("este año %s", kwh(it)) }, totalWh?.let { trf("en total %s", kwh(it)) },
    ).joinToString(" · ").ifEmpty { null }

    fun stackFigures(says: StackSays): String? = listOfNotNull(
        says.socPercent?.let { trf("estado de carga %s", percent(it)) }, says.healthPercent?.let { trf("salud %s", percent(it)) },
    ).joinToString(" · ").ifEmpty { null }

    private fun limit(v: Double?, a: Double?): String? = listOfNotNull(v?.let { volts(it) }, a?.let { amps(it) }).joinToString(", ").ifEmpty { null }

    fun stackLimits(says: StackSays): String? = listOfNotNull(
        limit(says.chargeVoltageV, says.chargeCurrentA)?.let { trf("al cargar %s", it) }, limit(says.dischargeVoltageV, says.dischargeCurrentA)?.let { trf("al descargar %s", it) },
    ).joinToString(" · ").ifEmpty { null }
    fun hertz(value: Double?): String = if (value == null) "—" else String.format(Locale.US, "%.1f Hz", value)
    fun celsius(value: Double?): String = if (value == null) "—" else String.format(Locale.US, "%.0f °C", value)
    fun ah(value: Double?): String = if (value == null) "—" else String.format(Locale.US, "%.1f Ah", value)
    fun cell(value: Double): String = String.format(Locale.US, "%.3f", value)

    /** What the batteries do as one short phrase: "Cargando · 340 W". */
    fun batteryFlow(watts: Double?): String = when {
        watts == null -> tr("Sin dato")
        watts > 20 -> trf("Cargando · %s", watts(watts))
        watts < -20 -> trf("Descargando · %s", watts(-watts))
        else -> tr("En reposo")
    }

    /** The spread between the highest and the lowest cell, in millivolts: the number that tells an unbalanced pack. */
    fun cellSpreadMv(cells: List<Double>): Int? = if (cells.size < 2) null else Math.round((cells.max() - cells.min()) * 1000.0).toInt()
}
