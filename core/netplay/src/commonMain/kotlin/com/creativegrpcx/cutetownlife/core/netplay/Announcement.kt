package com.creativegrpcx.cutetownlife.core.netplay

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The UDP port hosts announce on and the Join screen listens on (CTL-984); the game itself is on [DEFAULT_PORT]. */
const val DISCOVERY_PORT = 4041

/** A host announces once this often while hosting (CTL-984). */
const val ANNOUNCE_EVERY_MILLIS = 1_000L

/** A game nobody has heard of for this long leaves the Join list (CTL-984). */
const val NEARBY_EXPIRES_MILLIS = 5_000L

/** An announcement never takes more than this in a datagram (CTL-984); a bigger one is not an announcement. */
const val MAX_ANNOUNCEMENT_BYTES = 512

/**
 * What a host says on the Wi-Fi once a second (CTL-984, D-1002's "On this Wi-Fi"): the world, the host's name, the
 * players n of [maxPlayers], its versions, whether it has a password, and the [port] it plays on. The Join list's tag
 * comes from it ([tagFor]). [app] tells our datagrams from anyone else's on the same port.
 *
 * Its encoded size stays under [MAX_ANNOUNCEMENT_BYTES]: every text is short ([MAX_ID_CHARS], [MAX_VERSION_CHARS],
 * [MAX_NAME_CHARS]) and has no control characters, so a character takes at most 3 bytes in UTF-8 or as a JSON escape.
 */
@Serializable
data class Announcement(
    val worldId: String,
    val worldName: String,
    val hostName: String,
    val players: Int,
    val maxPlayers: Int,
    val gameVersion: String,
    val protocolVersion: Int = PROTOCOL_VERSION,
    val password: Boolean = false,
    val port: Int = DEFAULT_PORT,
    val app: String = APP,
) {
    init {
        require(validText(worldId, MAX_ID_CHARS)) { "bad world id" }
        require(validText(gameVersion, MAX_VERSION_CHARS)) { "bad game version" }
        require(validText(worldName, MAX_NAME_CHARS)) { "bad world name" }
        require(validText(hostName, MAX_NAME_CHARS)) { "bad host name" }
        require(maxPlayers in 1..MAX_PLAYERS_LIMIT) { "bad max players $maxPlayers" }
        require(players in 0..MAX_PLAYERS_LIMIT) { "bad players $players" }
        require(protocolVersion in 0..MAX_PROTOCOL) { "bad protocol $protocolVersion" }
        require(port in 1..65_535) { "bad port $port" }
        require(app == APP) { "not ours" }
    }

    /** The host's versions, to compare with this game's. */
    val versions: Versions get() = Versions(gameVersion, protocolVersion)

    /**
     * The Join list's tag for a game running [local] (D-1002), in this order: [NearbyTag.NeedsVersion] when the
     * versions differ, [NearbyTag.Full] at [maxPlayers], [NearbyTag.Password]; null: open to join.
     */
    fun tagFor(local: Versions): NearbyTag? = when {
        versions != local -> NearbyTag.NeedsVersion(gameVersion)
        players >= maxPlayers -> NearbyTag.Full
        password -> NearbyTag.Password
        else -> null
    }

    /** The announcement as a datagram's bytes (UTF-8 JSON), never more than [MAX_ANNOUNCEMENT_BYTES]. */
    fun encode(): ByteArray = json.encodeToString(serializer(), this).encodeToByteArray()

    companion object {
        /** Marks our datagrams. */
        const val APP = "cutetownlife"

        /** A world's or a host's name is cut to this ([fitName]; the game's names are 16 letters at most). */
        const val MAX_NAME_CHARS = 24
        const val MAX_ID_CHARS = 32
        const val MAX_VERSION_CHARS = 16
        private const val MAX_PLAYERS_LIMIT = 99
        private const val MAX_PROTOCOL = 9_999

        private val json = Json {
            encodeDefaults = true
            ignoreUnknownKeys = true
        }

        private fun validText(text: String, max: Int) =
            text.isNotBlank() && text.length <= max && text.none { it.isISOControl() }

        /** A name as an announcement may carry it: control characters dropped, cut to [MAX_NAME_CHARS]. */
        fun fitName(name: String): String = name.filterNot { it.isISOControl() }.take(MAX_NAME_CHARS).let {
            // Never leave half a surrogate pair at the cut.
            if (it.isNotEmpty() && it.last().isHighSurrogate()) it.dropLast(1) else it
        }

        /**
         * The announcement in a datagram's [bytes], or null when it isn't one: too big, not JSON, another app's, or
         * a value out of range. Never throws.
         */
        fun decode(bytes: ByteArray): Announcement? {
            if (bytes.isEmpty() || bytes.size > MAX_ANNOUNCEMENT_BYTES) return null
            return try {
                json.decodeFromString(serializer(), bytes.decodeToString())
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }
}

/** A tag on a game in the Join list (D-1002): Password, Full or Needs v0.2.0; the last two can't be joined. */
sealed interface NearbyTag {
    val joinable: Boolean

    data object Password : NearbyTag {
        override val joinable = true
    }

    data object Full : NearbyTag {
        override val joinable = false
    }

    /** The host runs [gameVersion] (or another protocol): "Needs v0.2.0". */
    data class NeedsVersion(val gameVersion: String) : NearbyTag {
        override val joinable = false
    }
}
