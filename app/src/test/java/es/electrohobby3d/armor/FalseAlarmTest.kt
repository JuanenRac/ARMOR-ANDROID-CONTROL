// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/FalseAlarmTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the false-alarm mark, the miniature of the recent apps and the copied secret.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
package es.electrohobby3d.armor

import es.electrohobby3d.armor.network.ArmorApiClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FalseAlarmTest {
    private val server = FakeServer()
    @After fun stop() = server.stop()

    @Test fun `marking and taking the mark back post what the server expects`() {
        val client = ArmorApiClient()
        client.markFalseAlarm(server.origin, "alarm ../1", true)
        client.markFalseAlarm(server.origin, "a2", null)
        assertEquals("/api/v1/alarms/alarm%20..%2F1/false-alarm", server.seen.first().rawPath)
        assertEquals(listOf("POST", "POST"), server.seen.map { it.method })
        assertEquals(listOf("{\"false_alarm\":true}", "{\"false_alarm\":null}"), server.seen.map { it.body })
    }

    @Test fun `the miniature is hidden only while opening the app asks for the lock`() {
        assertTrue(RecentsPrivacy.hidden(true))
        assertFalse(RecentsPrivacy.hidden(false))
    }

    @Test fun `the clipboard is cleared while it holds the secret or cannot be read`() {
        assertTrue(SecretClip.stillOurs("key", "key"))
        assertTrue(SecretClip.stillOurs(null, "key"))
        assertFalse(SecretClip.stillOurs("something else", "key"))
        assertEquals(60_000L, SecretClip.LIFETIME_MS)
    }
}
