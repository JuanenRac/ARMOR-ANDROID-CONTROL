// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/model/BatteryService.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the battery service mode as the phone needs it: the order of the phases (the table of the shared contract, the same one the node and the server follow), the two
// stickers (the one on a battery and the one on the slot of a group), what the person is told before a module is taken away, the questions of the node and what may answer them, the book
// of batteries by serial number and the move of a battery from a group to another as two linked sessions. Pure: tested on a computer. Nothing here talks to a battery.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor.model

import org.json.JSONArray
import org.json.JSONObject

object ServicePhases {
    val ALL = listOf("preparing", "group_off", "removed", "rewired", "group_on", "verifying", "awaiting_answer", "closed", "cancelled")
    val FINAL = setOf("closed", "cancelled")
    /** The phases a step order moves an open session to (the others are reached by the node, by closing or by cancelling). */
    val STEP_TARGETS = listOf("group_off", "removed", "rewired", "group_on", "verifying")
    /** The cases a person opens for a module that stays in its group or is added; moving a battery between groups is the two linked cases [MOVE_OUT] and [MOVE_IN]. */
    val CASES = listOf("short", "long", "swap", "add")
    const val MOVE_OUT = "move_out"
    const val MOVE_IN = "move_in"
    val ALL_CASES = CASES + listOf(MOVE_OUT, MOVE_IN)

    /** The table of the shared contract (service_phases.json): which phase may follow which. */
    val TRANSITIONS: Map<String, List<String>> = mapOf(
        "preparing" to listOf("group_off", "cancelled"),
        "group_off" to listOf("removed", "cancelled"),
        "removed" to listOf("rewired", "group_on", "cancelled"),
        "rewired" to listOf("removed", "group_on", "cancelled"),
        "group_on" to listOf("verifying", "cancelled"),
        "verifying" to listOf("closed", "awaiting_answer", "group_off", "cancelled"),
        "awaiting_answer" to listOf("verifying", "closed", "group_off", "cancelled"),
        "closed" to emptyList(),
        "cancelled" to emptyList(),
    )
    val CASE_PATH: Map<String, List<String>> = mapOf(
        "short" to listOf("preparing", "group_off", "removed", "group_on", "verifying", "closed"),
        "long" to listOf("preparing", "group_off", "removed", "rewired", "group_on", "verifying", "closed"),
        "swap" to listOf("preparing", "group_off", "removed", "group_on", "verifying", "awaiting_answer", "verifying", "closed"),
        "add" to listOf("preparing", "group_off", "removed", "group_on", "verifying", "awaiting_answer", "verifying", "closed"),
        "move_out" to listOf("preparing", "group_off", "removed", "rewired", "group_on", "verifying", "closed"),
        "move_in" to listOf("preparing", "group_off", "removed", "group_on", "verifying", "closed"),
    )
    val CASE_OUTCOMES: Map<String, List<String>> = mapOf("short" to listOf("reinstated"), "long" to listOf("retired"), "swap" to listOf("replaced", "reinstated"), "add" to listOf("added"), "move_out" to listOf("moved_out", "reinstated"), "move_in" to listOf("moved_in"))
    val QUESTION_ANSWERS: Map<String, List<String>> = mapOf(
        "overdue" to listOf("keep_waiting", "leave_retired"),
        "serial_new" to listOf("new_battery", "missing_battery", "check_cable"),
        "serial_missing" to listOf("missing_battery", "check_cable"),
        "count_mismatch" to listOf("missing_battery", "check_cable"),
        "voltage_mismatch" to listOf("accept_voltage", "check_cable"),
        "cable_check" to listOf("check_cable", "missing_battery"),
        "serial_conflict" to listOf("check_cable"),
    )
    /** What the list says of the link of a move: the battery left and nobody took it in yet, the other half is still open, or the other half was cancelled and the battery is still in transit. */
    val LINK_WARNINGS = listOf("no_partner", "partner_open", "partner_cancelled")
    const val MAX_EXPECTED_MINUTES = 43200

    fun isOpen(phase: String): Boolean = phase !in FINAL
    fun nextSteps(phase: String): List<String> = TRANSITIONS[phase].orEmpty().filter { it in STEP_TARGETS }
    fun answersFor(question: String): List<String> = QUESTION_ANSWERS[question].orEmpty()

