// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/BatteryServiceScreens.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - Battery service mode: a group of batteries is put in service while a module is taken away for a while, for good, replaced, added or moved to another group, so that the
// group that stops reporting is not taken for broken. The person opens a session for a group (choosing the module from the list or by the sticker on it, read with the camera of the phone),
// follows the phases step by step (switch the group off, take the module out, change the cables, switch it on, check), answers the questions of the node, registers a new battery only by
// reading its sticker and reads the book of batteries by serial number. Nothing is ever sent to a battery. See ARMOR-SERVER src/battery_service.ts.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import es.electrohobby3d.armor.model.*
import es.electrohobby3d.armor.network.ArmorApiException
import kotlinx.coroutines.delay
import org.json.JSONObject

data class ServiceUiState(
    val board: ServiceBoard? = null, val book: List<BookEntry>? = null, val loaded: Boolean = false, val busy: Boolean = false, val message: String? = null,
    val lastOrder: ServiceOrder? = null,
)

// ---- the words of the screen (the source phrase is Spanish; Tr gives it in the language chosen) ----

fun serviceCaseName(case: String): String = when (case) {
    "short" -> tr("Corto: la misma batería vuelve")
    "long" -> tr("Largo: queda retirada")
    "swap" -> tr("Cambio: otra en su lugar")
    "move_out" -> tr("Mover: sale de este grupo")
    "move_in" -> tr("Mover: entra en este grupo")
    else -> tr("Añadir una batería nueva")
}

fun serviceCaseHelp(case: String): String = when (case) {
    "short" -> tr("Se quita un rato (de 10 minutos a unas horas) y se vuelve a poner la misma.")
    "long" -> tr("Se quita por mucho tiempo, o para siempre. El grupo sigue con una menos y la batería queda retirada en el libro, con su historial.")
    "swap" -> tr("Se quita una y se pone otra distinta en su lugar. Hay que leer el código QR de la nueva.")
    "move_out" -> tr("Se saca la batería de este grupo para ponerla en otro grupo u otro nodo. Después se abre la segunda sesión en el destino.")
    "move_in" -> tr("La batería que salió de otro grupo entra en este. Hay que leer su código QR.")
    else -> tr("Se añade una batería sin quitar ninguna. Hay que leer el código QR de la nueva.")
}

fun servicePhaseName(phase: String): String = when (phase) {
    "preparing" -> tr("Preparando")
    "group_off" -> tr("Grupo apagado")
    "removed" -> tr("Batería fuera")
    "rewired" -> tr("Cables cambiados")
    "group_on" -> tr("Grupo encendido")
    "verifying" -> tr("Comprobando series")
    "awaiting_answer" -> tr("Espera tu respuesta")
    "closed" -> tr("Cerrada")
    "cancelled" -> tr("Cancelada")
    else -> trf("Estado desconocido (%s)", phase)
}

fun serviceInstruction(phase: String): String = when (phase) {
    "preparing" -> tr("Lee los avisos y apaga el grupo cuando estés listo.")
    "group_off" -> tr("Apaga el grupo y confírmalo. Mientras esté apagado, todo el grupo queda sin datos por mantenimiento.")
    "removed" -> tr("Haz el trabajo en la batería. Si cambias los cables de comunicación, marca el paso de cables; si no, enciende el grupo.")
    "rewired" -> tr("Cuando los cables estén bien, enciende el grupo. Si hace falta quitar o poner otra, vuelve al paso anterior.")
    "group_on" -> tr("Enciende el grupo y espera a que la maestra vuelva a informar.")
    "verifying" -> tr("El nodo compara las series que ve con las que esperaba.")
    "awaiting_answer" -> tr("El nodo ve algo distinto de lo esperado y pregunta. No da de alta nada por su cuenta.")
    else -> ""
}

fun serviceStepName(target: String): String = when (target) {
    "group_off" -> tr("He apagado el grupo")
    "removed" -> tr("Ya está fuera la batería")
    "rewired" -> tr("He cambiado los cables")
    "group_on" -> tr("He encendido el grupo")
    else -> tr("Comprobar ahora")
}

