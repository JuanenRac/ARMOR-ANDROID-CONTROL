// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/model/EnergyAccounting.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the long-term energy accounting the server keeps (GET /api/v1/energy/subjects and /api/v1/energy/history): what a battery, an inverter or a grid meter took and gave per
// period, with the coverage of readings and where each figure comes from. Read only. A figure nobody reported is null and is written as a dash, never as zero. The same rules as Studio.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor.model

import es.electrohobby3d.armor.tr
import es.electrohobby3d.armor.trf
import org.json.JSONObject
import java.util.Locale

/** What has hours in the accounting: `kind` is battery, inverter or grid; `id` is `node/device[/module]` or the node of a grid meter. */
data class EnergySubject(val kind: String, val id: String, val name: String)

data class EnergyBucket(val start: String, val end: String, val coveragePct: Double, val partial: Boolean, val values: Map<String, Double?>)

data class EnergySeries(val from: String, val to: String, val coveragePct: Double, val partial: Boolean, val totals: Map<String, Double?>, val buckets: List<EnergyBucket>)

/** The answer of the server: the period asked for, and the one just before it when that was asked. */
data class EnergyAnswer(
    val kind: String, val subject: String, val step: String, val basis: Map<String, String>, val extras: Map<String, Double?>,
    val series: EnergySeries, val previous: EnergySeries?,
)

data class EnergyQuery(val kind: String, val subject: String, val step: String, val fromMs: Long, val toMs: Long, val compare: Boolean)

/** What the screen draws of a bar: the rectangles above and below the line of zero, in a drawing of the size asked. */
data class EnergySegment(val key: String, val color: Long, val value: Double, val y: Float, val height: Float)
data class EnergyBar(val bucket: EnergyBucket, val x: Float, val width: Float, val segments: List<EnergySegment>)
data class EnergyLayout(val zero: Float, val max: Double, val bars: List<EnergyBar>)

object EnergyParser {
    private fun values(o: JSONObject?): Map<String, Double?> {
        if (o == null) return emptyMap()
        val out = LinkedHashMap<String, Double?>()
        for (key in o.keys()) out[key] = if (o.isNull(key)) null else (o.opt(key) as? Number)?.toDouble()?.takeIf { it.isFinite() }
        return out
    }

    private fun series(o: JSONObject?): EnergySeries? {
        if (o == null) return null
        val list = o.optJSONArray("buckets") ?: return null
        val buckets = (0 until list.length()).mapNotNull { i ->
            val b = list.optJSONObject(i) ?: return@mapNotNull null
            val start = b.optString("start")
            if (start.isBlank()) null else EnergyBucket(start, b.optString("end"), b.optDouble("coverage_pct", 0.0), b.optBoolean("partial"), values(b.optJSONObject("values")))
        }
        return EnergySeries(o.optString("from"), o.optString("to"), o.optDouble("coverage_pct", 0.0), o.optBoolean("partial"), values(o.optJSONObject("totals")), buckets)
    }

    /** The subjects of the accounting, in the order the server gives them; one without a kind or an id is left out. */
    fun subjects(root: JSONObject): List<EnergySubject> {
        val list = root.optJSONArray("subjects") ?: return emptyList()
        return (0 until list.length()).mapNotNull { i ->
            val s = list.optJSONObject(i) ?: return@mapNotNull null
            val kind = s.optString("kind"); val id = s.optString("id")
            if (kind !in KINDS || id.isBlank()) null else EnergySubject(kind, id, s.optString("name"))
        }
    }

    /** The answer, or null when it has no period list (a server that answers something else). */
    fun answer(root: JSONObject): EnergyAnswer? {
        val kind = root.optString("kind")
        if (kind !in KINDS) return null
        val now = series(root) ?: return null
        val basis = root.optJSONObject("basis")?.let { b -> b.keys().asSequence().associateWith { b.optString(it) } } ?: emptyMap()
        return EnergyAnswer(kind, root.optString("subject"), root.optString("step"), basis, values(root.optJSONObject("extras")), now, series(root.optJSONObject("previous")))
    }

    val KINDS = listOf("battery", "inverter", "grid")
}

object EnergyMath {
    const val HOUR = 3_600_000L
    const val DAY = 24 * HOUR
    val STEPS = listOf("1h", "6h", "24h", "7d", "month")
    private val STEP_MS = mapOf("1h" to HOUR, "6h" to 6 * HOUR, "24h" to DAY, "7d" to 7 * DAY, "month" to 30 * DAY)

    /** The ranges that can be asked for, each with the step that suits it. */
    data class Range(val id: String, val ms: Long, val step: String)
    val RANGES = listOf(Range("1h", HOUR, "1h"), Range("6h", 6 * HOUR, "1h"), Range("24h", DAY, "1h"), Range("7d", 7 * DAY, "24h"), Range("30d", 30 * DAY, "24h"), Range("1y", 365 * DAY, "month"))

    /** The steps that give a range no more than the 2000 periods the server answers (and, for a short one, something to see). */
    fun stepsFor(range: Range): List<String> = STEPS.filter { step -> range.ms.toDouble() / STEP_MS.getValue(step) <= 1900 && (STEP_MS.getValue(step) <= range.ms || step == "1h") }