    /** The step the case normally takes next; null where the node moves by itself (verifying, awaiting an answer) or the session is over. */
    fun expectedStep(case: String, phase: String): String? {
        if (!isOpen(phase) || phase == "awaiting_answer") return null
        val path = CASE_PATH[case] ?: return null
        val next = path.getOrNull(path.indexOf(phase) + 1) ?: return null
        return next.takeIf { it in STEP_TARGETS && it in TRANSITIONS[phase].orEmpty() }
    }

    /** The phases of the path of a case, once each. */
    fun pathOf(case: String): List<String> = CASE_PATH[case].orEmpty().distinct()

    /** The place of the phase in the path of its case, and how many phases the path has. */
    fun progress(case: String, phase: String): Pair<Int, Int> {
        val path = pathOf(case)
        return Pair(if (phase == "cancelled") 0 else path.indexOf(phase).coerceAtLeast(0), path.size)
    }
}

/** A sticker read with the camera. */
sealed class Scanned {
    data class Battery(val brand: String, val serial: String) : Scanned()
    data class Slot(val node: String, val device: String, val position: Int) : Scanned()
    object Other : Scanned()
}

/** The two stickers: ARMOR-BAT:<brand>:<serial> on a battery and ARMOR-SLOT:<node>:<group>:<position> on the slot of a group. The position is where the module sits on the chain (its bus address). */
object ServiceCodes {
    const val BATTERY_PREFIX = "ARMOR-BAT:"
    const val SLOT_PREFIX = "ARMOR-SLOT:"
    private const val MAX_FIELD = 64
    private val NAME = Regex("^[a-z0-9_-]+$")
    private const val HEX = "0123456789ABCDEF"

    private fun plain(byte: Int) = byte > 0x20 && byte < 0x7f && byte != 0x3a && byte != 0x25

    private fun escape(field: String): String = buildString {
        for (b in field.toByteArray(Charsets.UTF_8)) {
            val v = b.toInt() and 0xff
            if (plain(v)) append(v.toChar()) else { append('%'); append(HEX[v shr 4]); append(HEX[v and 15]) }
        }
    }

    private fun unescape(field: String): String? {
        if (field.isEmpty()) return null
        val bytes = java.io.ByteArrayOutputStream()
        var at = 0
        while (at < field.length) {
            val c = field[at]
            if (c == '%') {
                val pair = field.substring(at + 1, minOf(at + 3, field.length))
                if (pair.length != 2 || !pair.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
                bytes.write(pair.toInt(16)); at += 3
            } else if (c.code < 0x80 && plain(c.code)) { bytes.write(c.code); at += 1 } else return null
            if (bytes.size() > MAX_FIELD) return null
        }
        return try {
            Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                .decode(java.nio.ByteBuffer.wrap(bytes.toByteArray())).toString()
        } catch (_: java.nio.charset.CharacterCodingException) { null }
    }

    /** The brand as the server names it: lowercase letters and digits, any other run a single "-"; "unknown" when nothing is left. */
    fun brandId(maker: String?): String = (maker ?: "").lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "unknown" }

    fun encodeBattery(brand: String, serial: String): String? {
        if (brand.isEmpty() || serial.isEmpty() || brand.toByteArray(Charsets.UTF_8).size > MAX_FIELD || serial.toByteArray(Charsets.UTF_8).size > MAX_FIELD) return null
        return BATTERY_PREFIX + escape(brand) + ":" + escape(serial)
    }

    fun decodeBattery(text: String?): Scanned.Battery? {
        if (text == null || text.length <= BATTERY_PREFIX.length || !text.startsWith(BATTERY_PREFIX)) return null
        val parts = text.substring(BATTERY_PREFIX.length).split(":")
        if (parts.size != 2) return null
        val brand = unescape(parts[0]) ?: return null
        val serial = unescape(parts[1]) ?: return null
        return Scanned.Battery(brand, serial)
    }

    fun encodeSlot(node: String, device: String, position: Int): String? =
        if (!NAME.matches(node) || !NAME.matches(device) || position < 1 || position > 16) null else "$SLOT_PREFIX$node:$device:$position"

