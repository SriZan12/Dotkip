package app.dotkip

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import javax.imageio.ImageIO
import kotlin.test.*

class PngTest {
    @Test fun exportedFilesRoundTrip() {
        listOf("Hello नमस्ते 👋", "  first\nsecond  ", "https://example.org/?foo=1&bar=%20",
            "  A&B <tag> \"\\;:, +%#\nनमस्ते e\u0301 👩🏽‍💻 🚀  ", "🚀".repeat(582),
            Draft(Mode.Wifi, ssid = "क्याफे;☕", password = "p\\;,:\"!?").payload()!!,
            Draft(Mode.Wifi, ssid = "Cafe;Guest", password = "look,here:;!").payload()!!,
            "0123456789", "x".repeat(2331)).forEach { payload ->
            val matrix = StandardQr.encode(payload)
            val image = ImageIO.read(matrix.png().inputStream())
            val n = image.width
            assertTrue(n >= 1024 && n == image.height && n % matrix.side == 0)
            val scale = n / matrix.side
            val pixels = image.getRGB(0, 0, n, n, null, 0, n)
            for (y in 0 until n) for (x in 0 until n) {
                val pixel = pixels[y * n + x]
                val edge = minOf(x, y, n - 1 - x, n - 1 - y)
                if (edge < scale * 4 && pixel != -1) fail("Quiet zone at $x,$y")
                if (pixel != (if (matrix.black(x / scale, y / scale)) 0xff000000.toInt() else -1)) fail("Pixel $x,$y")
            }
            val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(n, n, pixels)))
            val result = QRCodeReader().decode(bitmap, mapOf(DecodeHintType.PURE_BARCODE to true))
            assertEquals(payload, result.text)
        }
    }
}
