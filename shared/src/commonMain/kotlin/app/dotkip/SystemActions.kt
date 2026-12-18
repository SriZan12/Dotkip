package app.dotkip

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

internal enum class Notice { Saved, Copied, Failed }

internal interface SystemActions {
    fun save(bytes: ByteArray)
    fun share(bytes: ByteArray)
    fun shareText(text: String)
    fun copy(text: String)
    fun open(link: String)
    fun settings()
    fun cameraAuthorized(): Boolean
    fun pick(callback: (List<String>, Problem?) -> Unit)

    @Composable
    fun Camera(
        modifier: Modifier,
        torch: Boolean,
        available: (Boolean) -> Unit,
        complete: (List<String>, Problem?) -> Unit,
    )
}