fun serviceWarningText(code: String): String = when (code) {
    "current_flowing" -> tr("Puede circular corriente: no desconectes bajo carga.")
    "master_removal" -> tr("Es la maestra: mientras no haya maestra, todo el grupo deja de informar.")
    "chain_cut" -> tr("Quitar una del medio corta la cadena: las de detrás dejan de leerse.")
    "power_cycle_required" -> tr("Tras cualquier cambio en la cadena hay que apagar y encender el grupo.")
    "bridge_possible" -> tr("Se puede puentear el cable de comunicación para seguir leyendo las demás.")
    else -> tr("Al volver a conectarla, su tensión debe ser parecida a la del grupo.")
}

fun serviceQuestionText(question: String): String = when (question) {
    "overdue" -> tr("Se pasó el tiempo previsto. ¿Sigues esperando o la dejas retirada?")
    "serial_new" -> tr("Aparece una serie nueva que no esperaba. ¿Es la batería nueva?")
    "serial_missing" -> tr("Falta una serie que esperaba. ¿Falta una batería o es el cable?")
    "count_mismatch" -> tr("El número de baterías no coincide con el esperado.")
    "serial_conflict" -> tr("Conflicto de serie: hay dos baterías con la misma serie. No se da de alta ninguna.")
    "voltage_mismatch" -> tr("La tensión de la batería es distinta de la del grupo.")
    else -> tr("Revisa el cable de comunicación.")
}

fun serviceAnswerName(answer: String): String = when (answer) {
    "keep_waiting" -> tr("Seguir esperando")
    "leave_retired" -> tr("Dejarla retirada")
    "new_battery" -> tr("Es la batería nueva")
    "missing_battery" -> tr("Falta una batería")
    "accept_voltage" -> tr("Aceptar la tensión")
    else -> tr("Revisaré el cable")
}

fun serviceOutcomeName(outcome: String?): String = when (outcome) {
    "reinstated" -> tr("Vuelve a su sitio")
    "retired" -> tr("Queda retirada")
    "replaced" -> tr("Sustituida")
    "added" -> tr("Añadida")
    "moved_out" -> tr("Sale hacia otro grupo")
    "moved_in" -> tr("Entra desde otro grupo")
    else -> tr("Terminada")
}

fun serviceStatusName(status: String): String = when (status) {
    "installed" -> tr("Instalada")
    "in_service" -> tr("En mantenimiento")
    "in_transit" -> tr("En tránsito")
    "retired" -> tr("Retirada")
    else -> trf("Estado desconocido (%s)", status)
}

fun serviceEventName(kind: String): String = when (kind) {
    "installed" -> tr("Instalada")
    "service_start" -> tr("Empieza el mantenimiento")
    "service_end" -> tr("Termina el mantenimiento")
    "replaced_by" -> tr("Sustituida por")
    "replaces" -> tr("Sustituye a")
    "retired" -> tr("Retirada")
    "reinstated" -> tr("Vuelve a instalarse")
    "moved" -> tr("Movida")
    else -> tr("Nota")
}

fun serviceProblemText(problem: String): String = when (problem) {
    "slot_other_group" -> tr("La pegatina del hueco es de otro grupo.")
    "slot_other_position" -> tr("La pegatina del hueco es de otra posición.")
    "battery_other_serial" -> tr("La batería leída tiene otra serie que la elegida.")
    "battery_other_brand" -> tr("La batería leída es de otra marca que la elegida.")
    else -> trf("Problema desconocido (%s).", problem)
}

fun serviceNewBatteryText(reason: String?): String = when (reason) {
    "no_scan" -> tr("Lee primero el código QR de la batería nueva.")
    "not_battery" -> tr("Ese código no es el de una batería.")
    "unsendable" -> tr("La serie de ese código no cabe en el contrato: no se puede registrar.")
    "already_in_group" -> tr("Esa batería ya está en el grupo.")
    "serial_conflict" -> tr("Conflicto de serie: otra batería ya tiene esa serie. No se da de alta ninguna.")
    "other_battery" -> tr("Esa no es la batería que salió del otro grupo: lee su pegatina.")
    else -> ""
}

