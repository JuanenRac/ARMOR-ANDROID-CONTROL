// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/ServiceWatch.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - what the watch is told about the battery service mode. The watch only warns (it never gives an order): the phone follows the sessions of the server and, for every event of
// the mode, writes a short alert in the language of the person and hands it to the watch with the same messages as any other alert (needsAck is always false). The id of such an alert starts with
// "svc-", which is how the watch knows it is an event of the mode and raises a notification with a soft vibration; the questions that wait for an answer and a cut in the chain are stronger.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import es.electrohobby3d.armor.model.ServiceBoard
import es.electrohobby3d.armor.model.ServiceRules
import es.electrohobby3d.armor.model.ServiceSession

/** One event of the mode, as an alert for the watch. [clears] are the alerts of the same session that are over now (a question that was answered, the end of the session). */
data class ServiceWatchEvent(val kind: String, val alertId: String, val title: String, val text: String, val severity: String, val ttlSeconds: Int, val clears: List<String> = emptyList())

object ServiceWatch {
    const val ID_PREFIX = "svc-"
    const val QUESTION_TTL_S = 600
    const val OTHER_TTL_S = 120

    /** The ids of the alerts of one session: one slot for the question that waits (a new question takes the place of the old one), and one per kind of event that is told once. */
    fun questionId(sessionId: String) = "${ID_PREFIX}q-$sessionId"
    fun openedId(sessionId: String) = "${ID_PREFIX}open-$sessionId"
    fun endedId(sessionId: String) = "${ID_PREFIX}end-$sessionId"
    fun dataId(sessionId: String) = "${ID_PREFIX}data-$sessionId"
    fun errorId(orderId: String) = "${ID_PREFIX}err-" + orderId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(40)
    fun moveId(sessionId: String) = "${ID_PREFIX}move-$sessionId"
    fun chainCutId(noticeId: Long) = "${ID_PREFIX}cut-n${noticeId.coerceAtLeast(0)}"

    fun isServiceAlert(alertId: String) = alertId.startsWith(ID_PREFIX)

    /** The make of a battery as it is read to the person: its id ("turbo-energy") with each word in capitals ("Turbo Energy"); null when it is not known. */
    fun brandName(id: String?): String? {
        val words = (id ?: "").trim().split(Regex("[-_\\s]+")).filter { it.isNotEmpty() }
        if (words.isEmpty() || words.singleOrNull().equals("unknown", ignoreCase = true)) return null
        return words.joinToString(" ") { w -> w.replaceFirstChar { it.uppercaseChar() } }
    }

    /** The group, with the make of the battery of the session when the server says it ("solar-1/battery-1 (Pylontech)"): the wrist shows whose battery the warning is about. */
    private fun place(s: ServiceSession) = "${s.node}/${s.device}" + (brandName(s.batteryBrand)?.let { " ($it)" } ?: "")
    private fun cut(text: String, max: Int) = text.trim().take(max)

    private fun event(kind: String, id: String, title: String, text: String, severity: String, ttl: Int, clears: List<String> = emptyList()) =
        ServiceWatchEvent(kind, id, cut(title, WatchRelay.TITLE_MAX), cut(text, WatchRelay.TEXT_MAX), severity, ttl, clears)

    fun opened(s: ServiceSession) = event("opened", openedId(s.sessionId), tr("Mantenimiento abierto"), trf("Grupo %s: %s", place(s), serviceCaseName(s.case)), "info", OTHER_TTL_S)
    fun closed(s: ServiceSession) = event("closed", endedId(s.sessionId), tr("Mantenimiento cerrado"), trf("Grupo %s: %s", place(s), serviceOutcomeName(s.outcome)), "info", OTHER_TTL_S,
        clears = listOf(questionId(s.sessionId), dataId(s.sessionId)))
    fun cancelled(s: ServiceSession) = event("cancelled", endedId(s.sessionId), tr("Mantenimiento cancelado"), trf("Grupo %s: %s", place(s), servicePhaseName("cancelled")), "info", OTHER_TTL_S,
        clears = listOf(questionId(s.sessionId), dataId(s.sessionId)))

    /** A question of the node waits for the person: the time is over, a new serial to register, or something that does not match. Stronger than the rest. */
    fun question(s: ServiceSession): ServiceWatchEvent = when (s.question) {
        "overdue" -> event("overdue", questionId(s.sessionId), tr("Tiempo superado"), trf("Grupo %s: se pasó el tiempo previsto. Hay que decidir.", place(s)), "warning", QUESTION_TTL_S)
        "serial_new" -> event("new_battery", questionId(s.sessionId), tr("Batería nueva por registrar"), trf("Grupo %s: hay una serie nueva. Léela con el QR para darla de alta.", place(s)), "warning", QUESTION_TTL_S)
        else -> event("discrepancy", questionId(s.sessionId), tr("Discrepancia en el grupo"), trf("Grupo %s: %s", place(s), serviceQuestionText(s.question)), "warning", QUESTION_TTL_S)
    }

