// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/WatchRelay.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the alarms on a Wear OS watch: what the phone says to the watch of ARMOR-WATCH and what it does with the confirmation that comes back. Off by default.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
//
// The contract is the one of ARMOR-WATCH (docs/watch_alert_contract.json): four messages (the switch of the relay, an alert, the clear of an alert and the confirmation), a version, limits of size and
// an alert that lives at most ten minutes. The phone sends only the title and the text of a notice the person would see (never an alarm that the notices leave out, such as the duress PIN) and only
// while the person turned the option on. The confirmation from the watch is a request, not an order: the phone acts only on an alert it sent a moment ago and acknowledges it with its own session.
package es.electrohobby3d.armor

import android.content.Context
import android.os.SystemClock
import es.electrohobby3d.armor.model.SolarOverview
import es.electrohobby3d.armor.model.SolarSupply
import es.electrohobby3d.armor.model.SolarText
import es.electrohobby3d.armor.network.ArmorApi
import es.electrohobby3d.armor.tr
import org.json.JSONObject

/** Whatever carries a message to the watch: the Data Layer on a phone, a list in a test. */
fun interface WatchTransport {
    fun send(path: String, payload: String)
}

/** The alerts the phone sent and that the watch may confirm: alert id to the alarm it stands for, for a while, and never more than [CAPACITY]. */
class SentAlerts(private val now: () -> Long) {
    private class Entry(val alarmId: String, val expiresAt: Long)

    private val entries = LinkedHashMap<String, Entry>()

    @Synchronized
    fun remember(alertId: String, alarmId: String, ttlSeconds: Int) {
        entries.remove(alertId)
        entries[alertId] = Entry(alarmId, now() + ttlSeconds)
        while (entries.size > CAPACITY) entries.remove(entries.keys.first())
    }

    /** The alarm of [alertId] when the phone sent it and it has not expired; one confirmation only (the entry is used up). */
    @Synchronized
    fun take(alertId: String): String? {
        val entry = entries.remove(alertId) ?: return null
        return if (entry.expiresAt > now()) entry.alarmId else null
    }

    @Synchronized
    fun isEmpty(): Boolean = entries.isEmpty()

    /** The alerts whose alarm is among [alarmIds]: they are forgotten, and returned so that the watch can be told. */
    @Synchronized
    fun closed(alarmIds: Set<String>): List<String> {
        val alerts = entries.filter { it.value.alarmId in alarmIds }.keys.toList()
        alerts.forEach(entries::remove)
        return alerts
    }

    companion object {
        const val CAPACITY = 32
    }
}

object WatchRelay {
    const val PROTOCOL_VERSION = 1
    const val PATH_TO_WATCH = "/armor/alert"
    const val PATH_TO_PHONE = "/armor/alert/ack"

    /** The capability this app declares and the watch looks for; the watch app declares [CAPABILITY_WATCH]. */
    const val CAPABILITY_PHONE = "armor_phone_alerts"
    const val CAPABILITY_WATCH = "armor_watch_alerts"

    /**
     * The nodes a message goes to: those that declare the capability of the watch app, or, when none does (an older build of the watch app), the nodes that
     * are connected. The Data Layer delivers a message to the app of the same package name and signature on the other node.
     */
    fun <N> targets(capable: Collection<N>, connected: Collection<N>): List<N> = if (capable.isNotEmpty()) capable.toList() else connected.toList()
    const val TITLE_MAX = 60
    const val TEXT_MAX = 160
    const val CRITICAL_TTL_S = 600
    const val OTHER_TTL_S = 120
    private const val PREFERENCES = "armor-watch"
    private const val ENABLED = "relay"
    private const val ID_MAX = 64

    /** The alerts that can still be confirmed from the watch. */
    val sent = SentAlerts { System.currentTimeMillis() / 1000 }

    @Volatile
    var transport: WatchTransport? = null

    fun enabled(context: Context): Boolean = context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getBoolean(ENABLED, false)

    /** Switches the option; the watch is told at once, and what it shows is forgotten when the option goes off. */
    fun setEnabled(context: Context, on: Boolean) {
        context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().putBoolean(ENABLED, on).apply()
        service.reset()   // what changed while the option was off is not told when it comes back on
        transportFor(context).send(PATH_TO_WATCH, relayMessage(on))
    }

    /** What the phone follows of the battery service mode, to tell the watch every event of it. */
    val service = ServiceWatchTracker()

