package com.cookora.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cookora.R
import com.cookora.platform.Photos
import com.cookora.ui.LocalSnackbar
import com.cookora.ui.components.PrimaryButton
import com.cookora.ui.components.TopBar
import com.cookora.ui.three.Mascot
import com.cookora.ui.three.MascotMood
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.io.File
import kotlinx.coroutines.launch

@Composable
fun CameraScreen(barcode: Boolean, onBack: () -> Unit, onPhoto: (File) -> Unit, onBarcode: (String) -> Unit) {
    val context = LocalContext.current
    var allowed by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    LaunchedEffect(Unit) { if (!allowed) request.launch(Manifest.permission.CAMERA) }
    Box(Modifier.fillMaxSize()) {
        if (allowed) {
            Viewfinder(barcode, onPhoto, onBarcode)
        } else {
            Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Mascot(MascotMood.EXPLAINING, Modifier.size(220.dp))
                Text(stringResource(R.string.camera_needed), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                PrimaryButton(stringResource(R.string.allow), { request.launch(Manifest.permission.CAMERA) })
            }
        }
        TopBar(stringResource(if (barcode) R.string.pantry_scan else R.string.take_photo), onBack)
    }
}

@Composable
private fun Viewfinder(barcode: Boolean, onPhoto: (File) -> Unit, onBarcode: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val executor = remember { ContextCompat.getMainExecutor(context) }
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val failed = stringResource(R.string.error_generic)
    var busy by remember { mutableStateOf(false) }
    val controller = remember { LifecycleCameraController(context) }
    DisposableEffect(controller, owner) {
        var scanner: BarcodeScanner? = null
        if (barcode) {
            val active = BarcodeScanning.getClient(
                BarcodeScannerOptions.Builder()
                    .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
                    .build(),
            )
            scanner = active
            controller.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
            controller.setImageAnalysisAnalyzer(executor) { image ->
                active.read(image) { code ->
                    if (!busy) {
                        busy = true
                        onBarcode(code)
                    }
                }
            }
        } else {
            controller.setEnabledUseCases(CameraController.IMAGE_CAPTURE)
        }
        controller.bindToLifecycle(owner)
        onDispose {
            controller.unbind()
            scanner?.close()
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView({ PreviewView(it).apply { this.controller = controller } }, Modifier.fillMaxSize())
        if (barcode) {
            Box(
                Modifier.align(Alignment.Center).padding(40.dp).fillMaxWidth().height(180.dp)
                    .border(3.dp, Color.White, MaterialTheme.shapes.large),
            )
        } else {
            val label = stringResource(R.string.take_photo)
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 32.dp)
                    .size(82.dp)
                    .clip(CircleShape)
                    .border(5.dp, Color.White, CircleShape)
                    .padding(10.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .semantics { contentDescription = label }
                    .clickable(enabled = !busy, role = Role.Button) {
                        busy = true
                        val file = Photos.newFile(context)
                        controller.takePicture(
                            ImageCapture.OutputFileOptions.Builder(file).build(),
                            executor,
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(results: ImageCapture.OutputFileResults) = onPhoto(file)

                                override fun onError(exception: ImageCaptureException) {
                                    busy = false
                                    scope.launch { snackbar.showSnackbar(failed) }
                                }
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) { if (busy) CircularProgressIndicator() }
        }
    }
}

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun BarcodeScanner.read(proxy: ImageProxy, onCode: (String) -> Unit) {
    val image = proxy.image
    if (image == null) {
        proxy.close()
        return
    }
    process(InputImage.fromMediaImage(image, proxy.imageInfo.rotationDegrees))
        .addOnSuccessListener { codes -> codes.firstNotNullOfOrNull { it.rawValue }?.let(onCode) }
        .addOnCompleteListener { proxy.close() }
}
