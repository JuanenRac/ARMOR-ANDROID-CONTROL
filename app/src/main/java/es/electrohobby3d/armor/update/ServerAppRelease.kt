// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/update/ServerAppRelease.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - what ARMOR-SERVER says it holds of the Android apps, and the messages that hand the watch app to the watch.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
//
// No Android class here, so every decision is tested on a computer.
package es.electrohobby3d.armor.update

import org.json.JSONException
import org.json.JSONObject

/** One app the server offers (GET /api/v1/apps). [certSha256] holds the SHA-256 of its signing certificates. */
data class ServerApp(val app: String, val packageName: String, val versionName: String, val versionCode: Long, val size: Long, val sha256: String, val certSha256: Set<String>)

object ServerAppParser {
    const val PHONE = "phone"
    const val WATCH = "watch"
    const val SIZE_MAX = 1024L * 1024 * 1024
    private val hex = Regex("^[0-9a-f]{64}$")
    private val versionName = Regex("^[0-9A-Za-z][0-9A-Za-z.+-]{0,40}$")

    /** The apps of the answer; empty when the option is off. An entry that cannot be trusted as written is left out. */
    fun parse(answer: JSONObject): List<ServerApp> {
        if (!answer.optBoolean("enabled", false)) return emptyList()
        val list = answer.optJSONArray("apps") ?: return emptyList()
        return (0 until list.length()).mapNotNull { index ->
            val one = list.optJSONObject(index) ?: return@mapNotNull null
            val app = one.opt("app") as? String ?: return@mapNotNull null
            val name = one.opt("version_name") as? String ?: return@mapNotNull null
            val packageName = one.opt("package_name") as? String ?: return@mapNotNull null
            val code = one.optLong("version_code", 0)
            val size = one.optLong("size", 0)
            val digest = (one.opt("sha256") as? String).orEmpty()
            val certificates = one.optJSONArray("cert_sha256")
            val signers = if (certificates == null) emptySet() else (0 until certificates.length()).mapNotNull { certificates.opt(it) as? String }.filter { hex.matches(it) }.toSet()
            if ((app != PHONE && app != WATCH) || !versionName.matches(name) || code < 1 || size !in 1..SIZE_MAX || !hex.matches(digest) || signers.isEmpty()) null
            else ServerApp(app, packageName, name, code, size, digest, signers)
        }
    }

    /** The phone app of the server when it is worth offering: the same application, a higher version code and signed with a certificate of the installed one. */
    fun newerPhone(apps: List<ServerApp>, packageName: String, installedCode: Long, installedSigners: Set<String>): ServerApp? =
        apps.firstOrNull { it.app == PHONE && it.packageName == packageName && it.versionCode > installedCode && it.certSha256.any { one -> one in installedSigners } }

    /** The watch app of the server when it could be handed to a watch from this phone: the Data Layer only joins apps of one id and one certificate. */
    fun watch(apps: List<ServerApp>, packageName: String, installedSigners: Set<String>): ServerApp? =
        apps.firstOrNull { it.app == WATCH && it.packageName == packageName && it.certSha256.any { one -> one in installedSigners } }
}

/** What the watch answered about an offer. */
data class WatchUpdateReply(val status: String, val versionCode: Long, val installedVersionName: String)

/** The messages of docs/watch_update_contract.json, the phone's side. */
object WatchUpdateProtocol {
    const val VERSION = 1
    const val PATH_OFFER = "/armor/update/offer"
    const val PATH_STATE = "/armor/update/state"
    const val PATH_APK = "/armor/update/apk"
    const val RAW_MAX = 512
    const val SIZE_MAX = 200L * 1024 * 1024
    const val SEND = "send"
    const val NOT_NEWER = "not_newer"
    const val REFUSED = "refused"
    const val READY = "ready"
    const val FAILED = "failed"
    val statuses = setOf(SEND, NOT_NEWER, REFUSED, READY, FAILED)

    /** The offer of [app], or null when the contract does not allow it (too large, or a version code a watch cannot read). */
    fun offer(app: ServerApp): String? {
        if (app.size > SIZE_MAX || app.versionCode > Int.MAX_VALUE) return null
        return JSONObject()
            .put("type", "update_offer")
            .put("protocolVersion", VERSION)
            .put("versionName", app.versionName)
            .put("versionCode", app.versionCode)
            .put("size", app.size)
            .put("sha256", app.sha256)
            .toString()
    }

    /** The answer in [raw], or null when it is not one of the contract. Never throws. */
    fun parseReply(raw: String): WatchUpdateReply? {
        if (raw.length > RAW_MAX) return null
        val message = try { JSONObject(raw) } catch (_: JSONException) { return null }
        if (message.opt("type") != "update_state" || message.opt("protocolVersion") != VERSION) return null
        val status = message.opt("status") as? String ?: return null
        val code = message.optLong("versionCode", 0)
        val installed = message.opt("installedVersionName") as? String ?: return null
        if (status !in statuses || code < 1) return null
        return WatchUpdateReply(status, code, installed.take(41))
    }
}
