// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/SolarScreens.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the Solar screen: the sums, then every inverter and battery with its numbers; every cell of every battery, its state in words and colour.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.electrohobby3d.armor.model.SolarSupply
import es.electrohobby3d.armor.model.SolarDetail
import es.electrohobby3d.armor.model.CellLevel
import es.electrohobby3d.armor.model.LoggedEvent
import es.electrohobby3d.armor.model.ModuleView
import es.electrohobby3d.armor.model.SolarCells
import es.electrohobby3d.armor.model.SolarBatteryReading
import es.electrohobby3d.armor.model.SolarDevice
import es.electrohobby3d.armor.model.SolarInverterReading
import es.electrohobby3d.armor.model.SolarOverview
import es.electrohobby3d.armor.model.SolarText
import es.electrohobby3d.armor.model.SolarTotals
import es.electrohobby3d.armor.model.SolarViewSettings
import es.electrohobby3d.armor.model.NetworkOverview

private fun socColor(percent: Int?) = when { percent == null -> ArmorColors.Muted; percent < 20 -> ArmorColors.Alert; percent < 40 -> ArmorColors.Amber; else -> ArmorColors.Ok }

/** The summary line the Status screen shows under the Solar tile: "2.40 kW de sol · 1.18 kW de consumo". */
fun solarSummary(totals: SolarTotals): String =
    if (totals.inverters == 0) trf("Baterías: %s", SolarText.batteryFlow(totals.batteryW))
    else trf("%s de sol · %s de consumo", SolarText.watts(totals.pvW), SolarText.watts(totals.loadW))

