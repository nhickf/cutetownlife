package com.creativegrpcx.cutetownlife.tools.atlas

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.Deflater
import javax.imageio.ImageIO

/** An image as packed ARGB ints, row by row: what the builder reads, edits and writes. */
class Pixels(val width: Int, val height: Int, val argb: IntArray = IntArray(width * height)) {
    init {
        require(argb.size == width * height) { "pixel count ${argb.size} is not $width x $height" }
    }

    operator fun get(x: Int, y: Int): Int = argb[y * width + x]

    operator fun set(x: Int, y: Int, value: Int) {
        argb[y * width + x] = value
    }

    fun copy(): Pixels = Pixels(width, height, argb.copyOf())

    /** Copies the [w] x [h] rectangle at ([sx], [sy]) of [src] to ([dx], [dy]) here. */
    fun blit(src: Pixels, sx: Int, sy: Int, w: Int, h: Int, dx: Int, dy: Int) {
        for (row in 0 until h) {
            System.arraycopy(src.argb, (sy + row) * src.width + sx, argb, (dy + row) * width + dx, w)
        }
    }
}

/** Reads a PNG (any colour type) as ARGB. */
fun readPng(file: File): Pixels {
    val image = ImageIO.read(file) ?: throw AtlasException("${file.path}: not a readable image")
    val pixels = Pixels(image.width, image.height)
    image.getRGB(0, 0, image.width, image.height, pixels.argb, 0, image.width)
    return pixels
}

/**
 * Encodes [pixels] as an 8-bit RGBA PNG with only IHDR, IDAT and IEND: no time, text or gamma chunks, so the same
 * pixels always give the same bytes.
 */
fun encodePng(pixels: Pixels): ByteArray {
    val raw = ByteArrayOutputStream(pixels.height * (1 + pixels.width * 4))
    for (y in 0 until pixels.height) {
        raw.write(0) // filter: none
        for (x in 0 until pixels.width) {
            val p = pixels[x, y]
            raw.write(p ushr 16 and 0xFF)
            raw.write(p ushr 8 and 0xFF)
            raw.write(p and 0xFF)
            raw.write(p ushr 24 and 0xFF)
        }
    }
    val deflater = Deflater(Deflater.BEST_COMPRESSION)
    deflater.setInput(raw.toByteArray())
    deflater.finish()
    val compressed = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (!deflater.finished()) compressed.write(buffer, 0, deflater.deflate(buffer))
    deflater.end()

    val ihdr = ByteArrayOutputStream()
    DataOutputStream(ihdr).apply {
        writeInt(pixels.width)
        writeInt(pixels.height)
        writeByte(8) // bit depth
        writeByte(6) // colour type: RGBA
        writeByte(0) // compression
        writeByte(0) // filter method
        writeByte(0) // interlace: none
    }
    val out = ByteArrayOutputStream()
    out.write(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10))
    writeChunk(out, "IHDR", ihdr.toByteArray())
    writeChunk(out, "IDAT", compressed.toByteArray())
    writeChunk(out, "IEND", ByteArray(0))
    return out.toByteArray()
}

private fun writeChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
    val data4 = DataOutputStream(out)
    data4.writeInt(data.size)
    val typeBytes = type.encodeToByteArray()
    out.write(typeBytes)
    out.write(data)
    val crc = CRC32()
    crc.update(typeBytes)
    crc.update(data)
    data4.writeInt(crc.value.toInt())
}

/** Lower-case hex SHA-256 of [bytes]. */
fun sha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
