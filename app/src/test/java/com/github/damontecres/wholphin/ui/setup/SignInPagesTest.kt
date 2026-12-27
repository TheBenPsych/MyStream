package com.github.damontecres.wholphin.ui.setup

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.github.damontecres.wholphin.ui.theme.QuietLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.URL
import kotlin.concurrent.thread

/** The pages before Home (Ben 2026-12-27) */
class SignInPagesTest {
    @Test
    fun `the keys for a password's signs fill the same 36 places as the letters`() {
        assertEquals(36, PASSWORD_SIGNS.length)
        assertEquals(36, PASSWORD_SIGNS.toSet().size)
    }

    @Test
    fun `a password is dots, with the last letter readable for a moment`() {
        assertEquals("", dotsFor("", showLast = true))
        assertEquals("•••", dotsFor("abc", showLast = false))
        assertEquals("••c", dotsFor("abc", showLast = true))
    }

    @Test
    fun `a code is read in two halves`() {
        assertEquals("482 916", spaced("482916"))
        assertEquals("48291", spaced("48291"))
    }

    @Test
    fun `every line of light starts at nothing and gets all the way`() {
        repeat(5) {
            assertEquals(0f, lineAt(0f, it), 0f)
            assertEquals(1f, lineAt(1f, it), .001f)
        }
        assertTrue(lineAt(.3f, 0) > lineAt(.3f, 4))
    }

    @Test
    fun `white words can be read on the page of every picture`() {
        ProfilePicture.entries.forEach {
            val page = QuietLook.page(it.backdrop)
            assertTrue("${it.name} is too light", 1.05f / (page.luminance() + .05f) >= 7f)
        }
        // A picture with no color at all gives a gray page
        val gray = QuietLook.page(Color(0xFF808080))
        assertEquals(gray.red, gray.blue, .01f)
    }

    @Test
    fun `the phone's page asks for the address and passes it on`() {
        val heard = mutableListOf<String>()
        val page = AddressFromPhone(InetAddress.getLoopbackAddress()) { heard += it }
        assertTrue(page.open())
        val serving = thread { page.serve() }
        try {
            val url = page.url!!
            assertTrue(URL(url).readText().contains("What's the address?"))
            val send = URL(url).openConnection()
            send.doOutput = true
            send.getOutputStream().use { it.write("address=myserver.duckdns.org%3A8096".toByteArray()) }
            assertTrue(
                send
                    .getInputStream()
                    .reader()
                    .readText()
                    .contains("Look at your TV"),
            )
        } finally {
            page.close()
        }
        serving.join(2_000)
        assertTrue(!serving.isAlive)
        assertEquals(listOf("myserver.duckdns.org:8096"), heard)
    }

    @Test
    fun `nothing strange is taken for an address`() {
        assertNull(AddressFromPhone.addressIn(""))
        assertNull(AddressFromPhone.addressIn("address="))
        assertNull(AddressFromPhone.addressIn("address=two+words"))
        assertNull(AddressFromPhone.addressIn("address=" + "a".repeat(300)))
        assertNull(AddressFromPhone.addressIn("address=%zz"))
        assertNull(AddressFromPhone.readAsk("GET / HTTP/1.1".byteInputStream()))
        assertNull(AddressFromPhone.readAsk("POST / HTTP/1.1\r\nContent-Length: 99999\r\n\r\n".byteInputStream()))
    }

    @Test
    fun `an address is shown by its name`() {
        assertEquals("demo.jellyfin.org", hostOf("https://demo.jellyfin.org/stable"))
        assertEquals("tower:8096", hostOf(" tower:8096 "))
    }
}
