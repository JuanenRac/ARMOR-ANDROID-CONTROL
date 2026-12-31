// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/PhoneDetailsTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
package es.electrohobby3d.armor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhoneDetailsTest {
    @Test fun `the address is taken as typed, with its scheme in any case and its own port`() {
        assertEquals("https://casa.example:443", ServerEndpoint.fromHostAndPort("HTTPS://casa.example", "443")?.origin)
        assertEquals("http://192.168.0.180:8090", ServerEndpoint.fromHostAndPort("192.168.0.180:8090", "8080")?.origin)
        assertFalse(ServerEndpoint.needsSecureConnection("Http://192.168.0.180"))
    }

    @Test fun `the weather map has no words of its own`() {
        val page = File("src/main/assets/weather_radar.html").readText().substringAfter("<body>")
        for (word in listOf("Lluvia", "Nubes", "Pausa", "Seguir", "No se pudo", "Mapa: ", "con error")) assertFalse(word, page.contains(word))
        val url = radarPageUrl(1.0, 2.0, "Casa")
        for (key in listOf("rain", "clouds", "pause", "play", "opacity", "errRain", "map", "errors")) assertTrue(key, url.contains("&${key}="))
    }

    @Test fun `secrets on screen hide the miniature even with the lock off`() {
        assertTrue(RecentsPrivacy.hidden(openRequired = false, secretShown = true))
        assertFalse(RecentsPrivacy.hidden(openRequired = false))
    }

    @Test fun `an alert whose alarm was closed elsewhere is taken back once`() {
        val sent = SentAlerts { 0 }
        sent.remember("a", "alarm-1", 60)
        sent.remember("b", "alarm-2", 60)
        assertEquals(listOf("a"), sent.closed(setOf("alarm-1", "alarm-9")))
        assertEquals(emptyList<String>(), sent.closed(setOf("alarm-1")))
        assertFalse(sent.isEmpty())
    }
}
