// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/test/java/es/electrohobby3d/armor/update/SignerCheckTest.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
package es.electrohobby3d.armor.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignerCheckTest {
    @Test fun aCertificateHasAStableSha256InLowercaseHexadecimal() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", SignerCheck.digest("abc".toByteArray()))
        assertEquals(64, SignerCheck.digest(ByteArray(0)).length)
    }

    @Test fun anotherKeyIsAMismatch() {
        assertTrue(SignerCheck.mismatch(setOf("aa"), setOf("bb")))
        assertTrue(SignerCheck.mismatch(setOf("aa", "cc"), setOf("bb")))
    }

    @Test fun theSameKeyOrARotatedLineageIsNot() {
        assertFalse(SignerCheck.mismatch(setOf("aa"), setOf("aa")))
        assertFalse(SignerCheck.mismatch(setOf("aa"), setOf("aa", "bb")))   // the new package was rotated from the key installed
        assertFalse(SignerCheck.mismatch(setOf("aa", "bb"), setOf("bb")))   // the installed one was rotated to the key of the package
    }

    @Test fun whatCannotBeReadIsLeftToAndroid() {
        assertFalse(SignerCheck.mismatch(emptySet(), setOf("bb")))
        assertFalse(SignerCheck.mismatch(setOf("aa"), emptySet()))
        assertFalse(SignerCheck.mismatch(emptySet(), emptySet()))
    }
}
