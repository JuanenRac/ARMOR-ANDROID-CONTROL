// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/EnergyScreens.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the energy accounting inside the Solar screen: what a battery, an inverter or a grid meter took and gave, period by period, against the period before, with how much of it
// readings covered and where each figure comes from. Read only; it is asked of the server only while its section is open.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import es.electrohobby3d.armor.model.EnergyAnswer
import es.electrohobby3d.armor.model.EnergyMath
import es.electrohobby3d.armor.model.EnergyQuery
import es.electrohobby3d.armor.model.EnergySubject
import es.electrohobby3d.armor.model.EnergyTopologyView
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** What the section asks of the server: the subjects of the accounting, the answer to a question and the declared installation; null when it could not be read. */
class EnergyLoaders(val subjects: suspend () -> List<EnergySubject>?, val history: suspend (EnergyQuery) -> EnergyAnswer?, val topology: suspend () -> EnergyTopologyView? = { null })

@Composable
internal fun EnergyAccountingSection(loaders: EnergyLoaders) {
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Foldable("energy-accounting", tr("Contabilidad de energía"), default = false) { EnergyBody(loaders) }
        }
    }
}

/** The name of a period: the day and hour for the short steps, the day for the long ones. */
internal fun energyPeriodLabel(start: String, step: String): String = try {
    val at = OffsetDateTime.parse(start).atZoneSameInstant(ZoneId.systemDefault())
    at.format(DateTimeFormatter.ofPattern(if (step == "1h" || step == "6h") "dd/MM HH:mm" else if (step == "month") "MM/yyyy" else "dd/MM"))
} catch (_: java.time.format.DateTimeParseException) { start }

