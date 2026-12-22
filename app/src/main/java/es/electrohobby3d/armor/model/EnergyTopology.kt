// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/model/EnergyTopology.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the installation of the energy accounting as the server keeps it (GET /api/v1/energy/topology and /topology/check): battery groups, inverters and their paths, what is heard and
// nobody owns, and what the inverters say of their battery against their groups. Read only: it is changed in Studio.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor.model

import es.electrohobby3d.armor.tr
import org.json.JSONArray
import org.json.JSONObject

/** A source in a place: `node/device`, or `node/device/module` for one module of a stack, with the serial number followed if the equipment moves. */
data class TopologyMember(val source: String, val serial: String)
data class TopologyGroup(val id: String, val name: String, val inverters: List<String>, val members: List<TopologyMember>)
/** The paths by which one machine is heard, the principal first; [prefer] names the path that answers for a magnitude (pv, load, battery, grid) instead of the first. */
data class TopologyInverter(val id: String, val name: String, val paths: List<TopologyMember>, val prefer: Map<String, String>)
data class TopologySource(val kind: String, val source: String, val name: String, val serial: String)
data class TopologyWarning(val code: String, val kind: String, val source: String, val was: String)

data class EnergyTopologyView(
    /** Since when the latest saved installation counts; "" when nothing was declared. */
    val effectiveFrom: String, val groups: List<TopologyGroup>, val inverters: List<TopologyInverter>, val sources: List<TopologySource>, val warnings: List<TopologyWarning>,
) {
    /** "name · source", or the source alone when it has no name. */
    fun nameOf(kind: String, source: String): String = sources.firstOrNull { it.kind == kind && it.source == source }?.name?.takeIf { it.isNotBlank() }?.let { "$it · $source" } ?: source

    fun groupName(id: String): String = groups.firstOrNull { it.id == id }?.name ?: id
    fun inverterName(id: String): String = inverters.firstOrNull { it.id == id }?.name ?: id

    /** What is heard and in no place; a module of a stack that has a place as a whole is not offered on its own (the same rule as Studio). */
    fun loose(): List<TopologySource> {
        val batteries = groups.flatMap { g -> g.members.map { it.source } }.toSet()
        val paths = inverters.flatMap { i -> i.paths.map { it.source } }.toSet()
        return sources.filter { s ->
            if (s.kind == "battery") s.source !in batteries && !(s.source.split("/").size == 3 && s.source.substringBeforeLast("/") in batteries) else s.source !in paths
        }
    }
}

data class EnergyCheck(
    val groups: List<String>, val inverters: List<String>, val hoursCompared: Int, val groupChargeWh: Double, val inverterChargeWh: Double,
    val groupDischargeWh: Double, val inverterDischargeWh: Double, val verdict: String,
)
data class EnergyPathCheck(val inverter: String, val hoursCompared: Int, val hoursDisagree: Int)
data class EnergyCheckAnswer(val checks: List<EnergyCheck>, val paths: List<EnergyPathCheck>)

object EnergyTopologyParser {
    private fun JSONArray?.objects(): List<JSONObject> = buildList { if (this@objects != null) for (i in 0 until length()) optJSONObject(i)?.let(::add) }
    private fun JSONArray?.texts(): List<String> = buildList { if (this@texts != null) for (i in 0 until length()) optString(i).takeIf { it.isNotBlank() }?.let(::add) }
    private fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key)
    private fun members(list: JSONArray?) = list.objects().mapNotNull { m -> m.text("source").takeIf { it.isNotBlank() }?.let { TopologyMember(it, m.text("serial")) } }

    /** The installation, or null when the answer has no topology (a server that answers something else). */
    fun view(root: JSONObject): EnergyTopologyView? {
        val topology = root.optJSONObject("topology") ?: return null
        return EnergyTopologyView(
            effectiveFrom = root.text("effective_from"),
            groups = topology.optJSONArray("groups").objects().map { g -> TopologyGroup(g.text("id"), g.text("name").ifBlank { g.text("id") }, g.optJSONArray("inverters").texts(), members(g.optJSONArray("members"))) },
            inverters = topology.optJSONArray("inverters").objects().map { i ->
                val prefer = i.optJSONObject("prefer")
                TopologyInverter(i.text("id"), i.text("name").ifBlank { i.text("id") }, members(i.optJSONArray("paths")),
                    if (prefer == null) emptyMap() else prefer.keys().asSequence().associateWith { prefer.text(it) }.filterValues { it.isNotBlank() })
            },
            sources = root.optJSONArray("sources").objects().map { TopologySource(it.text("kind"), it.text("source"), it.text("name"), it.text("serial")) }.filter { it.source.isNotBlank() },
            warnings = root.optJSONArray("warnings").objects().map { TopologyWarning(it.text("code"), it.text("kind"), it.text("source"), it.text("was")) }.filter { it.source.isNotBlank() },
        )
    }

    fun check(root: JSONObject): EnergyCheckAnswer? {
        if (root.optJSONArray("checks") == null) return null
        return EnergyCheckAnswer(
            root.optJSONArray("checks").objects().map { c ->
                EnergyCheck(c.optJSONArray("groups").texts(), c.optJSONArray("inverters").texts(), c.optInt("hours_compared"), c.optDouble("group_charge_wh", 0.0), c.optDouble("inverter_charge_wh", 0.0),
                    c.optDouble("group_discharge_wh", 0.0), c.optDouble("inverter_discharge_wh", 0.0), c.text("verdict"))
            },
            root.optJSONArray("paths").objects().map { EnergyPathCheck(it.text("inverter"), it.optInt("hours_compared"), it.optInt("hours_disagree")) },
        )
    }

    fun warningText(code: String): String = when (code) {
        "unassigned" -> tr("Detectada y sin asignar"); "serial_changed" -> tr("En este sitio hay otro número de serie"); "moved" -> tr("Cambió de puerto (se le sigue)")
        "silent" -> tr("Declarada y callada hace más de una hora"); else -> code
    }

    fun magnitudeText(magnitude: String): String = when (magnitude) {
        "pv" -> tr("Camino para los paneles"); "load" -> tr("Camino para la casa"); "battery" -> tr("Camino para la batería"); "grid" -> tr("Camino para la red"); else -> magnitude
    }

    fun verdictText(verdict: String): String = when (verdict) {
        "ok" -> tr("cuadra"); "mismatch" -> tr("no cuadra: revise la asignación"); else -> tr("faltan horas completas")
    }
}