    /** The figures of each kind, with their unit, in the order they are shown. */
    val FIELDS: Map<String, List<Pair<String, String>>> = mapOf(
        "battery" to listOf("charge_wh" to "Wh", "discharge_wh" to "Wh", "charge_ah" to "Ah", "discharge_ah" to "Ah", "charge_s" to "s", "discharge_s" to "s", "idle_s" to "s", "soc_first" to "%", "soc_last" to "%",
            "voltage_min" to "V", "voltage_max" to "V", "current_min" to "A", "current_max" to "A", "temp_min" to "C", "temp_max" to "C", "delta_mv_min" to "mV", "delta_mv_max" to "mV"),
        "inverter" to listOf("pv_wh" to "Wh", "load_wh" to "Wh", "battery_charge_wh" to "Wh", "battery_discharge_wh" to "Wh", "grid_import_est_wh" to "Wh", "pv_counter_wh" to "Wh", "load_counter_wh" to "Wh",
            "pv_counter_gap_wh" to "Wh", "load_counter_gap_wh" to "Wh", "grid_present_s" to "s"),
        "grid" to listOf("import_wh" to "Wh", "export_wh" to "Wh", "estimated_s" to "s"),
    )
    val EXTRAS = listOf("round_trip_pct" to "%", "equivalent_cycles" to "n", "self_sufficiency_pct" to "%")

    /** What is stacked above the line (what came out of the subject) and below it (what went into it), with their colours. */
    val BARS: Map<String, Pair<List<Pair<String, Long>>, List<Pair<String, Long>>>> = mapOf(
        "battery" to (listOf("discharge_wh" to 0xFFFFB020) to listOf("charge_wh" to 0xFF5DF0C4)),
        "inverter" to (listOf("pv_wh" to 0xFFFFB020, "grid_import_est_wh" to 0xFF9B8CFF, "battery_discharge_wh" to 0xFF5DF0C4) to listOf("load_wh" to 0xFF00E5FF, "battery_charge_wh" to 0xFF2F9E83)),
        "grid" to (listOf("import_wh" to 0xFF9B8CFF) to listOf("export_wh" to 0xFFFFB020)),
    )

    /** A figure as a person reads it; a missing one is a dash. */
    fun format(value: Double?, unit: String): String {
        if (value == null || !value.isFinite()) return "–"
        return when (unit) {
            "Wh" -> if (Math.abs(value) >= 1000) String.format(Locale.US, if (Math.abs(value) >= 100_000) "%.0f kWh" else "%.2f kWh", value / 1000) else String.format(Locale.US, "%.0f Wh", value)
            "s" -> { val minutes = Math.round(value / 60).toInt(); String.format(Locale.US, "%d h %02d min", minutes / 60, minutes % 60) }
            "C" -> String.format(Locale.US, "%.1f °C", value)
            "n" -> String.format(Locale.US, "%.2f", value)
            "%" -> String.format(Locale.US, "%.1f %%", value)
            "V" -> String.format(Locale.US, "%.2f V", value)
            "mV" -> String.format(Locale.US, "%.0f mV", value)
            else -> String.format(Locale.US, "%.1f %s", value, unit)
        }
    }

    /** The change against the period before, in percent; null when either is missing or there was nothing before. */
    fun changePct(now: Double?, before: Double?): Int? = if (now != null && before != null && before != 0.0) Math.round((now - before) / Math.abs(before) * 100).toInt() else null

    /** The rectangles of the bars in a drawing of `width` by `height`: what a subject gave above the line, what it took below it. A figure that is missing or not above zero is not drawn. */
    fun layout(kind: String, buckets: List<EnergyBucket>, width: Float, height: Float): EnergyLayout {
        val (up, down) = BARS[kind] ?: return EnergyLayout(height / 2, 0.0, emptyList())
        fun sum(b: EnergyBucket, list: List<Pair<String, Long>>) = list.sumOf { (key) -> Math.max(0.0, b.values[key] ?: 0.0) }
        val top = buckets.maxOfOrNull { sum(it, up) }?.coerceAtLeast(0.0) ?: 0.0
        val bottom = buckets.maxOfOrNull { sum(it, down) }?.coerceAtLeast(0.0) ?: 0.0
        val span = top + bottom
        val scale = if (span > 0) height / span else 0.0
        val zero = if (span > 0) (top * scale).toFloat() else height / 2
        val slot = width / Math.max(1, buckets.size)
        val bars = buckets.mapIndexed { index, bucket ->
            val segments = mutableListOf<EnergySegment>()
            var above = zero.toDouble(); var below = zero.toDouble()
            for ((key, color) in up) { val v = Math.max(0.0, bucket.values[key] ?: 0.0); if (v > 0) { above -= v * scale; segments += EnergySegment(key, color, v, above.toFloat(), (v * scale).toFloat()) } }
            for ((key, color) in down) { val v = Math.max(0.0, bucket.values[key] ?: 0.0); if (v > 0) { segments += EnergySegment(key, color, v, below.toFloat(), (v * scale).toFloat()); below += v * scale } }
            EnergyBar(bucket, index * slot + slot * 0.1f, Math.max(1f, slot * 0.8f), segments)
        }
        return EnergyLayout(zero, Math.max(top, bottom), bars)
    }