    /** The node, group and position of a slot sticker; null for anything else (a leading zero, another case, a fourth colon, a position outside 1 to 16). */
    fun decodeSlot(text: String?): Scanned.Slot? {
        if (text == null || !text.startsWith(SLOT_PREFIX)) return null
        val parts = text.substring(SLOT_PREFIX.length).split(":")
        if (parts.size != 3 || !parts[2].all { it in '0'..'9' } || parts[2].isEmpty() || parts[2].length > 3) return null
        val position = parts[2].toInt()
        return if (encodeSlot(parts[0], parts[1], position) == text) Scanned.Slot(parts[0], parts[1], position) else null
    }

    fun classify(text: String?): Scanned = decodeBattery(text) ?: decodeSlot(text) ?: Scanned.Other
}

/** The modules a group reports, in the order of the chain: the group is a battery port of a node and each module has its address on the bus. */
data class ServiceModule(val n: Int, val serial: String?, val voltageV: Double?)
data class ServiceGroup(val node: String, val device: String, val name: String, val brand: String, val modules: List<ServiceModule>, val example: Boolean) {
    val key: String get() = "$node/$device"
    val master: Int? get() = modules.firstOrNull()?.n
    fun moduleBySerial(serial: String): ServiceModule? = modules.firstOrNull { it.serial != null && it.serial.equals(serial, ignoreCase = true) }
}

data class ChainEffect(val warnings: List<String>, val blindFrom: Int?, val blindTo: Int?, val blindCount: Int)

object ServiceRules {
    /** The groups of batteries the nodes report, with their modules in the order of the chain. */
    fun groups(solar: SolarOverview?): List<ServiceGroup> = solar?.devices.orEmpty().filter { it.battery != null }.map { device ->
        val reading = device.battery!!
        ServiceGroup(
            device.nodeId, device.device, device.name.ifBlank { device.device }, ServiceCodes.brandId(reading.manufacturer),
            reading.stack.sortedBy { it.number }.map { ServiceModule(it.number, it.serial.ifBlank { null }, it.voltageV) }, device.example,
        )
    }.sortedBy { it.key }

    /** What taking the module at [position] away does to the group: always the current and the switching off and on; the master takes the whole group's communication with it; a module of the middle
     *  cuts the chain from it to the last one (and a bridge of the communication cable can close the gap); a module that goes back, or a new one, needs its voltage checked. */
    fun chainEffect(group: ServiceGroup, position: Int, case: String): ChainEffect {
        val warnings = mutableListOf("current_flowing", "power_cycle_required")
        val last = group.modules.lastOrNull()?.n ?: position
        val master = group.master == position
        val adding = case == "add" || case == ServicePhases.MOVE_IN   // a module that comes in takes nothing away from the chain
        if (!adding && master) warnings += "master_removal"
        val blindFrom = if (adding) null else if (master) group.modules.firstOrNull()?.n else if (position < last) position else null
        if (blindFrom != null && !master) warnings += "chain_cut"
        if (!adding && !master && position < last) warnings += "bridge_possible"
        warnings += "voltage_check_needed"
        val count = if (blindFrom == null) 0 else group.modules.count { it.n >= blindFrom }
        return ChainEffect(warnings, blindFrom, if (blindFrom == null) null else last, count)
    }

    /** What does not match between what the person chose and what the stickers say. Nothing blocks: a sticker can be wrong or missing, so the person is told. */
    fun checkRemoval(node: String, device: String, position: Int, serial: String?, brand: String?, slot: Scanned.Slot?, battery: Scanned.Battery?): List<String> {
        val problems = mutableListOf<String>()
        if (slot != null && (slot.node != node || slot.device != device)) problems += "slot_other_group"
        else if (slot != null && slot.position != position) problems += "slot_other_position"
        if (battery != null && serial != null && !battery.serial.equals(serial, ignoreCase = true)) problems += "battery_other_serial"
        else if (battery != null && !brand.isNullOrEmpty() && brand != "unknown" && !battery.brand.equals(brand, ignoreCase = true)) problems += "battery_other_brand"
        return problems
    }

    data class NewBattery(val ok: Boolean, val serial: String? = null, val reason: String? = null)

