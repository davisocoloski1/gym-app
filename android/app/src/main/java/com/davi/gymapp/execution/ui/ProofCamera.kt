package com.davi.gymapp.execution.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.davi.gymapp.R
import com.davi.gymapp.execution.data.PhotoFiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID

@Composable
fun ProofCamera(
    sessionId: String,
    title: String,
    instruction: String,
    files: PhotoFiles,
    saving: Boolean,
    saveError: String?,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var permission by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permission = it }
    var draftId by rememberSaveable(sessionId) { mutableStateOf<String?>(null) }
    var capturedAt by rememberSaveable(sessionId) { mutableStateOf<String?>(null) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var taking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (!permission && draftId == null) permissionLauncher.launch(Manifest.permission.CAMERA)
        val id = draftId
        if (id != null) {
            bitmap = withContext(Dispatchers.IO) {
                BitmapFactory.decodeFile(files.draft(sessionId, id).path)
                    ?: BitmapFactory.decodeFile(files.confirmed(sessionId, id).path)
            }
            if (bitmap == null) {
                draftId = null
                capturedAt = null
                error = "Não foi possível recuperar a prévia. Capture novamente."
            }
        }
    }

    fun discard() {
        val id = draftId
        if (id != null) files.discardDraft(sessionId, id)
        draftId = null
        capturedAt = null
        bitmap = null
    }

    Dialog(
        onDismissRequest = { if (!taking && !saving) { discard(); onDismiss() } },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = !taking && !saving, dismissOnClickOutside = false),
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = { discard(); onDismiss() }, enabled = !taking && !saving) { Text("Fechar") }
                }
                Text(instruction, style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.photo_privacy_notice), style = MaterialTheme.typography.bodySmall)
                (error ?: saveError)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                val photo = bitmap
                if (photo != null) {
                    Image(photo.asImageBitmap(), contentDescription = "Prévia da comprovação", modifier = Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit)
                    Button(
                        onClick = { val id = draftId; val at = capturedAt; if (id != null && at != null) onConfirm(id, at) },
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (saving) "Salvando…" else "Confirmar foto") }
                    OutlinedButton(onClick = { discard(); error = null }, enabled = !saving, modifier = Modifier.fillMaxWidth()) { Text("Refazer foto") }
                } else if (!permission) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text("Permita o acesso à câmera para registrar a comprovação.") }
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }, modifier = Modifier.fillMaxWidth()) { Text("Permitir câmera") }
                    TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }) {
                        Text("Abrir configurações")
                    }
                    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                        permission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    }
                } else {
                    CameraCaptureView(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        busy = taking,
                        onError = { message -> error = message; taking = false },
                        onCapture = { imageCapture ->
                            val id = UUID.randomUUID().toString()
                            val raw = files.raw(sessionId, id)
                            taking = true
                            error = null
                            imageCapture.takePicture(
                                ImageCapture.OutputFileOptions.Builder(raw).build(),
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                        val at = Instant.now().toString()
                                        scope.launch {
                                            try {
                                                val prepared = withContext(Dispatchers.IO) { files.prepare(sessionId, id) }
                                                bitmap = prepared
                                                draftId = id
                                                capturedAt = at
                                            } catch (failure: CancellationException) {
                                                files.discardDraft(sessionId, id)
                                                throw failure
                                            } catch (_: Exception) {
                                                files.discardDraft(sessionId, id)
                                                error = "Não foi possível preparar a foto. Tente novamente."
                                            } finally {
                                                taking = false
                                            }
                                        }
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        files.discardDraft(sessionId, id)
                                        taking = false
                                        error = "Não foi possível capturar a fotografia."
                                    }
                                },
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraCaptureView(
    modifier: Modifier,
    busy: Boolean,
    onError: (String) -> Unit,
    onCapture: (ImageCapture) -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val view = remember(context) { PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
    var ready by remember { mutableStateOf(false) }
    var hasFlash by remember { mutableStateOf(false) }
    var flash by remember { mutableStateOf(false) }
    DisposableEffect(lifecycle, view, capture) {
        val future = ProcessCameraProvider.getInstance(context)
        val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
        var provider: ProcessCameraProvider? = null
        var disposed = false
        future.addListener({
            if (!disposed) {
                try {
                    val available = future.get()
                    provider = available
                    val camera = available.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                    hasFlash = camera.cameraInfo.hasFlashUnit()
                    ready = true
                } catch (_: Exception) {
                    onError("Não foi possível abrir a câmera traseira.")
                }
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            provider?.unbind(preview, capture)
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
            if (busy) CircularProgressIndicator()
        }
        if (hasFlash) OutlinedButton(onClick = {
            flash = !flash
            capture.flashMode = if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        }, enabled = ready && !busy, modifier = Modifier.fillMaxWidth()) { Text(if (flash) "Flash ligado" else "Flash desligado") }
        Button(onClick = { onCapture(capture) }, enabled = ready && !busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "Capturando…" else "Tirar foto")
        }
    }
}
