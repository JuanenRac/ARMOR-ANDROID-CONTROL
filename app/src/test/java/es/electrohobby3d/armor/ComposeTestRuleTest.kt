// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/ComposeTestRuleTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
package es.electrohobby3d.armor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The emulator tests must use the Compose rules of `ui.test.junit4.v2`. The older ones resume a collector on the thread that publishes, so a state published by a worker thread is
 * applied to the views from that thread; the app then fails while it closes, with an error that hides the first one. A phone does not do that.
 */
class ComposeTestRuleTest {
    private val older = Regex("""androidx\.compose\.ui\.test(\.junit4)?\.(create\w*ComposeRule|runComposeUiTest|runAndroidComposeUiTest|\*)""")

    @Test fun noEmulatorTestUsesTheOlderComposeRules() {
        val sources = File("src/androidTest/java").walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("the emulator tests were not found", sources.size >= 4)
        val found = sources.flatMap { file -> older.findAll(file.readText(Charsets.UTF_8)).map { "${file.name}: ${it.value}" }.toList() }
        assertEquals(emptyList<String>(), found)
        assertTrue(older.containsMatchIn("import androidx.compose.ui.test.junit4.createComposeRule"))
        assertTrue(!older.containsMatchIn("import androidx.compose.ui.test.junit4.v2.createComposeRule"))
        everyHiddenFieldHasAnEye()
    }

    /** Every field that hides what is typed goes through SecretField (an eye to show it and hide it again), and the words of the eye exist in the eight languages. */
    private fun everyHiddenFieldHasAnEye() {
        val bare = File("src/main/java").walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            file.readLines(Charsets.UTF_8).filter { it.contains("PasswordVisualTransformation()") && !it.trimStart().startsWith("//") && !it.contains("VisualTransformation.None") }
                .map { "${file.name}: ${it.trim()}" }
        }.toList()
        assertEquals("a password field without an eye (use SecretField)", emptyList<String>(), bare)
        val field = File("src/main/java/es/electrohobby3d/armor/SecretField.kt").readText(Charsets.UTF_8)
        assertTrue(field.contains("mutableStateOf(false)") && field.contains("visible = !visible"))
        assertTrue(field.contains("tr(\"Ocultar contraseña\")") && field.contains("tr(\"Mostrar contraseña\")"))
        for (language in listOf("en", "de", "fr", "it", "ja", "zh", "pt")) {
            val json = File("src/main/assets/i18n/$language.json").readText(Charsets.UTF_8)
            for (key in listOf("Mostrar contraseña", "Ocultar contraseña")) {
                val value = Regex("\"" + key + "\": \"([^\"]+)\"").find(json)?.groupValues?.get(1)
                assertTrue("$language lacks \"$key\"", !value.isNullOrBlank() && value != key)
            }
        }
    }
}