    /** Can the new battery be registered with what was scanned? The answer alone is not enough: its sticker has to be read, with the camera of the phone when the screen has none, and never typed.
     *  A serial that another battery already has (in this group, in any group, or in the book as installed or in service) is a conflict: nothing is registered. */
    fun newBatteryReady(scanned: Scanned?, current: Collection<String>, elsewhere: Collection<String> = emptyList()): NewBattery {
        if (scanned == null) return NewBattery(false, reason = "no_scan")
        if (scanned !is Scanned.Battery) return NewBattery(false, reason = "not_battery")
        if (!serialSendable(scanned.serial)) return NewBattery(false, reason = "unsendable")
        if (current.any { it.equals(scanned.serial, true) }) return NewBattery(false, reason = "already_in_group")
        if (elsewhere.any { it.equals(scanned.serial, true) }) return NewBattery(false, reason = "serial_conflict")
        return NewBattery(true, scanned.serial)
    }

    /** The serials that other batteries have and that a new one must not repeat: those of every group and the ones of the book that are installed or in service, except [except] (the module being moved or put back). */
    fun serialsInUse(groups: List<ServiceGroup>, book: List<BookEntry>, except: String? = null): Set<String> =
        (groups.flatMap { g -> g.modules.mapNotNull { it.serial } } + book.filter { it.status != "retired" }.map { it.serial })
            .filter { except == null || !it.equals(except, true) }.toSet()

    private val SERIAL = Regex("^[A-Za-z0-9_-]{1,24}$")
    private val BRAND = Regex("^[a-z0-9][a-z0-9_-]{0,31}$")
    /** A serial that fits the contract: 1 to 24 of letters, digits, - and _; and the reserved prefix only as a well formed key of the owner (the prefix in capitals and something after it). */
    fun serialSendable(serial: String) = SERIAL.matches(serial) && (!isReserved(serial) || isSynthetic(serial))
    fun brandSendable(brand: String) = BRAND.matches(brand)

    /** The key of the batteries that have no serial the BMS gives (ANT, CAN, Turbo Energy): the owner makes one up, it starts with the reserved prefix and travels on the sticker like a serial. */
    const val SYNTHETIC_PREFIX = "SYN-"
    /** Starts with the reserved prefix in any case: no real serial may. */
    fun isReserved(serial: String) = serial.take(SYNTHETIC_PREFIX.length).uppercase() == SYNTHETIC_PREFIX
    /** A key made up by the owner: the prefix in capitals and at least one character after it. */
    fun isSynthetic(serial: String) = serial.startsWith(SYNTHETIC_PREFIX) && serial.length > SYNTHETIC_PREFIX.length
    fun syntheticKey(text: String): String? = (SYNTHETIC_PREFIX + text.trim().replace(Regex("[^A-Za-z0-9_-]+"), "-").trim('-')).takeIf { it.length > SYNTHETIC_PREFIX.length && serialSendable(it) }

    /** Seconds as "1 h 05 min" / "12 min" / "45 s". */
    fun durationText(seconds: Long): String {
        val total = seconds.coerceAtLeast(0)
        if (total < 60) return "$total s"
        val minutes = total / 60
        if (minutes < 60) return "$minutes min"
        val hours = minutes / 60
        val days = hours / 24
        return if (days >= 1) "$days d ${hours % 24} h" else "$hours h ${(minutes % 60).toString().padStart(2, '0')} min"
    }

    /** The reminder for a session that has gone over its time is shown on the screen, once an hour (and when it first goes over); never as an alarm or a notification of the phone. */
    fun reminderDue(session: ServiceSession, nowMs: Long, lastShownMs: Long?, reminderMinutes: Int = 60): Boolean {
        if (!ServicePhases.isOpen(session.phase)) return false
        val over = session.overdue || (session.expectedS != null && session.expectedS > 0 && session.elapsedS > session.expectedS)
        if (!over) return false
        return lastShownMs == null || nowMs - lastShownMs >= reminderMinutes.coerceAtLeast(1) * 60_000L
    }

    /** What a role may open: an operator may open and close the stops that bring the same battery back and the addition of one; to retire a battery (long, swap, leave retired) an administrator is needed. */
    fun casesFor(isAdmin: Boolean): List<String> = if (isAdmin) ServicePhases.CASES + ServicePhases.MOVE_OUT else listOf("short", "add")
    fun answersAllowed(question: String, isAdmin: Boolean): List<String> = ServicePhases.answersFor(question).filter { isAdmin || it != "leave_retired" }

