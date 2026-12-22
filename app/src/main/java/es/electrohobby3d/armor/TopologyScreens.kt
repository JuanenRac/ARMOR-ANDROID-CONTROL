// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/TopologyScreens.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the installation of the energy accounting inside the Solar screen: which batteries and inverter paths are whose, what is heard and nobody owns, and the comparison of the
// inverters with their groups. Read only; it is asked of the server only while its section is open.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import es.electrohobby3d.armor.model.EnergyCheckAnswer
import es.electrohobby3d.armor.model.EnergyMath
import es.electrohobby3d.armor.model.EnergyTopologyParser
import es.electrohobby3d.armor.model.EnergyTopologyView
import kotlinx.coroutines.launch

/** What the section asks of the server: the installation and the comparison of the last seven days; null when it could not be read. */
class TopologyLoaders(val view: suspend () -> EnergyTopologyView?, val check: suspend () -> EnergyCheckAnswer?)

@Composable
internal fun EnergyTopologySection(loaders: TopologyLoaders) {
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Foldable("energy-topology", tr("Instalación de energía: qué es de quién"), default = false) { TopologyBody(loaders) }
        }
    }
}

@Composable
private fun TopologyBody(loaders: TopologyLoaders) {
    var view by remember { mutableStateOf<EnergyTopologyView?>(null) }
    var unavailable by remember { mutableStateOf(false) }
    var check by remember { mutableStateOf<EnergyCheckAnswer?>(null) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { val read = loaders.view(); if (read == null) unavailable = true else view = read }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Solo lectura. La instalación se cambia en Studio."), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted)
        val data = view
        if (data == null) {
            Text(if (unavailable) tr("El servidor no responde sobre la instalación. Un servidor anterior no la tiene.") else tr("Leyendo…"), style = MaterialTheme.typography.bodySmall, color = if (unavailable) ArmorColors.Amber else ArmorColors.Muted)
        } else {
            Installation(data)
            TextButton(onClick = { scope.launch { failed = false; val read = loaders.check(); check = read; failed = read == null } }) { Text(tr("Comparar inversores y grupos (7 días)")) }
            if (failed) Text(tr("El servidor no responde sobre la instalación. Un servidor anterior no la tiene."), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Amber)
            check?.let { Comparison(data, it) }
        }
    }
}

@Composable
private fun Small(text: String) { Text(text, style = MaterialTheme.typography.bodySmall, color = ArmorColors.Muted) }

@Composable
private fun Title(text: String) { Text(text, fontWeight = FontWeight.SemiBold) }

@Composable
private fun Installation(data: EnergyTopologyView) {
    Small(if (data.effectiveFrom.isBlank()) tr("Aún no hay nada declarado: todo está sin asignar.") else trf("La última configuración guardada cuenta desde %s.", energyPeriodLabel(data.effectiveFrom, "1h")))
    data.warnings.forEach { w ->
        Text(EnergyTopologyParser.warningText(w.code) + ": " + data.nameOf(w.kind, w.source) + (if (w.was.isBlank()) "" else " (${w.was})"), style = MaterialTheme.typography.bodySmall, color = ArmorColors.Amber)
    }
    if (data.inverters.isNotEmpty()) Title(tr("Inversores"))
    data.inverters.forEach { inverter ->
        Column {
            Text(inverter.name, style = MaterialTheme.typography.bodyMedium)
            inverter.paths.forEachIndexed { index, path -> Small(data.nameOf("inverter", path.source) + " · " + (if (index == 0) tr("camino principal") else tr("camino de respaldo"))) }
            inverter.prefer.forEach { (magnitude, source) -> Small(EnergyTopologyParser.magnitudeText(magnitude) + ": " + data.nameOf("inverter", source)) }
        }
    }
    if (data.groups.isNotEmpty()) Title(tr("Grupos de baterías"))
    data.groups.forEach { group ->
        Column {
            Text(group.name, style = MaterialTheme.typography.bodyMedium)
            group.members.forEach { member -> Small(data.nameOf("battery", member.source) + (if (member.serial.isBlank()) "" else " (${member.serial})")) }
            group.inverters.forEach { Small(trf("Trabaja con %s", data.inverterName(it))) }
        }
    }
    Title(tr("Detectadas sin asignar"))
    val loose = data.loose()
    if (loose.isEmpty()) Small(tr("Todas las fuentes detectadas tienen su sitio."))
    loose.forEach { s -> Small((if (s.kind == "battery") tr("Batería") else tr("Camino de inversor")) + " " + data.nameOf(s.kind, s.source) + (if (s.serial.isBlank()) "" else " (${s.serial})")) }
}

@Composable
private fun Comparison(data: EnergyTopologyView, answer: EnergyCheckAnswer) {
    if (answer.checks.isEmpty() && answer.paths.isEmpty()) Small(tr("No hay nada que comparar: ningún grupo trabaja con un inversor ni hay inversor con dos caminos."))
    answer.checks.forEach { c ->
        Column {
            Text(c.groups.joinToString { data.groupName(it) } + " · " + c.inverters.joinToString { data.inverterName(it) }, style = MaterialTheme.typography.bodyMedium)
            Small(tr("Horas comparadas") + ": " + c.hoursCompared)
            Small(tr("Energía cargada") + ": " + EnergyMath.format(c.groupChargeWh, "Wh") + " / " + EnergyMath.format(c.inverterChargeWh, "Wh"))
            Small(tr("Energía descargada") + ": " + EnergyMath.format(c.groupDischargeWh, "Wh") + " / " + EnergyMath.format(c.inverterDischargeWh, "Wh"))
            Text(tr("Resultado") + ": " + EnergyTopologyParser.verdictText(c.verdict), style = MaterialTheme.typography.bodySmall, color = if (c.verdict == "mismatch") ArmorColors.Alert else ArmorColors.Text)
        }
    }
    answer.paths.forEach { p -> Small(trf("Horas en que discreparon los caminos de %s: %s de %s.", data.inverterName(p.inverter), p.hoursDisagree, p.hoursCompared)) }
}
