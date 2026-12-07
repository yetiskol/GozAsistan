package com.gozasistan.app.feature.reader

import android.Manifest
import android.os.SystemClock
import android.content.pm.PackageManager
import android.hardware.camera2.CaptureRequest
import android.util.Size
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gozasistan.app.core.Haptics
import com.gozasistan.app.core.Speaker
import com.gozasistan.app.ui.ButtonGrid
import com.gozasistan.app.ui.GridItem
import com.gozasistan.app.ui.InfoText
import com.gozasistan.app.ui.ScreenColumn
import java.util.concurrent.Executors

/**
 * Kamera ile okuma ekranı.
 * @param startInExpiry true ise doğrudan "son kullanma tarihi" modunda açılır.
 */
@Composable
fun TextReaderScreen(startInExpiry: Boolean = false) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        if (granted) {
            Speaker.speak("Kamera açıldı. Telefonu yazıya doğru tutun.")
        } else {
            Haptics.error()
            Speaker.speak("Kamera izni verilmedi. Yazı okumak için kamera izni gerekiyor.")
        }
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            Speaker.speak(
                "Yazı okumak için kamera izni gerekiyor. İzin penceresinde İzin ver seçeneğine dokunun.",
                flush = false,
            )
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val controller = remember { ReaderController(startInExpiry) }
    var expiryMode by remember { mutableStateOf(startInExpiry) }
    var paused by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }

    val exposure = remember { ExposureTuner() }

    // Odak telefonun kendi sürekli odağına bırakılır (zorla odaklamak kareleri bulanıklaştırıyordu).
    // Tarih modunda 2 kat yakınlaştırılır: küçük baskılar büyür, telefon bir karış uzakta tutulunca da net kalır.
    LaunchedEffect(camera, expiryMode) {
        val cam = camera ?: return@LaunchedEffect
        val max = cam.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f
        val target = if (expiryMode) minOf(2f, max) else 1f
        try {
            cam.cameraControl.setZoomRatio(target)
        } catch (e: Exception) {
            // Yakınlaştırma desteklenmiyorsa sorun değil.
        }
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
    }

    DisposableEffect(hasPermission, lifecycleOwner) {
        if (!hasPermission) return@DisposableEffect onDispose { }

        val executor = Executors.newSingleThreadExecutor()
        val analyzer = TextAnalyzer(expiryMode = { controller.expiryMode }) { result ->
            controller.onResult(result)
            exposure.onBrightness(camera, result.brightness)
        }
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var disposed = false

        providerFuture.addListener({
            if (disposed) return@addListener
            val p = providerFuture.get()
            provider = p
            val previewBuilder = Preview.Builder()
            useContinuousPictureFocus(previewBuilder)
            val preview = previewBuilder.build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                // Etiketteki küçük, noktalı baskıları okuyabilmek için yüksek çözünürlük.
                                Size(1920, 1080),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                            ),
                        )
                        .build(),
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { it.setAnalyzer(executor, analyzer) }
            try {
                p.unbindAll()
                camera = p.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                )
            } catch (e: Exception) {
                Haptics.error()
                Speaker.speak("Kamera açılamadı.")
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            disposed = true
            provider?.unbindAll()
            camera = null
            analyzer.close()
            executor.shutdown()
            Speaker.stop()
        }
    }

    ScreenColumn(title = if (expiryMode) "Son kullanma tarihi" else "Yazı okuma") {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    // Kamera görüntüsü ekran okuyucu için anlamsız; atla.
                    .clearAndSetSemantics { },
            ) {
                if (hasPermission) {
                    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                } else {
                    InfoText("Kamera izni bekleniyor.")
                }
            }
            ButtonGrid(
                modifier = Modifier.weight(1f),
                columns = 2,
                items = listOf(
                    GridItem("Tekrar oku", confirm = false) { controller.repeatLast() },
                    GridItem(if (paused) "Devam" else "Dur", confirm = false) {
                        paused = controller.togglePause()
                    },
                    GridItem(if (torchOn) "Feneri kapat" else "Feneri aç", confirm = false) {
                        val cam = camera
                        if (cam == null || !cam.cameraInfo.hasFlashUnit()) {
                            Speaker.speak("Bu cihazda fener yok.")
                        } else {
                            torchOn = !torchOn
                            controller.torchOn = torchOn
                            cam.cameraControl.enableTorch(torchOn)
                            Speaker.speak(if (torchOn) "Fener açıldı." else "Fener kapandı.")
                        }
                    },
                    if (hasPermission) {
                        GridItem(if (expiryMode) "Yazı okumaya geç" else "Son kullanma tarihi", confirm = false) {
                            expiryMode = !expiryMode
                            controller.setExpiryMode(expiryMode)
                        }
                    } else {
                        GridItem("Kamera izni ver", confirm = false) {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                ),
            )
        }
    }
}

/**
 * Kameranın sürekli "fotoğraf" odağını kullanmasını ister: yazıya daha hızlı ve keskin odaklanır.
 * (Varsayılan sürekli "video" odağı daha yavaş ve yumuşaktır.)
 */
@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
private fun useContinuousPictureFocus(builder: Preview.Builder) {
    Camera2Interop.Extender(builder).setCaptureRequestOption(
        CaptureRequest.CONTROL_AF_MODE,
        CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
    )
}

/**
 * Pozlamayı otomatik düzeltir: görüntü çok parlaksa (parlama) biraz karartır,
 * çok karanlıksa biraz aydınlatır. Saniyede en fazla bir küçük adım.
 */
private class ExposureTuner {
    private var lastChangeAt = 0L

    fun onBrightness(camera: Camera?, brightness: Int) {
        val cam = camera ?: return
        val state = cam.cameraInfo.exposureState
        if (!state.isExposureCompensationSupported) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastChangeAt < 1500) return
        val range = state.exposureCompensationRange
        val index = state.exposureCompensationIndex
        // Ölçülü düzeltme: en fazla 2 adım karart, 1 adım aydınlat; beyaz kağıdı karanlığa boğma.
        val minIndex = maxOf(range.lower, -2)
        val maxIndex = minOf(range.upper, 1)
        val target = when {
            brightness > 225 && index > minIndex -> index - 1
            brightness < 50 && index < maxIndex -> index + 1
            // Işık normale döndüyse yavaşça sıfıra dön.
            brightness in 90..200 && index > 0 -> index - 1
            brightness in 90..200 && index < 0 -> index + 1
            else -> return
        }
        lastChangeAt = now
        cam.cameraControl.setExposureCompensationIndex(target)
    }
}
