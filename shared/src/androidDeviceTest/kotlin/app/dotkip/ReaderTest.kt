package app.dotkip

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class ReaderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun readRotatedAndBlank() {
        val expected = "https://example.com/test?x=123"
        val bits = QRCodeWriter().encode(expected, BarcodeFormat.QR_CODE, 600, 600)
        val code = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)
        code.setPixels(IntArray(600 * 600) { if (bits[it % 600, it / 600]) Color.BLACK else Color.WHITE },
            0, 600, 0, 0, 600, 600)
        val rotated = Bitmap.createBitmap(code, 0, 0, 600, 600, Matrix().apply { postRotate(90f) }, false)
        val blank = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val file = File(context.cacheDir, "import.png")
        try {
            listOf(code, rotated, blank).forEach { image ->
                file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
                val (values, problem) = read(file)
                if (image === blank) assertEquals(Problem.NoCode, problem)
                else assertEquals(listOf(expected), values)
            }
            for (value in listOf("Hello नमस्ते 👋", "  A&B <tag> \"\\;:, +%#\nनमस्ते e\u0301 👩🏽‍💻 🚀  ",
                "x".repeat(2331), "🚀".repeat(582))) {
                file.writeBytes(StandardQr.encode(value).png())
                val (values, problem) = read(file)
                assertNull(problem)
                assertEquals(listOf(value), values)
            }
        } finally { file.delete() }
    }

    @Test fun repeatedImportsRecoverAfterUnreadableFiles() {
        val file = File.createTempFile("cycle-", ".png", context.cacheDir)
        try {
            repeat(24) { i ->
                if (i % 6 == 0) {
                    file.writeBytes(byteArrayOf(0, 1, 2))
                    val (results, error) = read(file)
                    assertTrue(results.isEmpty())
                    assertEquals(Problem.Read, error)
                }
                val value = "Cycle $i · नमस्ते 👋"
                file.writeBytes(StandardQr.encode(value).png())
                val (results, error) = read(file)
                assertNull(error)
                assertEquals(listOf(value), results)
            }
        } finally { file.delete() }
    }

    private fun read(file: File): Pair<List<String>, Problem?> {
        val latch = CountDownLatch(1)
        var result: Pair<List<String>, Problem?>? = null
        readImage(context, Uri.fromFile(file)) { values, problem ->
            result = values to problem
            latch.countDown()
        }
        assertTrue(latch.await(20, TimeUnit.SECONDS))
        return checkNotNull(result)
    }
}