    /** Search the book of batteries by serial, brand, model, place or status. */
    fun searchBook(book: List<BookEntry>, query: String): List<BookEntry> {
        val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return book
        return book.filter { e -> val hay = listOfNotNull(e.serial, e.brand, e.model, e.node, e.device, e.status).joinToString(" ").lowercase(); words.all { hay.contains(it) } }
    }
}

data class ServiceSettings(val maxVoltageDeltaMv: Int = 500, val reminderMinutes: Int = 60, val reminderOn: String = "screen")

data class ServiceSession(
    val node: String, val device: String, val sessionId: String, val case: String, val phase: String, val groupData: String, val blindFrom: Int?, val elapsedS: Long, val expectedS: Long?,
    val overdue: Boolean, val question: String, val outcome: String?, val by: String?, val atMs: Long, val origin: String?, val voltageDeltaMv: Int?, val voltageOver: Boolean,
    val overdueS: Long?, val reconciled: Boolean, val batterySerial: String?, val batteryBrand: String?, val position: Int?, val masterInvolved: Boolean?, val bridge: Boolean?,
    val warnings: List<String>, val modulesExpected: List<String>, val modulesSeen: List<Pair<Int, String>>, val reason: String?,
    /** The module is a key the owner made up (SYN-), the other half of a move, what the list says of that link, and the serials seen twice or taken somewhere else. */
    val synthetic: Boolean = false, val linkSessionId: String? = null, val linkWarning: String? = null, val serialConflict: List<String> = emptyList(),
) {
    val open: Boolean get() = ServicePhases.isOpen(phase)
    val key: String get() = "$node/$device"
}

data class ServiceOrder(val id: String, val node: String, val device: String, val op: String, val sessionId: String, val state: String, val refusal: String?, val busyBy: String?, val atMs: Long, val by: String)
data class ServiceBoard(val enabled: Boolean, val settings: ServiceSettings, val sessions: List<ServiceSession>, val orders: List<ServiceOrder>)

data class BookEvent(val kind: String, val atMs: Long, val by: String?, val node: String?, val device: String?, val position: Int?, val reason: String?, val otherSerial: String?, val sessionId: String? = null, val fromNode: String? = null, val fromDevice: String? = null)
data class BookEntry(val serial: String, val brand: String?, val model: String?, val status: String, val node: String?, val device: String?, val position: Int?, val cycles: Int?, val healthPercent: Int?, val events: List<BookEvent>, val synthetic: Boolean = false)

object ServiceParser {
    private fun JSONObject.str(name: String): String? = if (has(name) && !isNull(name)) opt(name)?.toString() else null
    private fun JSONObject.int(name: String): Int? = if (has(name) && !isNull(name)) (opt(name) as? Number)?.toInt() else null
    private fun JSONObject.long(name: String): Long? = if (has(name) && !isNull(name)) (opt(name) as? Number)?.toLong() else null
    private fun JSONArray?.objects(): List<JSONObject> = buildList { if (this@objects != null) for (i in 0 until length()) optJSONObject(i)?.let(::add) }
    private fun JSONArray?.strings(): List<String> = buildList { if (this@strings != null) for (i in 0 until length()) (opt(i) as? String)?.let(::add) }

    fun settings(o: JSONObject?): ServiceSettings = if (o == null) ServiceSettings() else ServiceSettings(o.int("max_voltage_delta_mv") ?: 500, o.int("reminder_minutes") ?: 60, o.str("reminder_on") ?: "screen")

    fun session(o: JSONObject): ServiceSession? {
        val node = o.str("node") ?: o.str("node_id") ?: return null
        val device = o.str("device") ?: return null
        val sessionId = o.str("session_id") ?: return null
        val case = o.str("case") ?: return null
        val phase = o.str("phase") ?: return null
        val battery = o.opt("battery")
        val serial = if (battery is JSONObject) battery.str("serial") else if (battery is String) battery else null
        val brand = (battery as? JSONObject)?.str("brand")
        return ServiceSession(
            node, device, sessionId, case, phase, o.str("group_data") ?: "reading", o.int("blind_from"), o.long("elapsed_s") ?: 0, o.long("expected_s"), o.optBoolean("overdue"),
            o.str("question") ?: "none", o.str("outcome"), o.str("by"), o.long("at_ms") ?: 0, o.str("origin"), o.int("voltage_delta_mv"), o.optBoolean("voltage_over"), o.long("overdue_s"),
            o.optBoolean("reconciled"), serial, brand, o.int("position"), if (o.has("master_involved")) o.optBoolean("master_involved") else null, if (o.has("bridge")) o.optBoolean("bridge") else null,
            o.optJSONArray("warnings").strings(), o.optJSONArray("modules_expected").strings(),
            o.optJSONArray("modules_seen").objects().mapNotNull { m -> val n = m.int("n"); val s = m.str("serial"); if (n != null && s != null) Pair(n, s) else null }, o.str("reason"),
            o.optBoolean("synthetic") || (battery as? JSONObject)?.optBoolean("synthetic") == true, o.str("link_session_id"), o.str("link_warning"), o.optJSONArray("serial_conflict").strings(),
        )
    }

