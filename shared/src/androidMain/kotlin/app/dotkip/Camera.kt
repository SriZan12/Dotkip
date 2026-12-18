package app.dotkip

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Observer
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor

private fun scanner() = BarcodeScanning.getClient(
    BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
)

// Old picker callbacks can still be finishing when the user starts another import.
// Bound concurrent bitmap memory and reuse the shared IO worker pool.
private val imageReader = Dispatchers.IO.limitedParallelism(1).asExecutor()

private fun decodeBitmap(context: Context, uri: Uri, sample: Int): Bitmap {
    if (Build.VERSION.SDK_INT >= 28) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val size = maxOf(info.size.width, info.size.height)
            decoder.setTargetSampleSize(sample * ((size + 3071) / 3072))
        }
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return checkNotNull(context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, options)
    })
}

internal fun readImage(context: Context, uri: Uri, done: (List<String>, Problem?) -> Unit) {
    val main = ContextCompat.getMainExecutor(context)
    imageReader.execute {
        try {
            val values = scanner().use { reader ->
                fun scan(sample: Int): List<Barcode> {
                    // Use ML Kit's EXIF handling on Android 8 for the first pass.
                    val bitmap = if (Build.VERSION.SDK_INT < 28 && sample == 1) null
                                 else decodeBitmap(context, uri, sample)
                    val input = if (bitmap == null) InputImage.fromFilePath(context, uri)
                                else InputImage.fromBitmap(bitmap, 0)
                    val canRetry = sample == 1 && maxOf(input.width, input.height) >= 1024
                    val task = reader.process(input)
                    val found = try { Tasks.await(task) } finally {
                        // Only this import owns the bitmap. An interrupted task may still be reading it.
                        if (task.isComplete) bitmap?.recycle()
                    }
                    // A dense code can be missed at its original scale. Release the first
                    // image before decoding the smaller retry.
                    return if (canRetry && found.isEmpty()) {
                        scan(2)
                    } else found
                }
                scan(1).map { it.rawValue.orEmpty() }
            }
            main.execute { done(values, if (values.isEmpty()) Problem.NoCode else null) }
        } catch (_: Exception) {
            main.execute { done(emptyList(), Problem.Read) }
        }
    }
}

internal fun Context.hasCameraPermission() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
internal fun LiveCamera(modifier: Modifier, torch: Boolean, available: (Boolean) -> Unit,
                        complete: (List<String>, Problem?) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val lifecycle by owner.lifecycle.currentStateAsState()
    var allowed by remember { mutableStateOf(context.hasCameraPermission()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        if (!it) complete(emptyList(), Problem.Permission)
    }
    LaunchedEffect(Unit) { if (!allowed) permission.launch(Manifest.permission.CAMERA) }
    if (!allowed || lifecycle != Lifecycle.State.RESUMED) return
    val view = remember(context) { PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    AndroidView({ view }, modifier)
    var camera by remember { mutableStateOf<Camera?>(null) }
    // Some providers bind successfully but never deliver a preview frame.
    LaunchedEffect(camera) {
        if (camera != null) {
            delay(15_000)
            if (view.previewStreamState.value != PreviewView.StreamState.STREAMING) {
                complete(emptyList(), Problem.Camera)
            }
        }
    }
    DisposableEffect(camera, torch) {
        var current = true
        camera?.takeIf { it.cameraInfo.hasFlashUnit() }?.let { bound ->
            val change = bound.cameraControl.enableTorch(torch)
            change.addListener({
                // A replaced request can fail after its successor has already succeeded.
                if (current && runCatching { change.get() }.isFailure) available(false)
            }, ContextCompat.getMainExecutor(context))
        }
        onDispose { current = false }
    }
    DisposableEffect(view, owner) {
        val main = ContextCompat.getMainExecutor(context)
        val future = ProcessCameraProvider.getInstance(context)
        val reader = scanner()
        val preview = Preview.Builder().build()
        val analyzer = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        var provider: ProcessCameraProvider? = null
        var active = true
        fun fail() {
            if (active) complete(emptyList(), Problem.Camera)
        }
        val stateObserver = Observer<CameraState> { state ->
            if (state.error != null) fail()
        }
        future.addListener({
            if (active) try {
                val source = future.get()
                provider = source
                preview.surfaceProvider = view.surfaceProvider
                val selector = listOf(CameraSelector.DEFAULT_BACK_CAMERA, CameraSelector.DEFAULT_FRONT_CAMERA)
                    .first { source.hasCamera(it) }
                val bound = source.bindToLifecycle(owner, selector, preview, analyzer)
                camera = bound
                bound.cameraInfo.cameraState.observe(owner, stateObserver)
                available(bound.cameraInfo.hasFlashUnit())
                analyzer.setAnalyzer(main) { proxy ->
                    try {
                        val frame = proxy.image
                        if (frame == null || !active) {
                            proxy.close()
                        } else {
                            reader.process(InputImage.fromMediaImage(frame, proxy.imageInfo.rotationDegrees))
                                .addOnCompleteListener(main) { task ->
                                    try {
                                        if (active && task.isSuccessful && task.result.isNotEmpty()) {
                                            complete(task.result.map { it.rawValue.orEmpty() }, null)
                                        } else if (!task.isSuccessful) fail()
                                    } finally { proxy.close() }
                                }
                        }
                    } catch (_: Exception) { proxy.close(); fail() }
                }
            } catch (_: Exception) { fail() }
        }, main)
        onDispose {
            active = false
            available(false)
            camera?.cameraInfo?.cameraState?.removeObserver(stateObserver)
            analyzer.clearAnalyzer()
            provider?.unbind(preview, analyzer)
            reader.close()
        }
    }
}
