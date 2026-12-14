package io.github.oxygenf2.repidocr_app.ui.screens

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oxygenf2.repidocr_app.R
import io.github.oxygenf2.repidocr_app.ui.AppViewModel
import io.github.oxygenf2.repidocr_app.ui.components.FieldIcon
import io.github.oxygenf2.repidocr_app.ui.components.FieldSheet
import io.github.oxygenf2.repidocr_app.ui.components.FieldTopBar
import io.github.oxygenf2.repidocr_app.ui.theme.Citron

/**
 * Camera capture. Camera permission is requested on entry; denial shows an
 * explanation sheet that keeps gallery import available (interaction spec 4.1).
 */
@Composable
fun CameraScreen(vm: AppViewModel, onCaptured: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    var showPermissionSheet by remember { mutableStateOf(false) }
    var torch by remember { mutableStateOf(false) }
    var captureError by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<androidx.camera.core.Camera?>(null) }
    val imageCapture = remember { ImageCapture.Builder().build() }

    fun toggleTorch() {
        val active = camera ?: return
        if (!active.cameraInfo.hasFlashUnit()) return
        val next = !torch
        val pending = active.cameraControl.enableTorch(next)
        pending.addListener({
            runCatching { pending.get() }.onSuccess { torch = next }
        }, ContextCompat.getMainExecutor(context))
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        denied = !ok
        showPermissionSheet = !ok
    }
    LaunchedEffect(Unit) { permissionLauncher.launch(Manifest.permission.CAMERA) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.onPicked(listOf(uri), onSingleReady = onCaptured)
    }

    fun decodeAndForward(image: ImageProxy) {
        val bitmap = try {
            val raw = image.toBitmap()
            val rotated = android.graphics.Bitmap.createBitmap(
                raw, 0, 0, raw.width, raw.height,
                android.graphics.Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) },
                true,
            )
            if (rotated !== raw) raw.recycle()
            AppViewModelCompanion.downscaleForCapture(rotated)
        } finally {
            image.close()
        }
        vm.onCaptured(bitmap, onCaptured)
    }

    Column(Modifier.fillMaxSize().background(Color(0xFF171D16))) {
        FieldTopBar(
            title = stringResource(R.string.camera_title),
            contentColor = Color(0xFFF8FAEE),
            onBack = onClose,
            trailing = {
                Surface(
                    onClick = {
                        toggleTorch()
                    },
                    color = if (torch) Color(0x33DFFF70) else Color.Transparent,
                    shape = CircleShape,
                ) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        FieldIcon("flash", tint = if (torch) Citron else Color(0xFFF8FAEE))
                    }
                }
            },
        )

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (granted) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx)
                        val future = ProcessCameraProvider.getInstance(ctx)
                        future.addListener({
                            try {
                                val provider = future.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                provider.unbindAll()
                                camera = provider.bindToLifecycle(
                                    ctx as androidx.lifecycle.LifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    imageCapture,
                                )
                            } catch (t: Throwable) {
                                captureError = true
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (denied) stringResource(R.string.camera_permission_title) else "",
                        color = Color(0xFFF8FAEE),
                        fontSize = 13.sp,
                    )
                }
            }

            // Framing guide: citron viewfinder corners.
            Canvas(Modifier.fillMaxSize()) {
                val inset = 20.dp.toPx()
                val len = 30.dp.toPx()
                val c = Citron
                fun corners(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
                    drawLine(c, Offset(x1, y1), Offset(x2, y2), 4f)
                    drawLine(c, Offset(x2, y2), Offset(x3, y3), 4f)
                }
                corners(inset, inset + len, inset, inset, inset + len, inset)
                corners(size.width - inset - len, inset, size.width - inset, inset, size.width - inset, inset + len)
                corners(size.width - inset, size.height - inset - len, size.width - inset, size.height - inset, size.width - inset - len, size.height - inset)
                corners(inset + len, size.height - inset, inset, size.height - inset, inset, size.height - inset - len)
            }

            Text(
                stringResource(R.string.camera_hint),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
                    .background(Color(0xDD151C13), androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                color = Color(0xFFF5F8E8),
                fontSize = 12.sp,
            )
        }

        // Shutter row.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                color = Color(0x14FFFFFF),
                shape = CircleShape,
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) { FieldIcon("gallery", tint = Color(0xFFF8FAEE)) }
            }
            Surface(
                onClick = {
                    if (granted && !capturing && camera != null) {
                        capturing = true
                        imageCapture.takePicture(
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageCapturedCallback() {
                                override fun onCaptureSuccess(image: ImageProxy) {
                                    try { decodeAndForward(image) } catch (_: Throwable) {
                                        captureError = true
                                        capturing = false
                                    }
                                }
                                override fun onError(exception: ImageCaptureException) {
                                    captureError = true
                                    capturing = false
                                }
                            },
                        )
                    }
                },
                color = Color.Transparent,
                shape = CircleShape,
            ) {
                Box(
                    Modifier
                        .size(76.dp)
                        .background(Color.Transparent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(Citron, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 5f))
                        drawCircle(Citron, radius = size.minDimension / 2 - 9f)
                    }
                }
            }
            Surface(
                onClick = {
                    toggleTorch()
                },
                color = Color(0x14FFFFFF),
                shape = CircleShape,
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) { FieldIcon("flash", tint = Color(0xFFF8FAEE)) }
            }
        }
    }

    if (showPermissionSheet) {
        FieldSheet(
            onDismiss = { showPermissionSheet = false; onClose() },
            title = stringResource(R.string.camera_permission_title),
        ) {
            Text(
                stringResource(R.string.camera_permission_info),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(onClick = {
                    showPermissionSheet = false
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }, color = Color.Transparent) {
                    Text(
                        stringResource(R.string.home_gallery),
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    )
                }
                Surface(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null)))
                }, color = Color.Transparent) {
                    Text(
                        stringResource(R.string.camera_permission_open_settings),
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    if (captureError) {
        LaunchedEffect(Unit) { captureError = false }
        // Surface as a plain inline notice; a toast host lives at nav level.
        Text(
            stringResource(R.string.camera_capture_failed),
            fontSize = 11.sp,
            color = Color(0xFFFFB09C),
            modifier = Modifier.padding(8.dp),
        )
    }
}

/** Helper indirection so the capture decode path stays near the VM helpers. */
private object AppViewModelCompanion {
    fun downscaleForCapture(bitmap: android.graphics.Bitmap): android.graphics.Bitmap =
        AppViewModel.downscale(bitmap, 2048)
}