    fun order(o: JSONObject): ServiceOrder? = ServiceOrder(
        o.str("id") ?: return null, o.str("node") ?: return null, o.str("device") ?: return null, o.str("op") ?: return null, o.str("session_id") ?: "", o.str("state") ?: "waiting",
        o.str("refusal"), o.str("busy_by"), o.long("at_ms") ?: 0, o.str("by") ?: "",
    )

    fun board(root: JSONObject): ServiceBoard = ServiceBoard(
        root.optBoolean("enabled"), settings(root.optJSONObject("settings")),
        root.optJSONArray("sessions").objects().mapNotNull(::session), root.optJSONArray("orders").objects().mapNotNull(::order),
    )

    fun book(root: JSONObject): List<BookEntry> = root.optJSONArray("batteries").objects().mapNotNull { e ->
        BookEntry(
            e.str("serial") ?: return@mapNotNull null, e.str("brand"), e.str("model"), e.str("status") ?: "installed", e.str("node"), e.str("device"), e.int("position"), e.int("cycles"), e.int("health_percent"),
            e.optJSONArray("events").objects().map { v -> BookEvent(v.str("kind") ?: "note", v.long("at_ms") ?: 0, v.str("by"), v.str("node"), v.str("device"), v.int("position"), v.str("reason"), v.str("other_serial"), v.str("session_id"), v.str("from_node"), v.str("from_device")) },
            e.optBoolean("synthetic"),
        )
    }
}

/** The orders the phone gives (the body of POST /api/v1/solar/service). The server publishes them to the node; nothing is ever sent to a battery. */
object ServiceOrders {
    private fun base(node: String, device: String, op: String, sessionId: String?) = JSONObject().put("node", node).put("device", device).put("op", op).also { if (sessionId != null) it.put("session_id", sessionId) }

    /** [link] is the other half of a move: the move_in names its move_out (required), a move_out may name the move_in that is expected; never with another case. */
    fun start(node: String, device: String, case: String, expectedMinutes: Int, serial: String?, brand: String?, position: Int?, bridge: Boolean = false, link: String? = null): JSONObject {
        require(case in ServicePhases.ALL_CASES) { "unknown case" }
        require(expectedMinutes in 1..ServicePhases.MAX_EXPECTED_MINUTES) { "minutes out of range" }
        val moving = case == ServicePhases.MOVE_OUT || case == ServicePhases.MOVE_IN
        require(link == null || moving) { "the link goes only with the cases of a move" }
        require(case != ServicePhases.MOVE_IN || (link != null && serial != null && position != null)) { "a move_in names its move_out and the battery that comes in" }
        require(link == null || Regex("^[0-9a-f]{16}$").matches(link)) { "the link is a session id" }
        val o = base(node, device, "start", null).put("case", case).put("expected_minutes", expectedMinutes).put("origin", "phone")
        if (case != "add" && serial != null && position != null) {
            require(ServiceRules.serialSendable(serial)) { "the serial does not fit the contract" }
            val battery = JSONObject().put("serial", serial)
            if (ServiceRules.isSynthetic(serial)) battery.put("synthetic", true)   // a key the owner made up says so
            if (!brand.isNullOrEmpty() && brand != "unknown") { require(ServiceRules.brandSendable(brand)); battery.put("brand", brand) }
            o.put("battery", battery).put("position", position)
        }
        if ((case == "long" || case == ServicePhases.MOVE_OUT) && bridge) o.put("bridge", true)
        if (link != null) o.put("link_session_id", link)
        return o
    }

