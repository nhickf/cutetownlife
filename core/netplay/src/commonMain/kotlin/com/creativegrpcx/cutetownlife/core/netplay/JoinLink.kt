package com.creativegrpcx.cutetownlife.core.netplay

/**
 * The join link the host's QR code holds (D-1001): `ctl://join?h=<host>&p=<port>&w=<world id>&v=<game version>`.
 * It never holds the password: [parse] refuses a link with any other key, so one can't ride along.
 */
data class JoinLink(val host: String, val port: Int = DEFAULT_PORT, val worldId: String, val version: String) {
    init {
        require(validHost(host)) { "bad host '$host'" }
        require(port in PORTS) { "bad port $port" }
        require(worldId.isNotBlank()) { "no world id" }
        require(version.isNotBlank()) { "no version" }
    }

    /** The link as text, each value percent-encoded. */
    fun format(): String = "$PREFIX?h=${encode(host)}&p=$port&w=${encode(worldId)}&v=${encode(version)}"

    companion object {
        private const val PREFIX = "ctl://join"
        private val PORTS = 1..65_535
        private val KEYS = setOf("h", "p", "w", "v")
        private const val UNRESERVED = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
        private const val HEX = "0123456789ABCDEF"

        /**
         * The link in [text], or null when it isn't one: another scheme or path, a key other than h, p, w and v (a
         * password), a key twice, no host, world or version, a port that isn't 1..65535 (missing: [DEFAULT_PORT]), or
         * bad percent-encoding.
         */
        fun parse(text: String): JoinLink? {
            val trimmed = text.trim()
            if (!trimmed.startsWith("$PREFIX?")) return null
            val query = trimmed.removePrefix("$PREFIX?")
            if (query.isEmpty()) return null
            val values = mutableMapOf<String, String>()
            for (pair in query.split('&')) {
                val at = pair.indexOf('=')
                if (at <= 0) return null
                val key = pair.substring(0, at)
                if (key !in KEYS || key in values) return null
                values[key] = decode(pair.substring(at + 1)) ?: return null
            }
            val host = values["h"] ?: return null
            val worldId = values["w"] ?: return null
            val version = values["v"] ?: return null
            val port = values["p"]?.let { p -> p.toIntOrNull()?.takeIf { p.all(Char::isDigit) } ?: return null }
                ?: DEFAULT_PORT
            if (!validHost(host) || port !in PORTS || worldId.isBlank() || version.isBlank()) return null
            return JoinLink(host, port, worldId, version)
        }

        /** A host name or an IPv4 address: letters, digits, dots, hyphens; no spaces or ports. */
        private fun validHost(host: String): Boolean =
            host.isNotEmpty() && host.length <= 253 && host.all { it.isLetterOrDigit() || it == '.' || it == '-' }

        private fun encode(value: String): String = buildString {
            for (byte in value.encodeToByteArray()) {
                val c = (byte.toInt() and 0xFF).toChar()
                if (byte >= 0 && c in UNRESERVED) {
                    append(c)
                } else {
                    val b = byte.toInt() and 0xFF
                    append('%').append(HEX[b shr 4]).append(HEX[b and 0xF])
                }
            }
        }

        private fun decode(value: String): String? {
            val bytes = ArrayList<Byte>(value.length)
            var i = 0
            while (i < value.length) {
                val c = value[i]
                when {
                    c == '%' -> {
                        if (i + 2 >= value.length) return null
                        val hi = HEX.indexOf(value[i + 1].uppercaseChar())
                        val lo = HEX.indexOf(value[i + 2].uppercaseChar())
                        if (hi < 0 || lo < 0) return null
                        bytes.add(((hi shl 4) or lo).toByte())
                        i += 3
                    }

                    c in UNRESERVED -> {
                        bytes.add(c.code.toByte())
                        i++
                    }

                    else -> return null
                }
            }
            return bytes.toByteArray().decodeToString()
        }
    }
}