@Composable
fun SolarScreen(overview: SolarOverview?, network: NetworkOverview? = null, onScanNetwork: () -> Unit = {}, scanning: Boolean = false, history: HistoryLoader? = null, refused: List<es.electrohobby3d.armor.model.RefusedBattery> = emptyList(), extras: es.electrohobby3d.armor.model.SolarExtras? = null, energy: EnergyLoaders? = null, topology: TopologyLoaders? = null) {
    val watchContext = androidx.compose.ui.platform.LocalContext.current
    // the very short view of the watch follows what this screen reads, only while the option of the watch is on
    androidx.compose.runtime.LaunchedEffect(overview) { overview?.let { WatchRelay.onSolar(watchContext, it) } }
    val data = overview ?: SolarOverview()
    val settings = rememberSolarViewSettings()
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
        item { NodeFinderPanel(network, data.devices.map { it.nodeId } + data.waiting.map { it.nodeId }, onScanNetwork, scanning) }
        item {
            Text(
                when {
                    overview == null -> tr("Buscando datos…")
                    data.devices.isEmpty() -> tr("Sin equipos leyendo")
                    data.totals.stale > 0 -> trf("%s sin señal de %s", data.totals.stale, data.devices.size)
                    else -> trf("%s equipos en línea", data.devices.size)
                },
                style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted,
            )
        }
        refused.forEach { stack ->
            item {
                Text(
                    trf("El servidor rechaza las lecturas que envía %s, así que lo que se ve de él está atrasado o falta. Motivo: %s. Comprueba que el servidor está al día.", stack.name, stack.reason),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
                )
            }
        }
        extras?.dongle?.let { es.electrohobby3d.armor.model.SolarExtraParser.dongleText(it) }?.let { text ->
            item { Text(tr("Lector del dongle Wi-Fi") + ": " + text, style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted) }
        }
        if (data.isEmpty) item { EmptySolar() }
        if (data.devices.isNotEmpty()) item { TotalsPanel(data.totals) }
        if (data.devices.any { it.inverter != null }) item(key = "inverter-summary") { InverterSummary(data.devices) }
        if (energy != null) item(key = "energy-accounting") { EnergyAccountingSection(energy) }
        if (topology != null) item(key = "energy-topology") { EnergyTopologySection(topology) }
        val silenced = extras?.silenced.orEmpty()
        if (silenced.isNotEmpty()) item(key = "silenced") { SilencedList(silenced, data.devices) }
        // The state of all the batteries at a glance (the ones that are reporting).
        val banks = data.devices.filter { !it.stale }.mapNotNull { device -> device.battery?.let { SolarCells.bank(device.model, it, settings) } }
        if (banks.isNotEmpty()) item { BankSummary(banks.maxOf { it.level }, banks.sumOf { it.modules.size }, banks.sumOf { it.faultModules }, banks.sumOf { it.warnModules }, settings) }
        val batteries = data.devices.filter { it.battery != null && !it.example }
        if (history != null && batteries.isNotEmpty()) item(key = "bank-charts") { BankCharts(batteries, history, settings) }
        items(data.devices, key = { "${it.nodeId}/${it.device}" }) { device ->
            if (device.inverter != null) InverterCard(device, device.inverter, history) else if (device.battery != null) BatteryCard(device, device.battery, settings, history, extras?.fullCharges?.get("${device.nodeId}/${device.device}").orEmpty(), extras?.silenced?.map { it.id }?.toSet().orEmpty())
        }
        if (data.waiting.isNotEmpty()) {
            item { Text(tr("Esperando datos"), style = MaterialTheme.typography.titleMedium, color = ArmorColors.Muted) }
            items(data.waiting, key = { "w-${it.nodeId}/${it.device}" }) { waiting ->
                Panel(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconBadge(if (waiting.kind == "inverter") Icons.Filled.Bolt else Icons.Filled.BatteryStd, ArmorColors.Muted, size = 40.dp)
                        Column(Modifier.weight(1f)) {
                            Text(waiting.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(trf("%s · nodo %s", SolarText.model(waiting.model).ifBlank { if (waiting.kind == "inverter") tr("Inversor") else tr("Batería") }, waiting.nodeId), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
                        }
                        Text(tr("sin lecturas"), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Amber)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptySolar() {
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(Icons.Filled.WbSunny, ArmorColors.Muted, size = 64.dp)
            Text(tr("Aún no hay equipos solares"), style = MaterialTheme.typography.titleMedium)
            Text(tr("Los inversores y las baterías se añaden desde Studio, y un nodo solar los lee y envía sus datos aquí."), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun TotalsPanel(totals: SolarTotals) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (totals.inverters > 0) {
                Tile(Icons.Filled.WbSunny, SolarText.watts(totals.pvW), tr("Sol"), ArmorColors.Amber, Modifier.weight(1f))
                Tile(Icons.Filled.Home, SolarText.watts(totals.loadW), tr("Consumo"), ArmorColors.Cyan, Modifier.weight(1f))
            }
        }
        val soc = totals.socPercent
        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconBadge(if ((totals.batteryW ?: 0.0) > 20) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd, socColor(soc), size = 40.dp)
                    Column(Modifier.weight(1f)) {
                        Text(tr("Baterías"), fontWeight = FontWeight.SemiBold)
                        Text(SolarText.batteryFlow(totals.batteryW), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
                    }
                    Text(SolarText.percent(soc), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = socColor(soc))
                }
                if (soc != null) LinearProgressIndicator(progress = { soc.coerceIn(0, 100) / 100f }, Modifier.fillMaxWidth().height(8.dp), color = socColor(soc), trackColor = ArmorColors.Outline)
                if (totals.capacityAh != null || totals.energyKwh != null) {
                    Text(
                        listOfNotNull(
                            totals.capacityAh?.let { capacity -> (if (totals.fullEstimated) "≈ " else "") + (totals.fullCapacityAh?.let { full -> trf("%s de %s", SolarText.ah(capacity), SolarText.ah(full)) } ?: SolarText.ah(capacity)) },
                            totals.energyKwh?.let { String.format(java.util.Locale.US, tr("%.2f kWh guardados"), it) },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted,
                    )
                }
            }
        }
        if (totals.inverters > 0) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(if (totals.gridPresent) Icons.Filled.Power else Icons.Filled.PowerOff, null, tint = if (totals.gridPresent) ArmorColors.Ok else ArmorColors.Amber, modifier = Modifier.size(18.dp))
            Text(if (totals.gridPresent) tr("Hay red eléctrica") else tr("Sin red eléctrica"), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
            if (totals.mode != null) Text("· ${SolarText.mode(totals.mode)}", style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
        }
    }
}

/** Every inverter at a glance: the mode it reports, its output and each panel field. Display only. */
@Composable
private fun InverterSummary(devices: List<SolarDevice>) {
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            devices.forEach { device ->
                val r = device.inverter ?: return@forEach
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(device.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(SolarText.mode(r.mode), style = MaterialTheme.typography.bodySmall, color = if (r.mode == "fault") ArmorColors.Alert else ArmorColors.Muted)
                    Marks(device)
                }
                if (r.reportedMode.isNotBlank()) ReportedModeLine(r.reportedMode)
                Line(tr("Salida AC"), if (SolarSupply.hasAcSide(r)) "${SolarText.volts(r.outV)} · ${SolarText.amps(r.outA)} · ${SolarText.hertz(r.outHz)}" else "—")
                SolarSupply.pvFields(r).forEach { field -> Line(trf("Campo FV %s", field.field), "${SolarText.volts(field.volts)} · ${SolarText.amps(field.amps)}") }
            }
        }
    }
}

/** The finer mode the inverter reports; bypass stands out. */
@Composable
private fun ReportedModeLine(mode: String) {
    Line(tr("Modo que informa"), SolarText.reportedMode(mode), if (mode == "bypass") ArmorColors.Amber else ArmorColors.Text)
}

@Composable
private fun BankSummary(level: CellLevel, modules: Int, faults: Int, warnings: Int, settings: SolarViewSettings) {
    Panel(Modifier.fillMaxWidth(), tint = if (level == CellLevel.OK) null else levelColor(level)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Estado de las baterías"), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                LevelChip(level, false, settings)
            }
            StatGrid(listOf(
                Stat(tr("Módulos"), modules.toString()),
                Stat(tr("Con fallo"), faults.toString(), if (faults > 0) ArmorColors.Alert else ArmorColors.Text),
                Stat(tr("Con aviso"), warnings.toString(), if (warnings > 0) ArmorColors.Amber else ArmorColors.Text),
            ))
        }
    }
}

@Composable
private fun Tile(icon: ImageVector, value: String, label: String, tint: Color, modifier: Modifier = Modifier) {
    Panel(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            IconBadge(icon, tint, size = 40.dp)
            Text(value, fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp, maxLines = 1)
            Text(label, style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
        }
    }
}

/** The small marks a card can carry: no signal, or an example reading made by the server. */
@Composable
private fun Marks(device: SolarDevice) {
    if (device.example) Text(tr("EJEMPLO"), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Amber)
    if (device.stale) Text(tr("SIN SEÑAL"), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Alert)
}

@Composable
private fun Line(label: String, value: String, color: Color = ArmorColors.Text) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = color, textAlign = TextAlign.End)
    }
}

