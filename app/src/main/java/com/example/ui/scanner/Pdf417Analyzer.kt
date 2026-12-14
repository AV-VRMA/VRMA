package com.example.ui.scanner

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage

private fun buildBoardingPassScannerOptions(): BarcodeScannerOptions {
    return BarcodeScannerOptions.Builder()
        .setBarcodeFormats(
            Barcode.FORMAT_PDF417,
            Barcode.FORMAT_AZTEC,
            Barcode.FORMAT_DATA_MATRIX,
            Barcode.FORMAT_QR_CODE
        )
        .build()
}

/**
 * CameraX ImageAnalysis analyzer supporting all boarding pass 2D barcode formats:
 * PDF417, Aztec, Data Matrix, and QR Code.
 */
class Pdf417BarcodeAnalyzer(
    private val isPaused: () -> Boolean,
    private val onPdf417Detected: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private val scanner: BarcodeScanner = BarcodeScanning.getClient(buildBoardingPassScannerOptions())

    @Volatile
    private var lastTriggerElapsedMs: Long = 0L

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        if (isPaused()) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        val now = SystemClock.elapsedRealtime()
        if (now - lastTriggerElapsedMs < 1400L) {
            imageProxy.close()
            return
        }

        val inputImage = InputImage.fromMediaImage(
            mediaImage,
            imageProxy.imageInfo.rotationDegrees
        )

        scanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                val rawValue = barcodes
                    .firstOrNull { !it.rawValue.isNullOrBlank() }
                    ?.rawValue
                if (!rawValue.isNullOrBlank() && !isPaused()) {
                    lastTriggerElapsedMs = SystemClock.elapsedRealtime()
                    onPdf417Detected(rawValue)
                }
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    fun close() {
        scanner.close()
    }
}

/**
 * Decodes PDF417, Aztec, Data Matrix, or QR Code boarding passes from gallery images/screenshots.
 */
object Pdf417ImageDecoder {

    fun decodeFromUri(
        context: Context,
        uri: Uri,
        onFound: (String) -> Unit,
        onNotFound: () -> Unit,
        onError: () -> Unit
    ) {
        val inputImage = try {
            InputImage.fromFilePath(context, uri)
        } catch (_: Exception) {
            onError()
            return
        }

        val scanner = BarcodeScanning.getClient(buildBoardingPassScannerOptions())

        scanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                val raw = barcodes
                    .firstOrNull { !it.rawValue.isNullOrBlank() }
                    ?.rawValue
                if (!raw.isNullOrBlank()) {
                    onFound(raw)
                } else {
                    onNotFound()
                }
            }
            .addOnFailureListener {
                onError()
            }
            .addOnCompleteListener {
                scanner.close()
            }
    }
}
