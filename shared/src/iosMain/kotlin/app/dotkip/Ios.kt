@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
package app.dotkip

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitViewController
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.cinterop.*
import kotlinx.coroutines.flow.MutableSharedFlow
import platform.Foundation.*
import platform.UIKit.UIViewController

interface ScanReceiver {
    fun detected(values: List<String>)
    fun torchAvailable(enabled: Boolean)
    fun unavailable(denied: Boolean)
    fun imageError()
    fun cancelled()
}

interface FileReceiver {
    fun saved()
    fun failed()
}

interface NativeHost {
    fun cameraAuthorized(): Boolean
    fun camera(receiver: ScanReceiver): UIViewController
    fun setTorch(camera: UIViewController, enabled: Boolean)
    fun stop(camera: UIViewController)
    fun pick(receiver: ScanReceiver)
    fun send(data: NSData, save: Boolean, receiver: FileReceiver)
    fun shareText(value: String, receiver: FileReceiver)
    fun copy(value: String)
    fun open(value: String, receiver: FileReceiver)
    fun settings()
}

private class Receiver(
    val available: (Boolean) -> Unit = {},
    val complete: (List<String>, Problem?) -> Unit
) : ScanReceiver {
    override fun detected(values: List<String>) = complete(values, if (values.isEmpty()) Problem.NoCode else null)
    override fun torchAvailable(enabled: Boolean) = available(enabled)
    override fun unavailable(denied: Boolean) = complete(emptyList(), if (denied) Problem.Permission else Problem.Camera)
    override fun imageError() = complete(emptyList(), Problem.Read)
    override fun cancelled() = complete(emptyList(), null)
}

private class IosActions(private val host: NativeHost) : SystemActions, FileReceiver {
    val notices = MutableSharedFlow<Notice>(extraBufferCapacity = 2)
    override fun saved() { notices.tryEmit(Notice.Saved) }
    override fun failed() { notices.tryEmit(Notice.Failed) }
    override fun copy(text: String) {
        host.copy(text)
        notices.tryEmit(Notice.Copied)
    }
    override fun settings() = host.settings()
    override fun cameraAuthorized() = host.cameraAuthorized()
    override fun open(link: String) = host.open(link, this)
    override fun shareText(text: String) = host.shareText(text, this)
    override fun pick(callback: (List<String>, Problem?) -> Unit) = host.pick(Receiver(complete = callback))
    private fun ByteArray.data() = usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }
    override fun save(bytes: ByteArray) = host.send(bytes.data(), true, this)
    override fun share(bytes: ByteArray) = host.send(bytes.data(), false, this)

    @Composable
    override fun Camera(modifier: Modifier, torch: Boolean, available: (Boolean) -> Unit,
                        complete: (List<String>, Problem?) -> Unit) {
        UIKitViewController(
            factory = { host.camera(Receiver(available, complete)) },
            modifier = modifier,
            update = { host.setTorch(it, torch) },
            onRelease = { host.stop(it) }
        )
    }
}

fun rootController(host: NativeHost): UIViewController = ComposeUIViewController {
    val system = remember { IosActions(host) }
    Dotkip(viewModel { DotkipModel() }, system, system.notices)
}