    /** The time of a session went over without the node having asked yet. */
    fun overdue(s: ServiceSession) = event("overdue", questionId(s.sessionId), tr("Tiempo superado"), trf("Grupo %s: se pasó el tiempo previsto.", place(s)), "warning", QUESTION_TTL_S)

    /** The difference of voltage between the module and the group is over the limit. */
    fun voltage(s: ServiceSession) = event("discrepancy", questionId(s.sessionId), tr("Discrepancia en el grupo"), trf("Grupo %s: diferencia de tensión de %s mV.", place(s), s.voltageDeltaMv ?: 0), "warning", QUESTION_TTL_S)

    /** The group stopped reading (or is read only up to a battery) because of the maintenance: told softly, it is not a fault. */
    fun groupData(s: ServiceSession): ServiceWatchEvent = if (s.groupData == "partial")
        event("group_cut", dataId(s.sessionId), tr("Grupo cortado"), trf("Grupo %s: cadena cortada a partir de la batería %s (mantenimiento).", place(s), s.blindFrom ?: 1), "info", OTHER_TTL_S)
    else event("group_cut", dataId(s.sessionId), tr("Grupo cortado"), trf("Grupo %s: sin datos por mantenimiento, no es una avería.", place(s)), "info", OTHER_TTL_S)

    /** A battery that left a group in a move and is in transit: nobody took it in yet, or the second half was cancelled. */
    fun inTransit(s: ServiceSession) = event("in_transit", moveId(s.sessionId), tr("Batería en tránsito"), trf("Grupo %s: la batería salió y ninguna sesión la ha recibido todavía.", place(s)), "info", OTHER_TTL_S)

    /** An order that the node refused or did not answer. */
    fun error(orderId: String, node: String, device: String, refusal: String?) =
        event("error", errorId(orderId), tr("Error en el mantenimiento"), trf("Grupo %s/%s: %s", node, device, serviceRefusalText(refusal ?: "")), "info", OTHER_TTL_S)

    /** The alert for the alarm that a cut in the chain of a battery group raised without any session: the strongest one. */
    fun chainCutSeverity() = "critical"
}

/**
 * Follows the sessions of the server from one reading to the next and says what is new. The first reading only learns what is already there (nothing is announced for a session that was
 * open before), and what a reading brings twice is told once.
 */
class ServiceWatchTracker {
    private var seen: Map<String, ServiceSession>? = null
    private val seenOrders = mutableSetOf<String>()

    /** Forget everything: the next reading is the first one (the option of the watch was switched). */
    @Synchronized fun reset() { seen = null; seenOrders.clear() }

    @Synchronized fun update(board: ServiceBoard): List<ServiceWatchEvent> {
        val before = seen
        val now = board.sessions.associateBy { it.sessionId }
        seen = now
        val orders = board.orders.filter { it.state == "refused" || it.state == "no_answer" }
        if (before == null) { seenOrders.addAll(orders.map { it.id }); return emptyList() }
        val out = mutableListOf<ServiceWatchEvent>()
        for (s in board.sessions) {
            val prev = before[s.sessionId]
            if (prev == null) {
                if (s.open) out += ServiceWatch.opened(s)
                else continue
            } else if (prev.open && !s.open) {
                out += if (s.phase == "closed") ServiceWatch.closed(s) else ServiceWatch.cancelled(s)
                if (s.linkWarning == "no_partner" || s.linkWarning == "partner_cancelled") out += ServiceWatch.inTransit(s)
                continue
            }
            if (prev != null && !prev.open && !s.open && s.linkWarning != prev.linkWarning && (s.linkWarning == "no_partner" || s.linkWarning == "partner_cancelled")) { out += ServiceWatch.inTransit(s); continue }
            if (!s.open) continue
            val was = prev?.question ?: "none"
            if (s.question != "none" && s.question != was) out += ServiceWatch.question(s)
            else if (s.question == "none" && was != "none") out += clearOf(ServiceWatch.questionId(s.sessionId))
            if (s.question == "none" && s.overdue && prev?.overdue != true) out += ServiceWatch.overdue(s)
            if (s.question == "none" && s.voltageOver && prev?.voltageOver != true) out += ServiceWatch.voltage(s)
            if (s.groupData != "reading" && s.groupData != prev?.groupData) out += ServiceWatch.groupData(s)
            else if (s.groupData == "reading" && prev != null && prev.groupData != "reading") out += clearOf(ServiceWatch.dataId(s.sessionId))
        }
        for (o in orders) if (seenOrders.add(o.id)) out += ServiceWatch.error(o.id, o.node, o.device, o.refusal)
        return out
    }

    /** An event with no text of its own: it only takes an alert off the watch (its title and text are never sent). */
    private fun clearOf(alertId: String) = ServiceWatchEvent("clear", alertId, "", "", "info", ServiceWatch.OTHER_TTL_S, clears = listOf(alertId))
}