fun serviceRefusalText(code: String): String = when (code) {
    "service_disabled", "disabled" -> tr("El modo mantenimiento está apagado: en el servidor, o en el nodo.")
    "elevation_required" -> tr("Hace falta la contraseña o el código de nuevo.")
    "busy" -> tr("Ese grupo ya tiene una sesión abierta.")
    "unknown_device", "unknown_port" -> tr("Ningún grupo de baterías con ese nombre está informando.")
    "qr_required" -> tr("La batería nueva solo se da de alta leyendo su código QR.")
    "administrator_needed" -> tr("Esto solo lo puede hacer un administrador.")
    "service_session_open" -> tr("Ese grupo está en mantenimiento: no se admiten escrituras ni cambios de ajustes del puerto.")
    "invalid_request", "invalid" -> tr("Revisa el grupo, la batería y los campos de la orden.")
    "no_session" -> tr("Esa sesión ya no existe.")
    "wrong_phase" -> tr("Ese paso no toca todavía.")
    "not_ready" -> tr("El nodo aún no está listo.")
    "rate_limited" -> tr("Demasiadas órdenes en un minuto. Espera un poco.")
    "mqtt_unavailable" -> tr("El broker no está conectado, así que no se pudo enviar la orden.")
    else -> tr("No se pudo completar.")
}

fun serviceLinkText(warning: String?): String = when (warning) {
    "no_partner" -> tr("La batería salió y ninguna sesión la ha recibido todavía: está en tránsito.")
    "partner_open" -> tr("La otra mitad del movimiento sigue abierta.")
    "partner_cancelled" -> tr("Se canceló la otra mitad: la batería sigue en tránsito.")
    else -> ""
}

fun serviceErrorText(error: Throwable): String = if (error is ArmorApiException) serviceRefusalText(error.apiError.code) else tr("No se pudo completar.")

fun serviceOrderStateText(order: ServiceOrder): String = when (order.state) {
    "waiting" -> tr("Orden enviada: esperando la respuesta del nodo…")
    "accepted" -> tr("El nodo aceptó la orden.")
    "refused" -> trf("El nodo rechazó la orden (%s).", order.refusal ?: "-")
    else -> tr("El nodo no contestó a la orden.")
}

@Composable
private fun Choice(selected: Boolean, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick, enabled = enabled)
        Text(label, fontSize = 14.sp)
    }
}

@Composable
private fun Reminder(session: ServiceSession, settings: ServiceSettings, now: Long, dismissed: Map<String, Long>, onDismiss: () -> Unit) {
    if (ServiceRules.reminderDue(session, now, dismissed[session.sessionId], settings.reminderMinutes)) {
        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(trf("Recordatorio: el grupo %s/%s sigue en mantenimiento y se pasó del tiempo previsto.", session.node, session.device), color = ArmorColors.Amber, fontWeight = FontWeight.SemiBold)
                OutlinedButton(onClick = onDismiss) { Text(tr("Entendido, recuérdamelo en una hora")) }
            }
        }
    }
}