@Composable
private fun EnergyBody(loaders: EnergyLoaders) {
    var subjects by remember { mutableStateOf<List<EnergySubject>?>(null) }
    var unavailable by remember { mutableStateOf(false) }
    var topology by remember { mutableStateOf<EnergyTopologyView?>(null) }
    // an older server has no installation to declare: the sources are still offered
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(attempt) { val read = loaders.subjects(); if (read == null) unavailable = true else { unavailable = false; topology = loaders.topology(); subjects = read } }
    val choices = EnergyMath.choices(subjects.orEmpty(), topology)
    var selected by rememberSaveable { mutableStateOf("") }
    var rangeId by rememberSaveable { mutableStateOf("24h") }
    var stepId by rememberSaveable { mutableStateOf("") }
    var compare by rememberSaveable { mutableStateOf(true) }
    val range = EnergyMath.RANGES.first { it.id == rangeId }
    val steps = EnergyMath.stepsFor(range)
    val step = if (stepId in steps) stepId else range.step
    val current = choices.firstOrNull { it.first == selected } ?: choices.firstOrNull()
    // a new selection starts empty: the figures of the last one are not shown under it
    var answer by remember(current?.first, rangeId, step, compare) { mutableStateOf<EnergyAnswer?>(null) }
    var failed by remember(current?.first, rangeId, step, compare) { mutableStateOf(false) }
    LaunchedEffect(current?.first, rangeId, step, compare, attempt) {
        if (current == null) return@LaunchedEffect
        failed = false
        val now = System.currentTimeMillis()
        val read = loaders.history(EnergyQuery(current.second, current.third, step, now - range.ms, now, compare))
        if (read == null) { answer = null; failed = true } else answer = read
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Lo que se tomó y se entregó, hora a hora, según lo registró el servidor. No es un contador de facturación: cada cifra dice de dónde sale y un silencio queda como hueco."), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
        if (unavailable || failed) androidx.compose.material3.OutlinedButton(onClick = { attempt += 1 }) { Text(tr("Reintentar")) }
        when {
            unavailable -> Text(tr("El servidor no responde a la contabilidad de energía. Un servidor anterior no la tiene."), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Amber)
            subjects == null -> Text(tr("Leyendo…"), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
            choices.isEmpty() -> Text(tr("Aún no se ha registrado nada. Empieza con las primeras lecturas reales."), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
            else -> {
                Text(tr("Qué"), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
                Chips(choices.map { (value, kind, subject) -> value to EnergyMath.choiceLabel(kind, subject, subjects.orEmpty(), topology) }, current?.first.orEmpty()) { selected = it }
                Text(tr("Intervalo"), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
                Chips(EnergyMath.RANGES.map { it.id to EnergyMath.rangeLabel(it.id) }, rangeId) { rangeId = it; stepId = "" }
                Text(tr("Paso"), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
                Chips(steps.map { it to EnergyMath.stepLabel(it) }, step) { stepId = it }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(checked = compare, onCheckedChange = { compare = it })
                    Text(tr("Comparar con el periodo anterior"), style = MaterialTheme.typography.bodySmall)
                }
                when {
                    failed -> Text(tr("El servidor no respondió a esta consulta. Prueba un intervalo más corto o un paso mayor."), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Amber)
                    answer == null -> Text(tr("Leyendo…"), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
                    else -> EnergyResult(answer!!)
                }
            }
        }
    }
}

@Composable
private fun Chips(items: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { (value, label) -> FilterChip(selected = value == selected, onClick = { onPick(value) }, label = { Text(label) }) }
    }
}

@Composable
private fun EnergyResult(answer: EnergyAnswer) {
    val series = answer.series
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(tr("Cubierto por lecturas") + ": " + String.format(java.util.Locale.US, "%.0f %%", series.coveragePct), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
        if (series.partial) Text(tr("Parcial: lo que falta no está en las sumas."), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Amber)
        if (series.buckets.isNotEmpty()) {
            val description = tr("Lo entregado (sobre la línea) y lo tomado (debajo) en cada periodo")
            Canvas(Modifier.fillMaxWidth().height(160.dp).border(1.dp, ArmorColors.Outline, RoundedCornerShape(8.dp)).semantics { contentDescription = description }) {
                val layout = EnergyMath.layout(answer.kind, series.buckets, size.width, size.height)
                drawLine(ArmorColors.Outline, Offset(0f, layout.zero), Offset(size.width, layout.zero), 1f)
                layout.bars.forEach { bar -> bar.segments.forEach { s -> drawRect(Color(s.color), Offset(bar.x, s.y), Size(bar.width, s.height)) } }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(energyPeriodLabel(series.buckets.first().start, answer.step), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
                Text(energyPeriodLabel(series.buckets.last().start, answer.step), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
            }
            val (up, down) = EnergyMath.BARS.getValue(answer.kind)
            (up + down).forEach { (key, color) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(10.dp).background(Color(color)))
                    Text(EnergyMath.fieldLabel(key), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
                }
            }
        }
        if (answer.kind == "inverter") Text(tr("El inversor no informa de la potencia de red: su consumo de red es una estimación y lo vertido a la red solo se conoce por un contador de red."), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
        val rows = (EnergyMath.FIELDS.getValue(answer.kind).map { (key, unit) -> Triple(key, unit, series.totals[key] to answer.previous?.totals?.get(key)) } +
            EnergyMath.EXTRAS.map { (key, unit) -> Triple(key, unit, answer.extras[key] to null) }).filter { (_, _, pair) -> pair.first != null || pair.second != null }
        rows.forEach { (key, unit, pair) ->
            Column(Modifier.fillMaxWidth()) {
                Text(EnergyMath.fieldLabel(key), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(EnergyMath.format(pair.first, unit), fontWeight = FontWeight.SemiBold)
                    if (answer.previous != null && pair.second != null) {
                        Text(tr("Periodo anterior") + " " + EnergyMath.format(pair.second, unit), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
                        EnergyMath.changePct(pair.first, pair.second)?.let { Text(String.format(java.util.Locale.US, "%+d %%", it), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted) }
                    }
                }
                EnergyMath.basisLabel(answer.basis[key])?.let { Text(tr("Origen del dato") + ": " + it, style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted) }
            }
        }
    }
}
