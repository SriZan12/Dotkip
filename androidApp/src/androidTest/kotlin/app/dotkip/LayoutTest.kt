package app.dotkip

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.*
import org.junit.Assert.*
import org.junit.Test

class LayoutTest {
    @Test fun privacyOpensOnCreateAndDismisses() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        val context = instrumentation.targetContext
        context.startActivity(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        assertTrue(device.wait(Until.hasObject(By.text("Create QR code")), 10000))
        val policy = By.text("Privacy policy")
        if (!device.hasObject(policy)) {
            val x = device.displayWidth / 2
            device.swipe(x, device.displayHeight * 4 / 5, x, device.displayHeight / 4, 16)
        }
        checkNotNull(device.wait(Until.findObject(policy), 5000)).click()
        assertTrue(device.wait(Until.hasObject(By.textStartsWith("Dotkip creates and reads")), 5000))
        val close = By.text("Close")
        checkNotNull(device.findObject(close)).click()
        assertTrue(device.wait(Until.gone(close), 5000))
    }

    @Test fun landscapeKeepsPreviewBesideDraft() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        val context = instrumentation.targetContext
        val field = By.clazz("android.widget.EditText")
        val preview = By.desc("QR code preview")
        fun find(selector: BySelector) = checkNotNull(device.wait(Until.findObject(selector), 10000)) {
            "Missing $selector"
        }
        try {
            device.setOrientationNatural()
            context.startActivity(Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            find(field).text = "Rotate me"
            find(preview)
            device.setOrientationLeft()
            device.waitForIdle()
            assertTrue(device.displayWidth > device.displayHeight)
            assertEquals("Rotate me", find(field).text)
            val code = find(preview).visibleBounds
            assertTrue(code.left >= find(field).visibleBounds.right)
            assertEquals(code.width(), code.height())
            for (action in listOf("Save PNG", "Share")) {
                find(By.clickable(true).enabled(true).hasDescendant(By.text(action)))
            }
        } finally {
            device.setOrientationNatural()
            device.unfreezeRotation()
        }
    }
}
