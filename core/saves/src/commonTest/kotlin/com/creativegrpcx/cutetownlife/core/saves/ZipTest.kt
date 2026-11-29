package com.creativegrpcx.cutetownlife.core.saves

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import okio.Buffer
import okio.IOException

class ZipTest {
    @Test
    fun crc32MatchesTheStandardCheckValue() {
        assertEquals(0xCBF43926.toInt(), Zip.crc32("123456789".encodeToByteArray()))
    }

    @Test
    fun whatIsWrittenReadsBack() {
        val entries = listOf("world.json" to "{\"a\":1}".encodeToByteArray(), "slot.json" to ByteArray(0))
        val zip = Buffer().also { Zip.write(it, entries) }
        val read = Zip.read(zip)
        assertEquals(listOf("world.json", "slot.json"), read.keys.toList())
        assertEquals("{\"a\":1}", read.getValue("world.json").decodeToString())
        assertEquals(0, read.getValue("slot.json").size)
    }

    @Test
    fun aDamagedEntryIsRefused() {
        val zip = Buffer().also { Zip.write(it, listOf("world.json" to "abcdef".encodeToByteArray())) }
        val bytes = zip.readByteArray()
        bytes[30 + "world.json".length] = 'z'.code.toByte()
        assertFailsWith<IOException> { Zip.read(Buffer().write(bytes)) }
    }
}