    /** The sessions of the server as they are now: every new event of the mode goes to the watch as an alert (never one that asks for a confirmation), only while the option of the watch is on. */
    fun onServiceBoard(context: Context, board: es.electrohobby3d.armor.model.ServiceBoard) {
        if (!enabled(context)) return
        val events = service.update(board)
        if (events.isEmpty()) return
        val link = transportFor(context)
        link.send(PATH_TO_WATCH, relayMessage(true))
        events.forEach { event -> serviceMessages(event).forEach { link.send(PATH_TO_WATCH, it) } }
    }

    /** One look of the background watch at the battery service mode; a server without it, or an account that may not read it, is left for the next turn. */
    fun refreshService(context: Context, client: ArmorApi, origin: String) {
        if (!enabled(context)) return
        runCatching { client.serviceBoard(origin) }.onSuccess { onServiceBoard(context, it) }
    }

    /** While an alert waits on the watch: looks whether its alarm was confirmed or closed somewhere else, and takes it off the watch. */
    fun followAlarms(context: Context, client: ArmorApi, origin: String) {
        if (!enabled(context) || sent.isEmpty()) return
        val (active, recent) = runCatching { client.alarms(origin) }.getOrNull() ?: return
        val done = (active.filter { it.acknowledgedBy != null } + recent).map { it.id }.toSet()
        sent.closed(done).forEach { transportFor(context).send(PATH_TO_WATCH, clearMessage(it)) }
    }

    /** The messages of one event: what it takes off the watch first, then the alert itself (an event that only clears has no alert). */
    fun serviceMessages(event: ServiceWatchEvent): List<String> =
        event.clears.map { clearMessage(it) } + if (event.kind == "clear") emptyList() else listOfNotNull(serviceAlertMessage(event))

    /** The alert of an event of the mode: it never asks for a confirmation, the watch only warns. Null when it has nothing to say. */
    fun serviceAlertMessage(event: ServiceWatchEvent): String? {
        if (event.title.isEmpty() || event.text.isEmpty() || !validId(event.alertId)) return null
        return JSONObject().put("type", "alert").put("protocolVersion", PROTOCOL_VERSION).put("alertId", event.alertId).put("severity", event.severity)
            .put("title", event.title).put("text", event.text).put("needsAck", false).put("ttlSeconds", event.ttlSeconds).toString()
    }

    private fun transportFor(context: Context): WatchTransport = transport ?: DataLayerTransport.of(context)

    /** A notice of the phone, as an alert for the watch (a no-op while the option is off, and for a notice the person chose not to see). */
    fun onNotice(context: Context, notice: AlarmNotice) {
        if (!enabled(context)) return
        if (NoticePreferences.load(context).decide(notice) == NoticeDecision.HIDE) return
        val message = alertMessage(notice) ?: return
        val link = transportFor(context)
        link.send(PATH_TO_WATCH, relayMessage(true))   // a watch that started again is off until the phone says otherwise
        notice.alarmId?.let { sent.remember(alertId(notice), it, ttlOf(notice)) }
        link.send(PATH_TO_WATCH, message)
    }

    fun severityOf(severity: String): String = when (severity) {
        "critical" -> "critical"
        "high" -> "warning"
        else -> "info"
    }

    private fun ttlOf(notice: AlarmNotice): Int = if (notice.severity == "critical") CRITICAL_TTL_S else OTHER_TTL_S

