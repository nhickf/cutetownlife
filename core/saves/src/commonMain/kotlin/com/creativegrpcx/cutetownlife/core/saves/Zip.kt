package com.creativegrpcx.cutetownlife.core.saves

import okio.BufferedSink
import okio.BufferedSource
import okio.IOException

/**
 * Just enough zip for an exported slot: stored (uncompressed) entries with a CRC-32, readable by any unzip tool.
 * [read] takes back what [write] writes; a compressed entry or a streamed one (data descriptor) is refused.
 */
internal object Zip {
    private const val LOCAL_HEADER = 0x04034b50
    private const val CENTRAL_HEADER = 0x02014b50
    private const val END_OF_CENTRAL = 0x06054b50
    private const val VERSION = 20
    private const val STORED = 0
    private const val UTF8_NAMES = 1 shl 11
    private const val DATA_DESCRIPTOR = 1 shl 3

    // 1980-01-01 00:00, the earliest date a zip holds: entries carry no clock time, so the same slot zips the same.
    private const val DOS_DATE = (1 shl 5) or 1

    /** A save is far below this; anything bigger isn't one of ours. */
    private const val MAX_ENTRY_BYTES = 64L * 1024 * 1024

    fun write(sink: BufferedSink, entries: List<Pair<String, ByteArray>>) {
        var offset = 0L
        val central = okio.Buffer()
        for ((name, data) in entries) {
            val nameBytes = name.encodeToByteArray()
            val crc = crc32(data)
            sink.writeIntLe(LOCAL_HEADER)
            sink.writeShortLe(VERSION).writeShortLe(UTF8_NAMES).writeShortLe(STORED)
            sink.writeShortLe(0).writeShortLe(DOS_DATE)
            sink.writeIntLe(crc).writeIntLe(data.size).writeIntLe(data.size)
            sink.writeShortLe(nameBytes.size).writeShortLe(0)
            sink.write(nameBytes).write(data)

            central.writeIntLe(CENTRAL_HEADER)
            central.writeShortLe(VERSION).writeShortLe(VERSION).writeShortLe(UTF8_NAMES).writeShortLe(STORED)
            central.writeShortLe(0).writeShortLe(DOS_DATE)
            central.writeIntLe(crc).writeIntLe(data.size).writeIntLe(data.size)
            central.writeShortLe(nameBytes.size).writeShortLe(0).writeShortLe(0) // name, extra, comment
            central.writeShortLe(0).writeShortLe(0).writeIntLe(0) // disk, internal and external attributes
            central.writeIntLe(offset.toInt())
            central.write(nameBytes)
            offset += 30 + nameBytes.size + data.size
        }
        val centralSize = central.size
        sink.writeAll(central)
        sink.writeIntLe(END_OF_CENTRAL)
        sink.writeShortLe(0).writeShortLe(0).writeShortLe(entries.size).writeShortLe(entries.size)
        sink.writeIntLe(centralSize.toInt()).writeIntLe(offset.toInt()).writeShortLe(0)
    }

    /** The entries of a zip [write] made, by name. Throws [IOException] for anything else. */
    fun read(source: BufferedSource): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        while (!source.exhausted()) {
            val signature = source.readIntLe()
            if (signature != LOCAL_HEADER) {
                if (signature == CENTRAL_HEADER || signature == END_OF_CENTRAL) break
                throw IOException("not a zip file")
            }
            source.skip(2) // version needed
            val flags = source.readShortLe().toInt() and 0xffff
            val method = source.readShortLe().toInt() and 0xffff
            if (method != STORED || flags and DATA_DESCRIPTOR != 0) throw IOException("compressed entries unsupported")
            source.skip(4) // time and date
            val crc = source.readIntLe()
            val size = source.readIntLe().toLong() and 0xffffffffL
            val uncompressed = source.readIntLe().toLong() and 0xffffffffL
            if (size != uncompressed || size > MAX_ENTRY_BYTES) throw IOException("entry size $size unsupported")
            val nameLength = source.readShortLe().toInt() and 0xffff
            val extraLength = source.readShortLe().toInt() and 0xffff
            val name = source.readUtf8(nameLength.toLong())
            source.skip(extraLength.toLong())
            val data = source.readByteArray(size)
            if (crc32(data) != crc) throw IOException("$name is damaged (CRC mismatch)")
            entries[name] = data
        }
        if (entries.isEmpty()) throw IOException("empty zip file")
        return entries
    }

    private val crcTable = IntArray(256) { n ->
        var c = n
        repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }
        c
    }

    fun crc32(data: ByteArray): Int {
        var crc = -1
        for (b in data) crc = crcTable[(crc xor b.toInt()) and 0xff] xor (crc ushr 8)
        return crc.inv()
    }
}