    fun step(node: String, device: String, sessionId: String, to: String): JSONObject { require(to in ServicePhases.STEP_TARGETS); return base(node, device, "step", sessionId).put("to", to) }
    fun close(node: String, device: String, sessionId: String): JSONObject = base(node, device, "close", sessionId)
    fun cancel(node: String, device: String, sessionId: String, reason: String = "cancelled from the phone"): JSONObject = base(node, device, "cancel", sessionId).put("reason", reason)
    fun extend(node: String, device: String, sessionId: String, minutes: Int): JSONObject { require(minutes in 1..ServicePhases.MAX_EXPECTED_MINUTES); return base(node, device, "extend", sessionId).put("add_minutes", minutes) }

    /** The answer of the person; the new battery goes with the serial read from its sticker, and says so (serial_source "qr"): typing it is never enough. */
    fun answer(node: String, device: String, sessionId: String, answer: String, scanned: Scanned.Battery? = null): JSONObject {
        require(answer in ServicePhases.QUESTION_ANSWERS.values.flatten())
        val o = base(node, device, "answer", sessionId).put("answer", answer)
        if (answer == "new_battery") {
            requireNotNull(scanned) { "the new battery needs its sticker read" }
            require(ServiceRules.serialSendable(scanned.serial)) { "the serial does not fit the contract" }
            o.put("serial", scanned.serial).put("serial_source", "qr")
        }
        return o
    }
}

/** A battery that left a group in a move and has not been taken in by another one yet: its move_out is closed and the server says nobody took it in (or the second half was cancelled). */
data class PendingMove(val outSessionId: String, val serial: String, val brand: String?, val synthetic: Boolean, val fromNode: String, val fromDevice: String, val warning: String)

/**
 * Moving a battery from a group (or node) to another is two linked sessions of the shared contract: a move_out in the group it leaves and a move_in in the group it goes to, the same serial in both,
 * the field link_session_id naming the other one. The server keeps the link, so a move survives the phone being closed: what is pending is read from the list of sessions, not kept here.
 */
object ServiceMoves {
    fun pending(sessions: List<ServiceSession>): List<PendingMove> = sessions.filter {
        it.case == ServicePhases.MOVE_OUT && it.phase == "closed" && it.outcome == "moved_out" && it.batterySerial != null && (it.linkWarning == "no_partner" || it.linkWarning == "partner_cancelled")
    }.map { PendingMove(it.sessionId, it.batterySerial!!, it.batteryBrand, it.synthetic, it.node, it.device, it.linkWarning!!) }

    /** The move_out and the move_in that are open at this moment, found by their link (what the screen shows as one move). */
    fun halves(sessions: List<ServiceSession>): List<Pair<ServiceSession, ServiceSession?>> =
        sessions.filter { it.open && it.case == ServicePhases.MOVE_OUT }.map { out -> out to sessions.firstOrNull { it.case == ServicePhases.MOVE_IN && (it.linkSessionId == out.sessionId || out.linkSessionId == it.sessionId) } }

    /** The addresses of a group that are free, the next one after the last first: where a module that comes in may go (the address is on its slot's sticker). */
    fun freeAddresses(group: ServiceGroup): List<Int> {
        val used = group.modules.map { it.n }.toSet()
        val last = group.modules.lastOrNull()?.n ?: 0
        return ((last + 1)..16).filter { it !in used } + (1..last).filter { it !in used }
    }

    /** Can this battery be put into the destination: its sticker has been read and says the serial that left. Never typed. */
    fun inReady(move: PendingMove, scanned: Scanned?): ServiceRules.NewBattery {
        if (scanned == null) return ServiceRules.NewBattery(false, reason = "no_scan")
        if (scanned !is Scanned.Battery) return ServiceRules.NewBattery(false, reason = "not_battery")
        if (!scanned.serial.equals(move.serial, ignoreCase = true)) return ServiceRules.NewBattery(false, reason = "other_battery")
        return ServiceRules.NewBattery(true, move.serial)
    }

    /** The order that opens the second half; null when the sticker does not say the battery that left. */
    fun moveInOrder(move: PendingMove, toNode: String, toDevice: String, address: Int, minutes: Int, scanned: Scanned?): JSONObject? {
        if (!inReady(move, scanned).ok || address !in 1..16) return null
        return ServiceOrders.start(toNode, toDevice, ServicePhases.MOVE_IN, minutes, move.serial, move.brand, address, link = move.outSessionId)
    }
}
