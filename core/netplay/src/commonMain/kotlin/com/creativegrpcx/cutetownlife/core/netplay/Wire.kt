package com.creativegrpcx.cutetownlife.core.netplay

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * The messages as JSON text (CTL-981): one message a frame. Sealed types carry their kind in `type`, as the saves do.
 * Decoding never throws: text that isn't a message comes back null and the connection drops it.
 */
object Wire {
    val json: Json = Json {
        encodeDefaults = true
        classDiscriminator = "type"
    }

    fun encode(message: ClientMessage): String = json.encodeToString(ClientMessage.serializer(), message)

    fun encode(message: ServerMessage): String = json.encodeToString(ServerMessage.serializer(), message)

    /** A client's message, or null when [text] isn't one. */
    fun decodeClient(text: String): ClientMessage? =
        decodeOrNull { json.decodeFromString(ClientMessage.serializer(), text) }

    /** A host's message, or null when [text] isn't one. */
    fun decodeServer(text: String): ServerMessage? =
        decodeOrNull { json.decodeFromString(ServerMessage.serializer(), text) }

    private inline fun <T> decodeOrNull(decode: () -> T): T? = try {
        decode()
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
