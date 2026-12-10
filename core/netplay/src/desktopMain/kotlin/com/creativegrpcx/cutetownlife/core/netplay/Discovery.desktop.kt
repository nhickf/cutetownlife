package com.creativegrpcx.cutetownlife.core.netplay

import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** The JVM's discovery (CTL-984): plain UDP broadcast, for desktop and the server. */
actual object Discovery {
    /** How long a listening read blocks before it checks for cancellation. */
    private const val READ_TIMEOUT_MILLIS = 250

    actual val available: Boolean = true

    actual suspend fun announce(current: () -> Announcement, port: Int, address: String) {
        withContext(Dispatchers.IO) {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                val target = InetAddress.getByName(address)
                while (isActive) {
                    try {
                        val bytes = current().encode()
                        socket.send(DatagramPacket(bytes, bytes.size, target, port))
                    } catch (_: IOException) {
                        // No network right now (Wi-Fi off, no route): try again next second.
                    }
                    delay(ANNOUNCE_EVERY_MILLIS)
                }
            }
        }
    }

    actual fun listen(port: Int): Flow<Heard> = flow {
        DatagramSocket(null).use { socket ->
            // Several listeners on one machine (two game windows) may share the port.
            socket.reuseAddress = true
            socket.broadcast = true
            socket.soTimeout = READ_TIMEOUT_MILLIS
            socket.bind(InetSocketAddress(port))
            val buffer = ByteArray(MAX_ANNOUNCEMENT_BYTES + 1)
            while (true) {
                currentCoroutineContext().ensureActive()
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                val announcement =
                    Announcement.decode(packet.data.copyOfRange(packet.offset, packet.offset + packet.length))
                        ?: continue
                val from = packet.address?.hostAddress ?: continue
                emit(Heard(from, announcement))
            }
        }
    }.flowOn(Dispatchers.IO)
}