@Composable
private fun SessionPanel(
    session: ServiceSession, group: ServiceGroup?, state: ServiceUiState, isAdmin: Boolean, inUse: Set<String>,
    onScan: ((String) -> Unit) -> Unit, onOrder: (JSONObject) -> Unit,
) {
    var slot by remember(session.sessionId) { mutableStateOf<Scanned.Slot?>(null) }
    var battery by remember(session.sessionId) { mutableStateOf<Scanned.Battery?>(null) }
    var newScan by remember(session.sessionId) { mutableStateOf<Scanned?>(null) }
    val busy = state.busy
    val effect = if (group != null && session.position != null) ServiceRules.chainEffect(group, session.position, session.case) else null
    val warnings = session.warnings.ifEmpty { effect?.warnings.orEmpty() }
    val (here, total) = ServicePhases.progress(session.case, session.phase)
    val wanted = ServicePhases.expectedStep(session.case, session.phase)
    val answers = ServiceRules.answersAllowed(session.question, isAdmin)
    val current = group?.modules?.mapNotNull { it.serial }.orEmpty()
    val ready = ServiceRules.newBatteryReady(newScan, current, inUse)

    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(session.node + " / " + session.device + " · " + serviceCaseName(session.case), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            val clock = if (session.open) ServiceRules.durationText(session.elapsedS) + (session.expectedS?.let { " / " + ServiceRules.durationText(it) } ?: "") else serviceOutcomeName(session.outcome)
            Text(servicePhaseName(session.phase) + (session.by?.let { " · " + trf("de %s", it) } ?: "") + " · " + clock, color = ArmorColors.Cyan, fontWeight = FontWeight.SemiBold)
            if (session.open) {
                LinearProgressIndicator(progress = { (here + 1f) / total }, modifier = Modifier.fillMaxWidth())
                Text(trf("Paso %s de %s", here + 1, total), color = ArmorColors.Muted, fontSize = 12.sp)
                if (session.groupData == "none") Text(tr("Grupo sin datos por mantenimiento: no es una avería."), color = ArmorColors.Amber, fontSize = 13.sp)
                else if (session.groupData == "partial") Text(trf("Cadena cortada: se leen las baterías hasta la %s. Las demás están sin datos por mantenimiento.", ((session.blindFrom ?: effect?.blindFrom ?: 1) - 1).coerceAtLeast(0)), color = ArmorColors.Amber, fontSize = 13.sp)
                if (session.overdue) Text(tr("Se pasó el tiempo previsto.") + (session.overdueS?.let { " " + trf("(%s de más)", ServiceRules.durationText(it)) } ?: ""), color = ArmorColors.Alert, fontSize = 13.sp)
                if (session.linkWarning != null && session.linkWarning != "no_partner") Text(serviceLinkText(session.linkWarning), color = ArmorColors.Muted, fontSize = 12.sp)
                if (session.serialConflict.isNotEmpty()) Text(trf("Series repetidas: %s", session.serialConflict.joinToString(", ")), color = ArmorColors.Alert, fontSize = 13.sp)
                if (session.reconciled) Text(tr("Esta sesión se abrió o cerró en el nodo sin el servidor: se reconcilió al volver."), color = ArmorColors.Muted, fontSize = 12.sp)
                if (session.phase == "preparing" && warnings.isNotEmpty()) {
                    Text(tr("Antes de empezar"), fontWeight = FontWeight.Bold)
                    warnings.forEach { Text("• " + serviceWarningText(it), fontSize = 13.sp) }
                    if (effect?.blindFrom != null) Text("• " + trf("Dejarán de leerse las baterías %s a %s (%s).", effect.blindFrom, effect.blindTo ?: effect.blindFrom, effect.blindCount), fontSize = 13.sp)
                }
                serviceInstruction(session.phase).takeIf { it.isNotEmpty() }?.let { Text(it, fontSize = 14.sp) }
                if (group != null && session.position != null && group.master == session.position && (session.phase == "removed" || session.phase == "rewired")) {
                    Text(tr("Si quitas la maestra:"), fontWeight = FontWeight.Bold)
                    Text("1. " + tr("Elige cuál pasa a ser la maestra (la primera de la cadena)."), fontSize = 13.sp)
                    Text("2. " + tr("Mueve el cable de comunicación del nodo a esa batería."), fontSize = 13.sp)
                    Text("3. " + tr("Apaga y enciende el grupo: las direcciones se reasignan."), fontSize = 13.sp)
                    Text("4. " + tr("Espera a que el grupo informe: se comprueba por número de serie, no por posición."), fontSize = 13.sp)
                }
                if (session.phase == "group_off" || session.phase == "removed") {
                    Text(tr("Comprobar las dos pegatinas (opcional)"), fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onScan { t -> (ServiceCodes.decodeSlot(t))?.let { slot = it } } }) { Text(tr("Leer el hueco")) }
                        OutlinedButton(onClick = { onScan { t -> (ServiceCodes.decodeBattery(t))?.let { battery = it } } }) { Text(tr("Leer la batería")) }
                    }
                    slot?.let { Text(trf("Hueco leído: %s / %s, posición %s", it.node, it.device, it.position), fontSize = 12.sp, color = ArmorColors.Muted) }
                    battery?.let { Text(trf("Batería leída: %s · %s", it.brand, it.serial), fontSize = 12.sp, color = ArmorColors.Muted) }
                    val problems = if (session.position != null) ServiceRules.checkRemoval(session.node, session.device, session.position, session.batterySerial, session.batteryBrand ?: group?.brand, slot, battery) else emptyList()
                    problems.forEach { Text(serviceProblemText(it), color = ArmorColors.Alert, fontSize = 13.sp) }
                    if ((slot != null || battery != null) && problems.isEmpty()) Text(tr("Las pegatinas coinciden."), color = ArmorColors.Ok, fontSize = 13.sp)
                }
                if (session.voltageDeltaMv != null) Text(trf("Diferencia de tensión con el grupo: %s mV", session.voltageDeltaMv), color = if (session.voltageOver || session.question == "voltage_mismatch") ArmorColors.Alert else ArmorColors.Muted, fontSize = 13.sp)
                if (session.modulesExpected.isNotEmpty() || session.modulesSeen.isNotEmpty()) {
                    Text(tr("Series esperadas y vistas"), fontWeight = FontWeight.Bold)
                    for (i in 0 until maxOf(session.modulesExpected.size, session.modulesSeen.size)) {
                        val want = session.modulesExpected.getOrNull(i)
                        val saw = session.modulesSeen.firstOrNull { it.first == i + 1 }?.second ?: session.modulesSeen.getOrNull(i)?.second
                        Text("${i + 1}: ${want ?: "–"} → ${saw ?: "–"}", fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = if (want != null && saw != null && want != saw) ArmorColors.Alert else ArmorColors.Muted)
                    }
                }
                if (session.question != "none") {
                    Text(serviceQuestionText(session.question), fontWeight = FontWeight.Bold, color = ArmorColors.Amber)
                    if (session.question == "serial_new") {
                        Text(tr("La batería nueva se da de alta leyendo su código QR con la cámara; no se teclea."), fontSize = 13.sp, color = ArmorColors.Muted)
                        OutlinedButton(onClick = { onScan { t -> newScan = ServiceCodes.classify(t) } }) { Text(tr("Leer el QR de la batería nueva")) }
                        (newScan as? Scanned.Battery)?.let { Text(trf("Batería leída: %s · %s", it.brand, it.serial), fontSize = 12.sp, color = ArmorColors.Muted) }
                        if (newScan != null && !ready.ok) Text(serviceNewBatteryText(ready.reason), color = ArmorColors.Alert, fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        answers.forEach { a ->
                            Button(enabled = !busy && (a != "new_battery" || ready.ok), onClick = {
                                onOrder(ServiceOrders.answer(session.node, session.device, session.sessionId, a, if (a == "new_battery") newScan as? Scanned.Battery else null))
                            }) { Text(serviceAnswerName(a), fontSize = 12.sp) }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ServicePhases.nextSteps(session.phase).forEach { target ->
                        val button = @Composable { Text(serviceStepName(target), fontSize = 12.sp) }
                        if (target == wanted) Button(enabled = !busy, onClick = { onOrder(ServiceOrders.step(session.node, session.device, session.sessionId, target)) }) { button() }
                        else OutlinedButton(enabled = !busy, onClick = { onOrder(ServiceOrders.step(session.node, session.device, session.sessionId, target)) }) { button() }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (session.phase == "verifying" || session.phase == "awaiting_answer") Button(enabled = !busy, onClick = { onOrder(ServiceOrders.close(session.node, session.device, session.sessionId)) }) { Text(tr("Cerrar el mantenimiento")) }
                    if (session.expectedS != null) listOf(30, 60).forEach { m -> OutlinedButton(enabled = !busy, onClick = { onOrder(ServiceOrders.extend(session.node, session.device, session.sessionId, m)) }) { Text(trf("+%s min", m), fontSize = 12.sp) } }
                    OutlinedButton(enabled = !busy, onClick = { onOrder(ServiceOrders.cancel(session.node, session.device, session.sessionId)) }) { Text(tr("Cancelar")) }
                }
            }
        }
    }
}

@Composable
private fun StartPanel(
    groups: List<ServiceGroup>, isAdmin: Boolean, busy: Boolean, onScan: ((String) -> Unit) -> Unit, onStart: (JSONObject) -> Unit,
) {
    var key by rememberSaveable(groups.map { it.key }) { mutableStateOf(groups.firstOrNull()?.key.orEmpty()) }
    var case by rememberSaveable { mutableStateOf("short") }
    var minutes by rememberSaveable { mutableStateOf("60") }
    var position by rememberSaveable { mutableStateOf(0) }
    var bridge by rememberSaveable { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    val group = groups.firstOrNull { it.key == key } ?: groups.firstOrNull()
    val adding = case == "add"
    val module = if (!adding && group != null) group.modules.firstOrNull { it.n == position } else null
    val effect = if (group != null && module != null) ServiceRules.chainEffect(group, module.n, case) else null
    val minutesValue = minutes.toIntOrNull()
    val valid = group != null && minutesValue != null && minutesValue in 1..ServicePhases.MAX_EXPECTED_MINUTES &&
        (adding || (module?.serial != null && ServiceRules.serialSendable(module.serial) && (group.brand == "unknown" || ServiceRules.brandSendable(group.brand))))
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Abrir un mantenimiento"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(tr("Un grupo es un puerto de batería de un nodo. Solo puede haber una sesión abierta por grupo."), color = ArmorColors.Muted, fontSize = 13.sp)
            if (groups.isEmpty()) { Text(tr("Ningún grupo de baterías está informando."), color = ArmorColors.Muted); return@Column }
            Text(tr("Grupo"), fontWeight = FontWeight.SemiBold)
            groups.forEach { g -> Choice(group?.key == g.key, g.node + " / " + g.name + if (g.example) " (" + tr("ejemplo") + ")" else "") { key = g.key; position = 0; note = "" } }
            Text(tr("Qué se va a hacer"), fontWeight = FontWeight.SemiBold)
            ServiceRules.casesFor(isAdmin).forEach { c -> Choice(case == c, serviceCaseName(c)) { case = c; note = "" } }
            Text(serviceCaseHelp(case), color = ArmorColors.Muted, fontSize = 13.sp)
            OutlinedTextField(value = minutes, onValueChange = { minutes = it.filter(Char::isDigit).take(5) }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Duración prevista (minutos)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            if (!adding && group != null) {
                Text(tr("Batería de la que se trata"), fontWeight = FontWeight.SemiBold)
                group.modules.forEach { m ->
                    Choice(position == m.n, "#${m.n}" + (if (m.n == group.master) " (" + tr("maestra") + ")" else "") + " · " + (m.serial ?: tr("sin serie legible")), enabled = m.serial != null) { position = m.n; note = "" }
                }
                OutlinedButton(onClick = {
                    onScan { t ->
                        when (val code = ServiceCodes.classify(t)) {
                            is Scanned.Battery -> group.moduleBySerial(code.serial)?.let { position = it.n; note = "" } ?: run { note = tr("Esa batería no está en este grupo.") }
                            is Scanned.Slot -> if (code.node == group.node && code.device == group.device && group.modules.any { it.n == code.position }) { position = code.position; note = "" } else note = tr("Ese hueco no es de este grupo.")
                            else -> note = tr("Ese código no es de una batería ni de un hueco.")
                        }
                    }
                }) { Text(tr("Elegir leyendo el QR (batería o hueco)")) }
                if (module != null && module.serial == null) Text(tr("Esta batería no da número de serie legible: la clave la pone el dueño y va en su pegatina."), color = ArmorColors.Alert, fontSize = 13.sp)
                if ((case == "long" || case == ServicePhases.MOVE_OUT) && effect?.blindFrom != null && group.master != position) Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(checked = bridge, onCheckedChange = { bridge = it }); Text(tr("Voy a puentear el cable de comunicación"), fontSize = 13.sp) }
            }
            if (note.isNotEmpty()) Text(note, color = ArmorColors.Alert, fontSize = 13.sp)
            if (effect != null) {
                Text(tr("Lo que te dirá el asistente:"), fontWeight = FontWeight.SemiBold)
                effect.warnings.forEach { Text("• " + serviceWarningText(it), fontSize = 13.sp) }
                if (effect.blindFrom != null) Text("• " + trf("Dejarán de leerse las baterías %s a %s (%s).", effect.blindFrom, effect.blindTo ?: effect.blindFrom, effect.blindCount), fontSize = 13.sp)
            }
            Button(enabled = valid && !busy, onClick = {
                val brand = group!!.brand
                onStart(ServiceOrders.start(group.node, group.device, case, minutesValue!!, module?.serial, brand, module?.n, bridge))
            }) { Text(tr("Abrir el mantenimiento")) }
        }
    }
}