/** A row of the details: a long value wraps below its label instead of pushing it out. */
@Composable
private fun DetailLine(label: String, value: String, warn: Boolean) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = if (warn) ArmorColors.Amber else ArmorColors.Text)
    }
}

@Composable
private fun InverterCard(device: SolarDevice, r: SolarInverterReading, history: HistoryLoader?) {
    val fault = r.mode == "fault" || r.warnings.isNotEmpty()
    val tint = if (device.stale) ArmorColors.Muted else if (r.mode == "fault") ArmorColors.Alert else if (r.warnings.isNotEmpty() || r.mode == "battery") ArmorColors.Amber else null
    Panel(Modifier.fillMaxWidth(), tint = tint) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBadge(Icons.Filled.Bolt, if (device.stale) ArmorColors.Muted else tint ?: ArmorColors.Cyan, size = 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(device.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${SolarText.mode(r.mode)}${SolarText.model(device.model).let { if (it.isBlank()) "" else " · ${it}" }}", style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
                }
                Column(horizontalAlignment = Alignment.End) { Marks(device) }
            }
            if (r.manufacturer.isNotBlank()) Line(tr("Fabricante"), makerText(r.manufacturer, r.manufacturerDeduced, r.manufacturerConfigured))
            val ac = SolarSupply.hasAcSide(r)
            Line(tr("La casa se alimenta de"), SolarSupply.text(SolarSupply.house(r, device.stale)))
            Line(tr("Prioridad de la fuente de salida"), SolarDetail.choice(r.outputPriority.ifEmpty { null }) ?: "—")
            if (r.reportedMode.isNotBlank()) ReportedModeLine(r.reportedMode)
            Line(tr("Entrada de red"), if (ac) "${SolarText.volts(r.gridV)} · ${SolarText.amps(r.gridA)} · ${SolarText.watts(r.gridW)} · ${SolarText.hertz(r.gridHz)}" else "—")
            if (r.gridDirection.isNotBlank()) Line(tr("Sentido de la red"), gridDirectionText(r.gridDirection))
            r.phases.forEach { phase -> Line(trf("Fase %s", phase.number), "${SolarText.volts(phase.voltageV)} · ${SolarText.amps(phase.currentA)}${phase.va?.let { " · ${it.toInt()} VA" } ?: ""}") }
            Line(tr("Salida AC"), if (ac) "${SolarText.volts(r.outV)} · ${SolarText.amps(r.outA)} · ${SolarText.hertz(r.outHz)}" else "—")
            Line(tr("Consumo"), "${SolarText.watts(r.outW)} · ${SolarText.percent(r.loadPercent)}")
            SolarSupply.pvFields(r).forEach { field ->
                Line(trf("Campo FV %s", field.field), "${SolarText.volts(field.volts)} · ${SolarText.amps(field.amps)}${if (r.pvACalculated) " (" + tr("calculada") + ")" else ""} · ${SolarText.watts(field.watts)}")
            }
            Line(tr("Total FV"), SolarText.watts(r.pvW))
            Line(tr("Energía solar de hoy"), r.energy?.pvTodayWh?.let { String.format(java.util.Locale.US, "%.2f kWh", it / 1000) } ?: "—")
            Line(tr("Batería"), "${SolarText.percent(r.batteryPercent)} · ${SolarText.volts(r.batteryV, 2)} · ${SolarText.amps(r.batteryA)}${r.batteryW?.let { " · " + SolarText.watts(it) } ?: ""}", socColor(r.batteryPercent?.toInt()))
            if (r.notReported.isNotEmpty()) Line(tr("No lo da el equipo"), r.notReported.joinToString(", "))
            Line(tr("Temperatura"), SolarText.celsius(r.heatsinkC))
            r.energy?.let { e ->
                SolarText.periods(e.pvTodayWh, e.pvMonthWh, e.pvYearWh, e.pvTotalWh)?.let { Line(tr("Energía de los paneles"), it) }
                SolarText.periods(e.loadTodayWh, e.loadMonthWh, e.loadYearWh, e.loadTotalWh)?.let { Line(tr("Energía consumida"), it) }
            }
            if (r.units.isNotEmpty()) {
                Line(tr("Sistema en paralelo"), trf("%s unidades", r.units.size) + "${r.totalOutW?.let { " · ${SolarText.watts(it)}" } ?: ""}")
                r.units.forEach { unit ->
                    Line(trf("Unidad %s", unit.unit + 1), "${SolarText.mode(unit.mode)}${if (unit.faultCode.isNotEmpty() && unit.faultCode != "00") trf(" · fallo %s", unit.faultCode) else ""} · ${SolarText.watts(unit.outW)}", if (unit.mode == "fault") ArmorColors.Alert else ArmorColors.Text)
                }
            }
            if (fault && r.warnings.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Warning, null, tint = ArmorColors.Amber, modifier = Modifier.size(16.dp))
                Text(r.warnings.joinToString(", ") { SolarText.warning(it) }, style = MaterialTheme.typography.labelSmall, color = ArmorColors.Amber)
            }
            if (r.details.isNotEmpty()) {
                var showAll by rememberSaveable(device.nodeId, device.device, "all") { mutableStateOf(false) }
                TextButton(onClick = { showAll = !showAll }) {
                    Icon(if (showAll) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (showAll) tr("Ocultar detalles") else tr("Ver detalles"))
                }
                if (showAll) r.details.forEach { section ->
                    Text(section.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    section.rows.forEach { row -> DetailLine(row.label, row.value, row.warn) }
                }
            }
            if (history != null && !device.example) InverterHistoryCharts(device, history)
        }
    }
}

