package com.creativegrpcx.cutetownlife.core.netplay

import java.net.DatagramSocket
import java.net.SocketException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** Announce and hear it on 127.0.0.1 (CTL-984); skipped when the sandbox has no UDP. */
class LoopbackDiscoveryTest {
    @Test
    fun anAnnouncementIsHeardOnLoopback() {
        val port = freeUdpPort() ?: return println("LoopbackDiscoveryTest skipped: no UDP here")
        assertTrue(Discovery.available)
        val sent = Announcement("world-1", "Bagong Nayon", "Nhick", 2, 4, "0.1.0", password = true, port = 4040)
        val heard = runBlocking {
            val announcer = launch { Discovery.announce({ sent }, port = port, address = "127.0.0.1") }
            try {
                // Announced once a second: the listener hears the next one within a few.
                withTimeoutOrNull(5_000) { Discovery.listen(port).first() }
            } catch (e: SocketException) {
                println("LoopbackDiscoveryTest skipped: $e")
                return@runBlocking SKIPPED
            } finally {
                announcer.cancel()
            }
        }
        if (heard === SKIPPED) return
        assertNotNull(heard, "nothing heard on 127.0.0.1:$port")
        assertEquals(sent, heard.announcement)
        assertEquals("127.0.0.1", heard.address)
    }

    private fun freeUdpPort(): Int? = try {
        DatagramSocket(0).use { it.localPort }
    } catch (_: SocketException) {
        null
    }

    private companion object {
        val SKIPPED = Heard("", Announcement("x", "x", "x", 0, 1, "0"))
    }
}