    fun validId(id: String): Boolean = id.isNotEmpty() && id.length <= ID_MAX && id.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '-' }

    /** The id of the alert: the alarm the notice tells about, or a number of the notice. */
    fun alertId(notice: AlarmNotice): String = if (notice.code == "solar_chain_cut") ServiceWatch.chainCutId(notice.id) else notice.alarmId?.takeIf { validId(it) } ?: "n${notice.id.coerceAtLeast(0)}"

    fun relayMessage(on: Boolean): String = JSONObject().put("type", "relay").put("protocolVersion", PROTOCOL_VERSION).put("enabled", on).toString()

    fun clearMessage(alertId: String): String = JSONObject().put("type", "alert_clear").put("protocolVersion", PROTOCOL_VERSION).put("alertId", alertId).toString()

    /** What became of a confirmation of the watch: true, the server took it; false, it was not carried out. */
    fun resultMessage(alertId: String, done: Boolean): String = JSONObject().put("type", "alert_result").put("protocolVersion", PROTOCOL_VERSION).put("alertId", alertId).put("done", done).toString()

    /** What the watch is told after a confirmation, in order: the outcome, and after a success that the alert is over. */
    fun answers(alertId: String, done: Boolean): List<String> = if (done) listOf(resultMessage(alertId, true), clearMessage(alertId)) else listOf(resultMessage(alertId, false))

    /** The alert message of a notice, or null when it has nothing to say (the watch refuses an empty title or text). */
    fun alertMessage(notice: AlarmNotice): String? {
        val title = notice.title.trim().take(TITLE_MAX)
        val text = notice.text.trim().take(TEXT_MAX)
        if (title.isEmpty() || text.isEmpty()) return null
        // a cut in the chain of a battery group is an event of the service mode too, and the strongest one: the watch raises its notification with the strongest vibration
        val cut = notice.code == "solar_chain_cut"
        return JSONObject().put("type", "alert").put("protocolVersion", PROTOCOL_VERSION).put("alertId", alertId(notice)).put("severity", if (cut) ServiceWatch.chainCutSeverity() else severityOf(notice.severity))
            .put("title", title).put("text", text).put("needsAck", !cut && notice.alarmId != null && validId(notice.alarmId)).put("ttlSeconds", if (cut) CRITICAL_TTL_S else ttlOf(notice)).toString()
    }

    /**
     * The very short solar view for the watch: where the house is fed from, the panels, the energy of the day and the battery of one inverter, or a line per inverter. Only what
     * is being read now (no example, nothing old); null when there is nothing to say. Display only.
     */
    fun solarMessage(overview: SolarOverview): String? {
        val live = overview.devices.filter { it.inverter != null && !it.stale && !it.example }
        if (live.isEmpty()) return null
        val lines = if (live.size == 1) {
            val r = live[0].inverter!!
            listOfNotNull(
                SolarSupply.text(SolarSupply.house(r, false)),
                "${tr("Total FV")} ${SolarText.watts(r.pvW)}",
                r.energy?.pvTodayWh?.let { "${tr("Energía solar de hoy")} ${String.format(java.util.Locale.US, "%.2f kWh", it / 1000)}" },
                "${tr("Batería")} ${SolarText.percent(r.batteryPercent)}",
            )
        } else live.map { "${it.name}: ${SolarSupply.text(SolarSupply.house(it.inverter!!, false))}, ${SolarText.watts(it.inverter.pvW)}" }
        return JSONObject().put("type", "solar").put("protocolVersion", PROTOCOL_VERSION).put("title", tr("La casa se alimenta de").take(TITLE_MAX))
            .put("text", lines.joinToString("\n").take(TEXT_MAX)).put("ttlSeconds", CRITICAL_TTL_S).toString()
    }

    /** The least time between two reads of the solar equipment made only for the watch: half of the life of the view, so it is renewed before it expires without asking at the pace of the alarms. */
    const val SOLAR_EVERY_MS = CRITICAL_TTL_S * 500L

    @Volatile
    private var solarAt: Long? = null

    /** Whether the background watch should read the solar equipment again at [now] (a monotonic time in milliseconds), [last] being the last read or send (null: none yet). */
    fun solarDue(last: Long?, now: Long): Boolean = last == null || now - last >= SOLAR_EVERY_MS

    /**
     * One look of the background watch: while the option of the watch is on and the view is due, reads the solar equipment and sends it. Nothing is asked of the server otherwise.
     * A server that does not answer is left for the next turn.
     */
    fun refreshSolar(context: Context, client: ArmorApi, origin: String) {
        if (!enabled(context)) return
        val now = SystemClock.elapsedRealtime()
        if (!solarDue(solarAt, now)) return
        solarAt = now
        runCatching { client.solar(origin) }.onSuccess { onSolar(context, it) }
    }

    /** Sends the solar view while the option of the watch is on. */
    fun onSolar(context: Context, overview: SolarOverview) {
        if (!enabled(context)) return
        val message = solarMessage(overview) ?: return
        solarAt = SystemClock.elapsedRealtime()   // a view just sent by the screen is not read again from the background
        val link = transportFor(context)
        link.send(PATH_TO_WATCH, relayMessage(true))
        link.send(PATH_TO_WATCH, message)
    }

    /** The alert id of a confirmation from the watch, or null when the text is not one (strict: the type, the version and nothing else that is not expected). */
    fun parseAck(text: String): String? {
        if (text.length > 512) return null
        val obj = try { JSONObject(text) } catch (_: Exception) { return null }
        if (obj.opt("type") != "alert_ack" || obj.opt("protocolVersion") != PROTOCOL_VERSION) return null
        val id = obj.opt("alertId") as? String ?: return null
        return id.takeIf { validId(it) }
    }

    /** What the phone does with a confirmation that came from the watch: the alarm to acknowledge, once, or null (not enabled, an alert the phone did not send, one that expired or one already used). */
    fun alarmToAcknowledge(enabled: Boolean, text: String): Pair<String, String>? {
        if (!enabled) return null
        val alertId = parseAck(text) ?: return null
        val alarm = sent.take(alertId) ?: return null
        return alertId to alarm
    }
}