@Composable
private fun BatteryCard(device: SolarDevice, r: SolarBatteryReading, settings: SolarViewSettings, history: HistoryLoader?, charges: List<es.electrohobby3d.armor.model.FullCharge> = emptyList(), silenced: Set<String> = emptySet()) {
    var showCells by rememberFlag("cells/${device.nodeId}/${device.device}", true)
    val bank = SolarCells.bank(device.model, r, settings)
    val tint = if (device.stale) ArmorColors.Muted else if (bank.level == CellLevel.OK) null else levelColor(bank.level)
    Panel(Modifier.fillMaxWidth(), tint = tint) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBadge(if ((r.currentA ?: 0.0) > 0.5) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd, if (device.stale) ArmorColors.Muted else socColor(r.socPercent), size = 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(device.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(SolarText.batteryState(r.state), (SolarText.model(device.model).ifBlank { r.model }), makerText(r.manufacturer, r.manufacturerDeduced, r.manufacturerConfigured), chemistryText(r)).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(SolarText.percent(r.socPercent), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = if (device.stale) ArmorColors.Muted else socColor(r.socPercent))
                    Marks(device)
                }
            }
            if ("${device.nodeId}/${device.device}" in silenced) Text(tr("Batería silenciada"), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Amber)
            val soc = r.socPercent
            if (soc != null) LinearProgressIndicator(progress = { soc.coerceIn(0, 100) / 100f }, Modifier.fillMaxWidth().height(8.dp), color = if (device.stale) ArmorColors.Muted else socColor(soc), trackColor = ArmorColors.Outline)
            if (r.modules == 0) Text(tr("La batería no responde a los módulos."), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Amber) else {
                LevelChip(bank.level, device.stale, settings)
                val temperature = when {
                    r.temperatureMinC == null -> "—"
                    r.temperatureMaxC == null || r.temperatureMinC == r.temperatureMaxC -> SolarText.celsius(r.temperatureMinC)
                    else -> "${SolarText.celsius(r.temperatureMinC)} – ${SolarText.celsius(r.temperatureMaxC)}"
                }
                StatGrid(listOfNotNull(
                    Stat(tr("Tensión"), SolarText.volts(r.voltageV, 2)),
                    Stat(tr("Corriente"), SolarText.amps(r.currentA, 2)),
                    Stat(tr("Potencia"), SolarText.batteryFlow(r.powerW)),
                    Stat(tr("Temperatura"), temperature),
                    if (bank.minV != null && bank.maxV != null) Stat(tr("Celdas"), "${SolarText.cell(bank.minV)} – ${SolarText.cell(bank.maxV)} V") else null,
                    bank.spreadMv?.let { Stat(tr("Diferencia"), "$it mV", if (it >= settings.spreadWarnMv) ArmorColors.Amber else ArmorColors.Text) },
                ))
                if (r.capacityAh != null) Line(tr("Capacidad"), (if (r.fullEstimated) "≈ " else "") + (r.fullCapacityAh?.let { trf("%s de %s", SolarText.ah(r.capacityAh), SolarText.ah(it)) } ?: SolarText.ah(r.capacityAh)))
                if (r.cycles != null) Line(tr("Ciclos"), r.cycles.toString())
                if (r.healthPercent != null) Line(tr("Salud (capacidad frente a nueva)"), "${r.healthPercent} %")
                r.mixNotes.forEach { note -> Line(tr("Mezcla de módulos"), SolarText.mixNote(note), ArmorColors.Amber) }
                r.stackSays?.let { says ->
                    SolarText.stackFigures(says)?.let { Line(tr("Según la pila"), it) }
                    SolarText.stackLimits(says)?.let { Line(tr("Límites recomendados"), it) }
                    says.modulesAsleep?.takeIf { it > 0 }?.let { Line(tr("Módulos dormidos"), it.toString()) }
                }
                val today = device.dayCells?.bankDeltaV
                if (today != null && today > 0) Line(tr("Mayor diferencia hoy (banco)"), "${Math.round(today * 1000)} mV", if (Math.round(today * 1000) > settings.spreadWarnMv) ArmorColors.Amber else ArmorColors.Text)
                device.dayCells?.note?.let { note ->
                    note.widest?.let { Text(es.electrohobby3d.armor.model.DayGap.widestLine(it), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted) }
                    if (note.leftOut.isNotEmpty()) {
                        Text(trf("Lecturas descartadas (%s)", note.leftOut.size), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Amber)
                        note.leftOut.takeLast(5).forEach { Text(es.electrohobby3d.armor.model.DayGap.leftOutLine(it), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted) }
                    }
                }
                if (r.modules > 1) Line(tr("Módulos"), r.modules.toString())
                if (!device.stale) es.electrohobby3d.armor.model.SolarExtraParser.timeLeft(r)?.let { (toFull, minutes) ->
                    Line(if (toFull) tr("Hasta estar llena (estimado)") else tr("Hasta quedar vacía (estimado)"), es.electrohobby3d.armor.model.SolarExtraParser.duration(minutes))
                }
                if (charges.isNotEmpty()) Line(tr("Diferencia media entre celdas en las últimas cargas completas"), charges.takeLast(5).joinToString(" · ") { "${it.meanGapMv} mV" })
            }
            if (r.absent.isNotEmpty() || r.modulesAbsent > 0) Text(
                trf("Módulos que han dejado de responder: %s", if (r.absent.isNotEmpty()) r.absent.joinToString(", ") else r.modulesAbsent.toString()),
                style = MaterialTheme.typography.labelMedium, color = ArmorColors.Alert,
            )
            r.details.forEach { row -> DetailLine(row.label, row.value, row.warn) }
            SolarText.composition(r.stack).forEach { (code, modules) ->
                Text(SolarText.compositionText(code) + " " + modules.joinToString(", ") { number -> trf("Módulo %s", number) + " (" + (r.stack.firstOrNull { it.number == number }?.model ?: "?") + ")" }, style = MaterialTheme.typography.labelSmall, color = ArmorColors.Amber)
            }
            if (r.alarm) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Warning, null, tint = ArmorColors.Alert.copy(alpha = blinkAlpha(!device.stale, settings.blinkPeriodMs)), modifier = Modifier.size(18.dp))
                Text(tr("La batería avisa de un problema (una protección está actuando)."), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Alert)
            }
            if (bank.modules.any { it.cells.isNotEmpty() }) {
                TextButton(onClick = { showCells = !showCells }) {
                    Icon(if (showCells) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (showCells) tr("Ocultar celdas") else tr("Ver celdas"))
                }
                if (showCells) bank.modules.forEach { module -> ModuleSection(device, module, settings, "${device.nodeId}/${device.device}/${module.module.number}" in silenced) }
            }
            if (history != null && !device.example) BatteryHistoryCharts(device, history, settings)
            if (device.events.isNotEmpty()) {
                var showEvents by rememberSaveable(device.nodeId, device.device, "events") { mutableStateOf(false) }
                TextButton(onClick = { showEvents = !showEvents }) {
                    Icon(if (showEvents) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (showEvents) tr("Ocultar registro de eventos") else tr("Ver registro de eventos"))
                }
                if (showEvents) {
                    Text(tr("Solo lectura. Cada entrada nueva que el nodo lee del registro propio de un módulo, la más reciente primero, con las palabras de la batería: los nombres de las protecciones se muestran tal como se imprimen, sin traducir ni decodificar."), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
                    device.events.take(30).forEach { item -> EventRow(item) }
                }
            }
        }
    }
}

