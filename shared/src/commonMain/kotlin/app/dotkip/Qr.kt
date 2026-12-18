package app.dotkip

import io.github.goquati.qr.QrCode
import io.github.goquati.qr.QrSegment

internal fun interface QrEncoder {
    fun encode(value: String): Matrix
}

internal object StandardQr : QrEncoder {
    override fun encode(value: String): Matrix {
        val code = QrCode.encodeSegments(QrCode.Ecc.MEDIUM) {
            if (value.any { it.code > 127 }) add(QrSegment.makeEci(26))
            add(QrSegment.makeSegment(value))
        }
        return Matrix(code.size, code::get)
    }
}

internal class Matrix(val size: Int, private val bit: (Int, Int) -> Boolean) {
    val side = size + 8
    fun black(x: Int, y: Int) = x in 4 until side - 4 && y in 4 until side - 4 && bit(x - 4, y - 4)
}