/** A battery that left a group and nobody took in yet: it is in transit. The second half of the move is opened in the group it goes to, by reading its sticker again (never typed). */
@Composable
private fun PendingMovesPanel(moves: List<PendingMove>, groups: List<ServiceGroup>, busy: Boolean, onScan: ((String) -> Unit) -> Unit, onOrder: (JSONObject) -> Unit) {
    var chosen by rememberSaveable { mutableStateOf("") }
    var destination by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf(0) }
    var minutes by rememberSaveable { mutableStateOf("60") }
    var scanned by remember { mutableStateOf<Scanned?>(null) }
    val move = moves.firstOrNull { it.outSessionId == chosen } ?: moves.first()
    val target = groups.firstOrNull { it.key == destination }
    val free = target?.let { ServiceMoves.freeAddresses(it) }.orEmpty()
    val minutesValue = minutes.toIntOrNull()
    val ready = ServiceMoves.inReady(move, scanned)
    val order = if (target != null && address in free && minutesValue != null && minutesValue in 1..ServicePhases.MAX_EXPECTED_MINUTES) ServiceMoves.moveInOrder(move, target.node, target.device, address, minutesValue, scanned) else null
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Baterías en tránsito"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(tr("Salieron de un grupo y ninguno las ha recibido. La segunda sesión las pone en el destino; el libro las sigue por su serie."), color = ArmorColors.Muted, fontSize = 13.sp)
            moves.forEach { m -> Choice(move.outSessionId == m.outSessionId, m.serial + " · " + m.fromNode + "/" + m.fromDevice) { chosen = m.outSessionId; scanned = null } }
            Text(serviceLinkText(move.warning), color = ArmorColors.Amber, fontSize = 13.sp)
            Text(tr("Grupo de destino"), fontWeight = FontWeight.SemiBold)
            groups.filter { it.key != "${move.fromNode}/${move.fromDevice}" }.forEach { g -> Choice(destination == g.key, g.node + " / " + g.name) { destination = g.key; address = ServiceMoves.freeAddresses(g).firstOrNull() ?: 0 } }
            if (target != null) {
                Text(tr("Dirección en el bus (la de la pegatina del hueco)"), fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { free.take(8).forEach { a -> if (a == address) Button(onClick = { address = a }) { Text("$a") } else OutlinedButton(onClick = { address = a }) { Text("$a") } } }
            }
            OutlinedTextField(value = minutes, onValueChange = { minutes = it.filter(Char::isDigit).take(5) }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Duración prevista (minutos)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedButton(onClick = { onScan { t -> scanned = ServiceCodes.classify(t) } }) { Text(tr("Leer el QR de la batería")) }
            (scanned as? Scanned.Battery)?.let { Text(trf("Batería leída: %s · %s", it.brand, it.serial), fontSize = 12.sp, color = ArmorColors.Muted) }
            if (scanned != null && !ready.ok) Text(serviceNewBatteryText(ready.reason), color = ArmorColors.Alert, fontSize = 13.sp)
            Button(enabled = order != null && !busy, onClick = { order?.let(onOrder) }) { Text(tr("Abrir la segunda sesión (añadir al destino)")) }
        }
    }
}

