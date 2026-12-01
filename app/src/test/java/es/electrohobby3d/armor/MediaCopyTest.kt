package es.electrohobby3d.armor

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** A file of the library is copied whole, and one longer than the limit is refused. */
class MediaCopyTest {
    private val bytes = ByteArray(200_000) { it.toByte() }

    @Test fun aFileWithinTheLimitIsCopiedWhole() {
        val out = ByteArrayOutputStream()
        copyUpTo(ByteArrayInputStream(bytes), out, bytes.size.toLong())
        assertArrayEquals(bytes, out.toByteArray())
    }

    @Test fun aLongerFileIsRefused() {
        assertThrows(IOException::class.java) { copyUpTo(ByteArrayInputStream(bytes), ByteArrayOutputStream(), bytes.size - 1L) }
    }
}
