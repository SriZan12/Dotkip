package app.dotkip

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.*
import org.junit.Assert.*
import org.junit.Test

class EdgeTest {
    @Test fun invalidEditsRemoveTheCodeAndDisableExport() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        val context = instrumentation.targetContext
        context.startActivity(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        fun find(selector: BySelector) = checkNotNull(device.wait(Until.findObject(selector), 10000)) {
            "Missing $selector"
        }
        fun field(label: String? = null): UiObject2 {
            val selector = By.clazz("android.widget.EditText")
            return find(if (label == null) selector else selector.hasDescendant(By.desc(label)))
        }
        val preview = By.desc("QR code preview")
        fun noPreview() = assertTrue("The previous QR code remained visible", device.wait(Until.gone(preview), 3000))
        fun checkExport(enabled: Boolean) {
            if (enabled) find(preview) else noPreview()
            for (action in listOf("Share", "Save PNG")) {
                find(By.clickable(true).enabled(enabled).hasDescendant(By.text(action)))
            }
        }

        field()
        checkExport(false)
        field().text = "  नमस्ते 👩🏽‍💻  "
        checkExport(true)
        field().text = "x".repeat(2332)
        find(By.textContains("Shorten the content"))
        noPreview()
        field().text = "corrected"
        checkExport(true)

        find(By.text("Link")).click()
        find(By.text("https://example.com"))
        field().text = "https://example.com/?a=1&b=2"
        find(preview)
        field().text = "https://user:pass@example.com/"
        find(By.textContains("without login details"))
        checkExport(false)

        find(By.text("Wi-Fi")).click()
        field("Network name").text = "🍕".repeat(8) + "x"
        find(By.textContains("32 UTF-8 bytes"))
        noPreview()
        field("Network name").text = "Guest"
        find(By.text("Guest"))
        assertTrue(device.wait(Until.gone(By.textContains("32 UTF-8 bytes")), 3000))
        field("Password").text = "1234567"
        find(By.textContains("printable ASCII"))
        noPreview()
        field("Password").text = "12345678"
        find(preview)
    }
}
