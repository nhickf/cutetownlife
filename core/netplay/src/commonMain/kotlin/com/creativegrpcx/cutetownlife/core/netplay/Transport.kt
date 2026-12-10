package com.creativegrpcx.cutetownlife.core.netplay

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One client connection to a host (CTL-985): what the client [send]s, what the host sends back on [incoming] (one
 * collector; the flow ends when the connection closes, from either side), and [close]. The loopback ([LoopbackHost])
 * and the Ktor transport (CTL-993) are both this.
 */
interface Transport {
    /** Sends [message] to the host; nothing happens once the connection is closed. */
    suspend fun send(message: ClientMessage)

    /** What the host sends, in order; ends when the connection closes. Collect it once. */
    val incoming: Flow<ServerMessage>

    /** Closes the connection; the host sees a drop unless a [ClientMessage.Bye] went first. */
    suspend fun close()
}

/**
 * A [HostSession] in this process (CTL-985): every local device gets a [Transport] from [connect], and the session's
 * [Outgoing] messages go to the device they name. The host's own phone plays through one; tests open two or three. One
 * call into the session at a time (a lock), time from [now] (millis). [onChange] runs after each call, under the lock,
 * with the session (the hosting screen's players, connections and timer).
 */
class LoopbackHost(
    private val session: HostSession,
    private val now: () -> Long,
    private val onChange: (HostSession) -> Unit = {},
) {
    private val lock = Mutex()

    /** The welcomed connection of each device. */
    private val links = mutableMapOf<String, Link>()
    private var stopped = false

    /** A new connection; one already closed when the host has stopped. */
    suspend fun connect(): Transport = lock.withLock { Link().also { if (stopped) it.channel.close() } }

    /** The session's clock tick ([HostSession.onTick]): drops past their grace go away, the day timer runs. */
    suspend fun tick() = lock.withLock {
        if (!stopped) route(session.onTick(now()))
    }

    /** Closes [deviceId]'s connection as a network drop would (the device keeps its player for the grace). */
    suspend fun drop(deviceId: String) = lock.withLock {
        val link = links.remove(deviceId) ?: return@withLock
        link.channel.close()
        route(session.onDisconnect(deviceId, now()))
    }

    /** Sends [deviceId] a bye and closes its connection; its player is away at once ([HostSession.onBye]). */
    suspend fun kick(deviceId: String): Boolean = lock.withLock {
        val link = links.remove(deviceId) ?: return@withLock false
        link.channel.trySend(ServerMessage.Bye)
        link.channel.close()
        route(session.onBye(deviceId, now()))
        true
    }

    /** Stops the host: a bye to every device, every connection closed, no new ones. */
    suspend fun stop() = lock.withLock {
        stopped = true
        links.values.forEach {
            it.channel.trySend(ServerMessage.Bye)
            it.channel.close()
        }
        links.clear()
        onChange(session)
    }

    /** Reads the session under the lock. */
    suspend fun <T> read(block: (HostSession) -> T): T = lock.withLock { block(session) }

    private fun route(out: List<Outgoing>) {
        out.forEach { links[it.to]?.channel?.trySend(it.message) }
        onChange(session)
    }

    private inner class Link : Transport {
        val channel = Channel<ServerMessage>(Channel.UNLIMITED)
        var device: String? = null

        override val incoming: Flow<ServerMessage> = channel.consumeAsFlow()

        override suspend fun send(message: ClientMessage) = lock.withLock {
            if (stopped || channel.isClosedForSend) return@withLock
            val device = device
            if (message is ClientMessage.Hello && device == null) {
                hello(message)
                return@withLock
            }
            if (device == null || links[device] !== this) return@withLock
            route(session.onMessage(device, message, now()))
            if (message == ClientMessage.Bye) {
                links.remove(device)
                channel.close()
            }
        }

        private fun hello(hello: ClientMessage.Hello) {
            val out = session.onHello(hello, now())
            val first = out.firstOrNull { it.to == hello.deviceId }?.message
            if (first !is ServerMessage.Welcome) {
                out.forEach { channel.trySend(it.message) }
                channel.close()
                onChange(session)
                return
            }
            device = hello.deviceId
            // A device that comes back on a new connection replaces its old one.
            links.put(hello.deviceId, this)?.channel?.close()
            route(out)
        }

        override suspend fun close() = lock.withLock {
            val device = device
            if (channel.isClosedForSend) return@withLock
            channel.close()
            if (device != null && links[device] === this) {
                links.remove(device)
                route(session.onDisconnect(device, now()))
            }
        }
    }
}
