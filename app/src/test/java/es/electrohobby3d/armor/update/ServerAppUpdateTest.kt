// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/update/ServerAppUpdateTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
package es.electrohobby3d.armor.update

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/** What the server offers and what is said to the watch: the decisions, without a phone. */
class ServerAppUpdateTest {
    private val mine = "a".repeat(64)
    private val other = "b".repeat(64)
    private val id = "es.electrohobby3d.armor"

    private fun entry(app: String = "phone", code: Long = 78, signer: String = mine) = JSONObject()
        .put("app", app).put("package_name", id).put("version_name", "0.8.1.6").put("version_code", code).put("size", 4_000_000).put("sha256", "c".repeat(64))
        .put("cert_sha256", JSONArray().put(signer)).put("source", "upload").put("added_at", 1)

    private fun answer(vararg entries: JSONObject, enabled: Boolean = true) = JSONObject().put("enabled", enabled).put("max_bytes", 1).put("apps", JSONArray(entries.toList()))

    @Test fun aServerWithTheOptionOffOffersNothing() {
        assertEquals(emptyList<ServerApp>(), ServerAppParser.parse(answer(entry(), enabled = false)))
        assertEquals(emptyList<ServerApp>(), ServerAppParser.parse(JSONObject()))
    }

    @Test fun anEntryThatCannotBeCheckedIsLeftOut() {
        val bad = listOf(entry().put("sha256", "short"), entry().put("cert_sha256", JSONArray()), entry().put("version_code", 0), entry().put("size", 0), entry(app = "tablet"), entry().put("version_name", "../x"))
        for (one in bad) assertEquals(one.toString(), emptyList<ServerApp>(), ServerAppParser.parse(answer(one)))
        assertEquals(1, ServerAppParser.parse(answer(entry())).size)
    }

    @Test fun onlyANewerAppSignedLikeThisOneIsOffered() {
        fun newer(one: JSONObject, installed: Long = 77) = ServerAppParser.newerPhone(ServerAppParser.parse(answer(one)), id, installed, setOf(mine))
        assertEquals(78L, newer(entry())?.versionCode)
        assertNull(newer(entry(), installed = 78))
        assertNull(newer(entry(), installed = 79))
        assertNull(newer(entry(signer = other)))
        assertNull(newer(entry(app = "watch")))
        assertNull(newer(entry().put("package_name", "com.example.other")))
        val apps = ServerAppParser.parse(answer(entry(app = "watch", code = 6)))
        assertEquals(6L, ServerAppParser.watch(apps, id, setOf(mine))?.versionCode)
        assertNull(ServerAppParser.watch(apps, id, setOf(other)))
    }

    // The contract of the update of the watch (docs/watch_update_contract.json) is one file kept identically in ARMOR-WATCH and here.
    private val contract = JSONObject(listOf(File("../docs/watch_update_contract.json"), File("docs/watch_update_contract.json")).first { it.exists() }.readText())

    @Test fun theNamesAndLimitsAreThoseOfTheContract() {
        val paths = contract.getJSONObject("paths")
        assertEquals(paths.getString("offer"), WatchUpdateProtocol.PATH_OFFER)
        assertEquals(paths.getString("state"), WatchUpdateProtocol.PATH_STATE)
        assertEquals(paths.getString("apk"), WatchUpdateProtocol.PATH_APK)
        assertEquals(contract.getJSONObject("limits").getInt("rawMax"), WatchUpdateProtocol.RAW_MAX)
        assertEquals(contract.getJSONObject("limits").getLong("sizeMax"), WatchUpdateProtocol.SIZE_MAX)
        assertEquals(contract.getJSONObject("statuses").keys().asSequence().toSet(), WatchUpdateProtocol.statuses)
    }

    @Test fun theOfferIsWrittenAsTheContractShowsIt() {
        val example = contract.getJSONArray("valid").getJSONObject(0)
        val release = ServerApp("watch", id, example.getString("versionName"), example.getLong("versionCode"), example.getLong("size"), example.getString("sha256"), setOf(mine))
        val written = JSONObject(WatchUpdateProtocol.offer(release)!!)
        assertEquals(example.keys().asSequence().toSet(), written.keys().asSequence().toSet())
        for (key in example.keys()) assertEquals(key, example.get(key).toString(), written.get(key).toString())
        assertNull(WatchUpdateProtocol.offer(release.copy(size = WatchUpdateProtocol.SIZE_MAX + 1)))
    }

    @Test fun theAnswersOfTheContractAreReadAndTheBadOnesAreNot() {
        val valid = contract.getJSONArray("valid")
        for (index in 0 until valid.length()) {
            val example = valid.getJSONObject(index)
            if (example.getString("type") == "update_state") assertNotNull(example.toString(), WatchUpdateProtocol.parseReply(example.toString()))
        }
        val invalid = contract.getJSONArray("invalid")
        for (index in 0 until invalid.length()) assertNull(invalid.getJSONObject(index).getString("why"), WatchUpdateProtocol.parseReply(invalid.getJSONObject(index).toString()))
        assertNull(WatchUpdateProtocol.parseReply("not json"))
    }
}