/** One module of a stack: its state, its numbers, what is wrong, every cell, and on request what it says about itself. */
@Composable
private fun ModuleSection(device: SolarDevice, view: ModuleView, settings: SolarViewSettings, silenced: Boolean = false) {
    val module = view.module
    var details by rememberSaveable(device.nodeId, device.device, module.number, "details") { mutableStateOf(false) }
    val color = levelColor(view.level, device.stale)
    Column(Modifier.fillMaxWidth().border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(14.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(trf("Módulo %s", module.number), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            LevelChip(view.level, device.stale, settings)
        }
        if (silenced) Text(tr("Batería silenciada"), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Amber)
        val state = when (module.state) { "Charge" -> tr("Cargando"); "Dischg" -> tr("Descargando"); "Idle" -> tr("En reposo"); else -> module.state }
        Text(
            listOfNotNull(
                module.socPercent?.let { SolarText.percent(it) }, module.voltageV?.let { SolarText.volts(it, 2) }, module.currentA?.let { SolarText.amps(it, 2) },
                module.temperatureC?.let { SolarText.celsius(it) }, state.takeIf { it.isNotBlank() }, view.spreadMv?.let { "Δ $it mV" },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted,
        )
        val charge = module.socPercent
        if (charge != null) LinearProgressIndicator(progress = { charge.coerceIn(0, 100) / 100f }, Modifier.fillMaxWidth().height(4.dp), color = if (device.stale) ArmorColors.Muted else socColor(charge), trackColor = ArmorColors.Outline)
        troubleLines(view).forEach { line ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(levelIcon(view.level), null, tint = color, modifier = Modifier.size(14.dp))
                Text(line, style = MaterialTheme.typography.labelSmall, color = color)
            }
        }
        if (view.cells.isEmpty()) Text(tr("Sin lectura de celdas"), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted) else CellGrid(view, device.stale, settings)
        if (module.sensors.isNotEmpty()) {
            // every sensor with what it measures: the board, each group of cells, the transistors
            Text(module.sensors.joinToString(" · ") { "${SolarText.sensorName(it)} ${SolarText.celsius(it.celsius)}${if (it.state.isNotBlank() && it.state != "Normal") " (${it.state})" else ""}" }, style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
            if (module.temperatureLowC != null && module.temperatureHighC != null) Text(tr("Mín. / máx. de las celdas") + ": " + SolarText.celsius(module.temperatureLowC) + " / " + SolarText.celsius(module.temperatureHighC), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
        } else if (module.temperaturesC.isNotEmpty()) Text(tr("Sensores: ") + module.temperaturesC.joinToString(" · ") { SolarText.celsius(it) }, style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
        device.dayCells?.modules?.firstOrNull { it.number == module.number }?.let { today ->
            Text(tr("Celdas hoy") + ": " + SolarText.reach(today.minV, today.minCell, today.minAt, tr("celda")) + " – " + SolarText.reach(today.maxV, today.maxCell, today.maxAt, tr("celda")) + " · Δ " + Math.round(today.deltaV * 1000) + " mV", style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
        }
        TextButton(onClick = { details = !details }) {
            Icon(if (details) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
            Spacer(Modifier.width(6.dp))
            Text(if (details) tr("Ocultar detalles") else tr("Ver detalles"))
        }
        if (details) {
            if (module.model.isNotBlank()) Line(tr("Modelo"), module.model)
            if (module.manufacturer.isNotBlank()) Line(tr("Fabricante"), makerText(module.manufacturer, module.manufacturerDeduced, module.manufacturerConfigured))
            module.consolePort?.let { Line(tr("Puerto de consola del nodo"), it.toString()) }
            if (module.manufactureDate.isNotBlank()) Line(tr("Fecha de fabricación"), module.manufactureDate)
            if (module.batteryTime.isNotBlank()) Line(tr("Reloj de la batería"), module.batteryTime)
            if (module.serial.isNotBlank()) Line(tr("Número de serie"), module.serial)
            when (module.chip) {
                // the chip by its name, not the word of the message
                "newer" -> Line(tr("Chip"), tr("N32G455VEL7 (serie E2/C3)"))
                "older" -> Line(tr("Chip"), "STM32F107")
                "tm4c123" -> Line(tr("Chip"), "TM4C123BH6PZI7")
                "unknown" -> Line(tr("Chip"), tr("No se puede saber"))
            }
            if (module.board.isNotBlank()) Line(tr("Placa (Board)"), module.board)
            module.hardware?.let { Line(tr("Hardware (deducido del número de serie)"), SolarText.hardware(it)) }
            if (module.specification.isNotBlank()) Line(tr("Especificación"), module.specification)
            if (module.bootVersion.isNotBlank()) Line(tr("Versión de arranque"), module.bootVersion)
            if (module.commVersion.isNotBlank()) Line(tr("Versión de comunicación"), module.commVersion)
            if (module.releaseDate.isNotBlank()) Line(tr("Fecha del firmware"), module.releaseDate)
            listOf(module.boardVersion, module.mainSoftVersion, module.softVersion).filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.let { Line(tr("Firmware"), it.joinToString(" · ")) }
            if (module.cellCount != null) Line(tr("Celdas"), module.cellCount.toString())
            if (module.maxChargeA != null || module.maxDischargeA != null) Line(tr("Corriente admitida (carga / descarga)"), "${module.maxChargeA?.let { Math.round(it).toString() } ?: "–"} / ${module.maxDischargeA?.let { Math.round(it).toString() } ?: "–"} A")
            if (module.consoleBaud != null) Line(tr("Velocidad de la consola"), module.consoleBaud.toString())
            if (module.sohCounts.isNotEmpty()) {
                val weak = SolarText.abnormalCells(module)
                Text(tr("Estado de salud de las celdas") + ": " + module.sohCounts.withIndex().joinToString(" · ") { (cell, count) -> "${cell + 1}:$count" }, style = MaterialTheme.typography.labelSmall, color = if (weak.isEmpty()) ArmorColors.Muted else ArmorColors.Amber)
                Text(tr("El recuento de cada celda tal como lo informa la consola de la batería; Abnormal es la palabra de la propia consola para la celda débil. Solo lectura."), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
            }
            SolarText.raisedCounters(module.counters).takeIf { it.isNotEmpty() }?.let { raised ->
                Text(tr("Contadores de protección") + ": " + raised, style = MaterialTheme.typography.labelSmall, color = ArmorColors.Amber)
                Text(tr("Nombres de la consola de la batería; su significado no es oficial."), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
            }
        }
    }
}

/** The batteries and modules a person silenced, with the name of the equipment when it is on the screen. Read only: they are silenced in Studio. */
@Composable
private fun SilencedList(silenced: List<es.electrohobby3d.armor.model.SilencedBattery>, devices: List<SolarDevice>) {
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("Baterías silenciadas"), fontWeight = FontWeight.SemiBold)
            silenced.forEach { item ->
                val parts = item.id.split("/")
                val name = devices.firstOrNull { parts.size >= 2 && it.nodeId == parts[0] && it.device == parts[1] }?.name ?: item.id
                Text(if (parts.size == 3) name + " · " + trf("Módulo %s", parts[2]) else name, style = MaterialTheme.typography.bodyMedium)
                Text(trf("desde %s, por %s", energyPeriodLabel(item.since, "1h"), item.by), style = MaterialTheme.typography.labelSmall, color = ArmorColors.Muted)
            }
        }
    }
}

/** "Pylon" or "Daly (deducido)"; "" when the maker is not known. */
private fun makerText(maker: String, deduced: Boolean, configured: Boolean): String =
    if (maker.isBlank()) "" else if (deduced) "$maker (${tr("deducido")})" else if (configured) "$maker (${tr("puesto en el nodo")})" else maker

private fun chemistryText(r: es.electrohobby3d.armor.model.SolarBatteryReading): String {
    val name = when (r.chemistry) { "lfp" -> "LiFePO4"; "lto" -> "LTO"; "li-ion" -> "Li-ion"; else -> return "" }
    return listOfNotNull(name, r.nominalV?.let { "$it V" }, r.cellLimits?.let { String.format(java.util.Locale.US, "%.2f – %.2f V", it.lowAlarmV, it.highAlarmV) }).joinToString(" · ")
}

private fun gridDirectionText(direction: String): String = when (direction) { "import" -> tr("Tomando de la red"); "export" -> tr("Entregando a la red"); else -> tr("En reposo") }

/** One entry of a battery's own event log, as the console prints it: the numbers and the mnemonics are shown unchanged. */
@Composable
private fun EventRow(item: LoggedEvent) {
    val e = item.event
    Column(Modifier.fillMaxWidth()) {
        Text(trf("Módulo %s", item.module) + " · #" + e.index + " · " + e.time, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = ArmorColors.Text)
        Text(
            listOf(e.baseState, e.voltageState, e.currentState, e.temperatureState, e.coulombState, e.powerEvents.takeIf { it.isNotBlank() }?.let { tr("Eventos de potencia") + " " + it }, e.batteryEvents.takeIf { it.isNotBlank() }?.let { tr("Eventos de batería") + " " + it },
                e.systemFault.takeIf { it.isNotBlank() }?.let { tr("Fallo del sistema") + " " + it }).filterNotNull().filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = ArmorColors.Muted,
        )
    }
}
