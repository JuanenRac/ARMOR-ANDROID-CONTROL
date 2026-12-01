package es.electrohobby3d.armor

import org.junit.Assert.assertFalse
import org.junit.Test

/** The messages the app raises itself reach the person as phrases of the tables, not as the internal English text. */
class FriendlyMessagesTest {
    @Test fun theInternalMessagesAreRewritten() {
        listOf("This server was reached over https before: plain http to it is refused", "The energy accounting answered something else").forEach { raw ->
            assertFalse(Friendly.message(raw)!!.contains(raw))
        }
    }
}
