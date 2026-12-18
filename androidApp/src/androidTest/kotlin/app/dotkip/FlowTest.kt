package app.dotkip

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.*
import org.junit.Assert.*
import org.junit.Test
import java.util.regex.Pattern

class FlowTest {
    @Test fun createClearAndScan() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        val context = instrumentation.targetContext
        context.startActivity(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        fun waitFor(selector: BySelector) = checkNotNull(device.wait(Until.findObject(selector), 15000)) {
            "Timed out waiting for $selector"
        }
        val input = waitFor(By.clazz("android.widget.EditText"))
        input.text = "Hello Dotkip"
        waitFor(By.desc("QR code preview"))
        waitFor(By.text("Clear")).click()
        assertTrue(device.wait(Until.gone(By.desc("QR code preview")), 4000))
        waitFor(By.text("Wi-Fi")).click()
        waitFor(By.clazz("android.widget.EditText").hasDescendant(By.desc("Network name"))).text = "Guest"
        waitFor(By.clazz("android.widget.EditText").hasDescendant(By.desc("Password"))).text = "hello1234"
        waitFor(By.desc("QR code preview"))
        waitFor(By.text("Clear")).click()
        assertTrue(device.wait(Until.gone(By.desc("QR code preview")), 4000))
        waitFor(By.text("Scan")).click()
        val deny = By.res(Pattern.compile(".*:id/permission_deny(_and_dont_ask_again)?_button"))
        waitFor(deny).click()
        // Android may discard a tap made during the permission dialog's entrance animation.
        if (!device.wait(Until.gone(deny), 2000)) device.findObject(deny)?.click()
        assertTrue(device.wait(Until.gone(deny), 5000))
        waitFor(By.text("Choose image"))
        val settings = waitFor(By.text("Open Settings"))
        if (Build.VERSION.SDK_INT >= 28) {
            settings.click()
            waitFor(By.pkg("com.android.settings"))
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
            device.pressBack()
            // A camera with a QR already in view can reach a result immediately.
            waitFor(By.text(Pattern.compile("Point the camera at a QR code|Scan result|Choose a code")))
            assertFalse(device.hasObject(By.text("Open Settings")))
        }
    }
}