@Composable
private fun BookPanel(book: List<BookEntry>?) {
    var query by rememberSaveable { mutableStateOf("") }
    var openSerial by rememberSaveable { mutableStateOf("") }
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("Libro de baterías"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(tr("Cada batería por su número de serie, con todo su historial. Una batería retirada nunca se borra."), color = ArmorColors.Muted, fontSize = 13.sp)
            if (book == null) { Text(tr("No se pudo leer el libro de baterías."), color = ArmorColors.Alert); return@Column }
            OutlinedTextField(value = query, onValueChange = { query = it.take(40) }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(tr("Buscar")) })
            val shown = ServiceRules.searchBook(book, query)
            if (shown.isEmpty()) Text(tr("No hay baterías en el libro."), color = ArmorColors.Muted, fontSize = 13.sp)
            shown.take(60).forEach { e ->
                TextButton(onClick = { openSerial = if (openSerial == e.serial) "" else e.serial }, modifier = Modifier.fillMaxWidth()) {
                    Text(e.serial + " · " + listOfNotNull(e.brand, e.model).joinToString(" ") + " · " + serviceStatusName(e.status) + (e.node?.let { " · $it/${e.device ?: "?"}${e.position?.let { p -> " #$p" } ?: ""}" } ?: ""), fontSize = 13.sp)
                }
                if (openSerial == e.serial) {
                    if (ServiceRules.isSynthetic(e.serial)) Text(tr("Clave del dueño: esta batería no daba serie legible."), color = ArmorColors.Muted, fontSize = 12.sp)
                    listOfNotNull(e.cycles?.let { trf("%s ciclos", it) }, e.healthPercent?.let { trf("Salud %s %%", it) }).takeIf { it.isNotEmpty() }?.let { Text(it.joinToString(" · "), color = ArmorColors.Muted, fontSize = 12.sp) }
                    e.events.asReversed().forEach { v ->
                        Text(java.time.Instant.ofEpochMilli(v.atMs).toString().take(16).replace('T', ' ') + " · " + serviceEventName(v.kind) + (v.by?.let { " · $it" } ?: "") + (v.otherSerial?.let { " · $it" } ?: "") + (v.reason?.let { " · $it" } ?: ""), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}

@Composable
fun BatteryServiceScreen(
    state: ServiceUiState, groups: List<ServiceGroup>, isAdmin: Boolean, canOperate: Boolean,
    onScan: ((String) -> Unit) -> Unit, onOrder: (JSONObject) -> Unit,
) {
    val board = state.board
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var dismissed by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
    val open = board?.sessions.orEmpty().filter { it.open }
    val ended = board?.sessions.orEmpty().filter { !it.open }
    val inUse = ServiceRules.serialsInUse(groups, state.book.orEmpty())
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Modo mantenimiento de baterías"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(tr("Se avisa de qué batería se va a quitar, cambiar o añadir en un grupo, para que el sistema no lo tome por una avería. Nunca se manda nada a la batería."), color = ArmorColors.Muted, fontSize = 13.sp)
                if (!isAdmin && !canOperate) Text(tr("Solo un administrador o un operador puede usar esta pantalla."), color = ArmorColors.Alert)
                else if (board == null && state.loaded) Text(tr("No se pudo leer el modo mantenimiento del servidor."), color = ArmorColors.Alert)
                else if (board != null && !board.enabled) Text(tr("El modo mantenimiento está apagado: en el servidor, o en el nodo."), color = ArmorColors.Alert)
                state.message?.let { PanelMessage(it) }
                state.lastOrder?.let { Text(serviceOrderStateText(it), color = if (it.state == "refused" || it.state == "no_answer") ArmorColors.Alert else ArmorColors.Muted, fontSize = 13.sp) }
            }
        }
        if ((isAdmin || canOperate) && board != null && board.enabled) {
            open.forEach { s -> Reminder(s, board.settings, now, dismissed) { dismissed = dismissed + (s.sessionId to System.currentTimeMillis()) } }
            val pending = ServiceMoves.pending(board.sessions)
            if (pending.isNotEmpty()) PendingMovesPanel(pending, groups, state.busy, onScan, onOrder)
            open.forEach { s ->
                SessionPanel(s, groups.firstOrNull { it.key == s.key }, state, isAdmin, inUse, onScan, onOrder)
            }
            if (open.isEmpty()) Text(tr("No hay ningún mantenimiento abierto."), color = ArmorColors.Muted, fontSize = 13.sp)
            StartPanel(groups.filter { g -> open.none { it.key == g.key } }, isAdmin, state.busy, onScan, onOrder)
            val over = ended.take(10)
            if (over.isNotEmpty()) Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("Terminados"), fontWeight = FontWeight.Bold)
                    over.forEach { Text(it.node + "/" + it.device + " · " + serviceCaseName(it.case) + " · " + (if (it.phase == "cancelled") servicePhaseName("cancelled") else serviceOutcomeName(it.outcome)), fontSize = 13.sp) }
                }
            }
            BookPanel(state.book)
        }
    }
}
