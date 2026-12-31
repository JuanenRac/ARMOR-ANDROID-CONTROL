// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/TypedSecretsTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
package es.electrohobby3d.armor

import org.junit.Assert.assertEquals
import org.junit.Test

class TypedSecretsTest {
    @Test
    fun `what is typed survives a rotation and is forgotten when the field is closed`() {
        val typed = TypedSecrets()
        typed.field("a").value = "secret"
        typed.left("a", redrawing = true)
        assertEquals("secret", typed.field("a").value)
        val held = typed.field("a")
        typed.left("a", redrawing = false)
        assertEquals("", held.value)
        assertEquals("", typed.field("a").value)
    }

    @Test
    fun `each field has its own text and closing the window forgets all of them`() {
        val typed = TypedSecrets()
        typed.field("a").value = "one"
        typed.field("b").value = "two"
        assertEquals("one", typed.field("a").value)
        val held = typed.field("b")
        typed.onCleared()
        assertEquals("", held.value)
        assertEquals("", typed.field("a").value)
    }
}
