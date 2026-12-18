package app.dotkip

import android.content.*
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import java.io.File
import java.util.UUID

// Keep only transient file data across configuration changes. Never retain an Activity.
internal class Transfers : ViewModel() {
    var png: ByteArray? = null
    var token: Int? = null
    val notices = MutableSharedFlow<Notice>(extraBufferCapacity = 2)
}

@Composable
fun DotkipApp() {
    val model = viewModel { DotkipModel() }
    val transfer = viewModel { Transfers() }
    val state by model.state.collectAsStateWithLifecycle()
    BackHandler(state.scanning) {
        model.switch(state.results.isNotEmpty() || state.scanProblem != null && state.scanProblem != Problem.Permission)
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cache = File(context.cacheDir, "exports")
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            // Share targets can read a URI after returning to our Activity.
            cache.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86_400_000 }
                ?.forEach { it.delete() }
        }
    }
    fun notice(value: Notice) { transfer.notices.tryEmit(value) }
    fun launch(intent: Intent) {
        try { context.startActivity(intent) }
        catch (_: Exception) { notice(Notice.Failed) }
    }
    val save = rememberLauncherForActivityResult(CreateDocument("image/png")) { uri ->
        val bytes = transfer.png
        transfer.png = null
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    checkNotNull(context.contentResolver.openOutputStream(uri)).use { it.write(checkNotNull(bytes)) }
                }.isSuccess
            }
            notice(if (ok) Notice.Saved else Notice.Failed)
        }
    }
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        val token = transfer.token ?: return@rememberLauncherForActivityResult
        transfer.token = null
        if (uri == null) model.finish(token, emptyList())
        else readImage(context.applicationContext, uri) { values, problem -> model.finish(token, values, problem) }
    }
    val system = object : SystemActions {
        override fun cameraAuthorized() = context.hasCameraPermission()

        override fun save(bytes: ByteArray) {
            transfer.png = bytes
            try { save.launch("Dotkip.png") }
            catch (_: Exception) { transfer.png = null; notice(Notice.Failed) }
        }
        override fun share(bytes: ByteArray) {
            scope.launch {
                try {
                    val uri = withContext(Dispatchers.IO) {
                        cache.mkdirs()
                        val file = File(cache, "Dotkip-${UUID.randomUUID()}.png")
                        file.writeBytes(bytes)
                        FileProvider.getUriForFile(context, context.packageName + ".files", file)
                    }
                    launch(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        clipData = ClipData.newRawUri(null, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }, null))
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { notice(Notice.Failed) }
            }
        }
        override fun shareText(text: String) = launch(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }, null))

        override fun copy(text: String) {
            val clip = ClipData.newPlainText(null, text)
            clip.description.extras = android.os.PersistableBundle().apply {
                putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
            if (android.os.Build.VERSION.SDK_INT < 33) notice(Notice.Copied)
        }
        override fun open(link: String) {
            if (browserLink(link)) launch(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addCategory(Intent.CATEGORY_BROWSABLE))
        }
        override fun settings() = launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)))
        override fun pick(callback: (List<String>, Problem?) -> Unit) {
            transfer.token = model.state.value.session
            try { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
            catch (_: Exception) { transfer.token = null; callback(emptyList(), Problem.Read) }
        }

        @Composable
        override fun Camera(modifier: Modifier, torch: Boolean, available: (Boolean) -> Unit,
                            complete: (List<String>, Problem?) -> Unit) {
            LiveCamera(modifier, torch, available, complete)
        }
    }
    Dotkip(model, system, transfer.notices)
}
