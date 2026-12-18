package app.dotkip

// One-bit grayscale PNG. Stored DEFLATE blocks keep it portable, lossless and small
// (~130–175 KiB) without a bitmap, platform graphics dependencies or filtering.
internal fun Matrix.png(): ByteArray {
    val scale = (1024 + side - 1) / side
    val width = side * scale
    val stride = 1 + (width + 7) / 8
    val pixels = ByteArray(stride * width)
    repeat(side) { y ->
        val row = y * scale * stride
        repeat(side) { x ->
            if (!black(x, y)) repeat(scale) { i ->
                val column = x * scale + i
                val index = row + 1 + column / 8
                pixels[index] = (pixels[index].toInt() or (128 shr (column % 8))).toByte()
            }
        }
        for (i in 1 until scale) pixels.copyInto(pixels, row + i * stride, row, row + stride)
    }
    var a = 1
    var b = 0
    for (byte in pixels) {
        a = (a + (byte.toInt() and 255)) % 65521
        b = (b + a) % 65521
    }
    // Write the stored DEFLATE blocks directly into the final PNG. The zlib
    // wrapper uses six bytes, plus a five-byte header per stored block.
    val blocks = (pixels.size + 65534) / 65535
    val compressedSize = 6 + pixels.size + 5 * blocks
    val png = Bytes(8 + 3 * 12 + 13 + compressedSize)
    png.put(137, 80, 78, 71, 13, 10, 26, 10)
    png.chunk("IHDR", 13) {
        int(width)
        int(width)
        put(1, 0, 0, 0, 0)
    }
    png.chunk("IDAT", compressedSize) {
        put(0x78, 1)
        for (start in pixels.indices step 65535) {
            val length = minOf(pixels.size - start, 65535)
            put(if (start + length == pixels.size) 1 else 0,
                length, length shr 8, length.inv(), length.inv() shr 8)
            write(pixels, start, start + length)
        }
        int((b shl 16) or a)
    }
    png.chunk("IEND", 0) {}
    return png.finish()
}

private val crcTable = IntArray(256) { n ->
    var value = n
    repeat(8) { value = (value ushr 1) xor if (value and 1 == 1) 0xedb88320.toInt() else 0 }
    value
}

private class Bytes(capacity: Int) {
    private val data = ByteArray(capacity)
    private var index = 0
    fun finish(): ByteArray {
        check(index == data.size)
        return data
    }
    fun put(vararg bytes: Int) { for (n in bytes) data[index++] = n.toByte() }
    fun int(n: Int) = put(n ushr 24, n ushr 16, n ushr 8, n)
    fun write(bytes: ByteArray, start: Int = 0, end: Int = bytes.size) {
        bytes.copyInto(data, index, start, end)
        index += end - start
    }
    fun chunk(name: String, size: Int, body: Bytes.() -> Unit) {
        int(size)
        val start = index
        write(name.encodeToByteArray())
        body()
        check(index == start + 4 + size)
        var crc = -1
        for (i in start until index) crc = (crc ushr 8) xor crcTable[(crc xor data[i].toInt()) and 255]
        int(crc.inv())
    }
}
