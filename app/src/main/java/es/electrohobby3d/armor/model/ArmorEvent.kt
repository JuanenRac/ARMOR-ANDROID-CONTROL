// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/model/ArmorEvent.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - event history models and parsing.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor.model

import org.json.JSONObject

/**
 * One line of the server's event history: an alert-level, node-status, camera, security-mode, device or alarm change.
 * [subject] is the node, camera, device or alarm source id ("" for a mode change). For an alarm event [to] is its state
 * ("raised", "acknowledged", "cleared"), [severity] and [code] say how serious and what about, and [sourceType] where it came from.
 */
data class ArmorEvent(
    val id: Long,
    val at: String,
    val type: String,
    val subject: String,
    val from: String?,
    val to: String?,
    val targets: Int?,
    val mode: String?,
    val severity: String? = null,
    val code: String? = null,
    val sourceType: String? = null,
    val field: String? = null,
    /** A raised alarm the server says must not be announced ("known", "silenced"). */
    val quiet: String? = null,
    /** The notice level, 1 to 10 (10 the most serious); null from a server without notice levels. */
    val level: Int? = null,
    /** Why the server did not tell it at once: "level", "muted" or "grouped". */
    val held: String? = null,
    /** A summary of repeated alarms: how many, and from how many places. */
    val count: Int? = null,
    val devices: Int? = null,
    /** The alarm an event of kind alarm is about, when the server said which. */
    val alarmId: String? = null,
)

/** Reachability of a camera as seen by the server's watchdog: "unknown", "online" or "offline". */
data class CameraHealth(val id: String, val status: String)

object EventParser {
    private val KNOWN = setOf("alert", "node", "camera", "mode", "device", "alarm")

    /** An event from the server's JSON, or null when it is not a well-formed known event (never trusted blindly). */
    fun parse(json: JSONObject): ArmorEvent? {
        val id = json.optLong("id", -1)
        val type = json.optStr("type")
        if (id < 1 || type !in KNOWN) return null
        if (type == "alarm" && es.electrohobby3d.armor.AlarmPolicy.isSilent(json.optStr("code"))) return null   // the alarm of a duress PIN is not part of the history of a phone
        val subject = when (type) {
            "node", "alert" -> json.optStr("node_id")
            "camera" -> json.optStr("camera_id")
            "device" -> json.optStr("device_id")
            "alarm" -> json.optStr("source")
            else -> ""
        }
        if (type != "mode" && subject.isBlank()) return null
        fun text(key: String): String? = if (json.isNull(key) || !json.has(key)) null else json.opt(key)?.toString()?.ifBlank { null }
        fun number(key: String): Int? = if (json.isNull(key) || !json.has(key)) null else json.optInt(key, 0).takeIf { it > 0 }
        return when (type) {
            "alarm" -> ArmorEvent(
                id = id, at = json.optStr("at"), type = type, subject = subject, from = null, to = text("state"), targets = null, mode = null,
                severity = text("severity"), code = text("code"), sourceType = text("source_type"), quiet = text("quiet"),
                level = number("level"), held = text("held"), count = number("count"), devices = number("devices"), alarmId = text("alarm_id"),
            )
            "device" -> ArmorEvent(
                id = id, at = json.optStr("at"), type = type, subject = subject, from = text("from"), to = text("to"), targets = null, mode = null,
                code = text("kind"), field = text("field"),
            )
            else -> ArmorEvent(
                id = id, at = json.optStr("at"), type = type, subject = subject,
                from = text("from"), to = text("to"),
                targets = if (json.has("targets")) json.optInt("targets") else null,
                mode = text("mode"), quiet = text("quiet"), level = number("level"), held = text("held"),
            )
        }
    }
}