    /**
     * The choices of the selector: for each kind that has subjects, its total, then the battery groups or inverters of the declared installation with what nobody owns (the server asks for them
     * as `@id` and `@unassigned`), then every source. Value is `kind:subject`. The same rules as Studio.
     */
    fun choices(subjects: List<EnergySubject>, topology: EnergyTopologyView? = null): List<Triple<String, String, String>> = EnergyParser.KINDS.flatMap { kind ->
        val own = subjects.filter { it.kind == kind }
        val places = when (kind) {
            "battery" -> topology?.groups?.map { it.id }
            "inverter" -> topology?.inverters?.map { it.id }
            else -> null
        }.orEmpty()
        val declared = if (places.isEmpty()) emptyList() else (places + "unassigned").map { Triple("$kind:@$it", kind, "@$it") }
        if (own.isEmpty()) emptyList()
        else listOf(Triple("$kind:total", kind, "total")) + declared + own.map { Triple("$kind:${it.id}", kind, it.id) }
    }

    /** What a choice is called: a total, what nobody owns, a declared group or inverter by its name, or a source by its name (its id when it has none). */
    fun choiceLabel(kind: String, subject: String, subjects: List<EnergySubject>, topology: EnergyTopologyView?): String = when {
        subject == "total" -> totalLabel(kind)
        subject == "@unassigned" -> if (kind == "battery") tr("Baterías sin asignar") else tr("Inversores sin asignar")
        subject.startsWith("@") -> subject.drop(1).let { id ->
            if (kind == "battery") trf("Grupo: %s", topology?.groupName(id) ?: id) else trf("Inversor: %s", topology?.inverterName(id) ?: id)
        }
        else -> subjects.firstOrNull { it.kind == kind && it.id == subject }?.name?.takeIf { it.isNotBlank() } ?: subject
    }

    fun fieldLabel(key: String): String = when (key) {
        "charge_wh" -> tr("Energía cargada"); "discharge_wh" -> tr("Energía descargada"); "charge_ah" -> tr("Carga recibida"); "discharge_ah" -> tr("Carga entregada")
        "charge_s" -> tr("Tiempo cargando"); "discharge_s" -> tr("Tiempo descargando"); "idle_s" -> tr("Tiempo en reposo")
        "soc_first" -> tr("Estado de carga al inicio"); "soc_last" -> tr("Estado de carga al final")
        "voltage_min" -> tr("Tensión mínima"); "voltage_max" -> tr("Tensión máxima"); "current_min" -> tr("Corriente mínima"); "current_max" -> tr("Corriente máxima")
        "temp_min" -> tr("Temperatura mínima"); "temp_max" -> tr("Temperatura máxima"); "delta_mv_min" -> tr("Menor desequilibrio de celdas"); "delta_mv_max" -> tr("Mayor desequilibrio de celdas")
        "pv_wh" -> tr("De los paneles"); "load_wh" -> tr("A la casa"); "battery_charge_wh" -> tr("A la batería"); "battery_discharge_wh" -> tr("De la batería"); "grid_import_est_wh" -> tr("De la red")
        "pv_counter_wh" -> tr("Paneles, según el contador"); "load_counter_wh" -> tr("Casa, según el contador")
        "pv_counter_gap_wh" -> tr("Paneles, contado durante un silencio"); "load_counter_gap_wh" -> tr("Casa, contado durante un silencio"); "grid_present_s" -> tr("Tiempo con red presente")
        "import_wh" -> tr("Comprado a la red"); "export_wh" -> tr("Vertido a la red"); "estimated_s" -> tr("Tiempo con potencia estimada")
        "round_trip_pct" -> tr("Rendimiento de ida y vuelta"); "equivalent_cycles" -> tr("Ciclos completos equivalentes"); "self_sufficiency_pct" -> tr("Cubierto sin la red")
        else -> key
    }

    fun basisLabel(basis: String?): String? = when (basis) {
        "integrated" -> tr("sumado de las lecturas"); "device_counter" -> tr("contador del propio equipo"); "estimated" -> tr("estimado"); else -> null
    }

    fun rangeLabel(id: String): String = when (id) {
        "1h" -> tr("Última hora"); "6h" -> tr("Últimas 6 horas"); "24h" -> tr("Últimas 24 horas"); "7d" -> tr("Últimos 7 días"); "30d" -> tr("Últimos 30 días"); else -> tr("Último año")
    }

    fun stepLabel(id: String): String = when (id) {
        "1h" -> tr("Por hora"); "6h" -> tr("Cada 6 horas"); "24h" -> tr("Por día"); "7d" -> tr("Por semana"); else -> tr("Por mes")
    }

    fun totalLabel(kind: String): String = when (kind) {
        "battery" -> tr("Todos los packs de baterías"); "inverter" -> tr("Todos los inversores"); else -> tr("Todos los contadores de red")
    }
}
