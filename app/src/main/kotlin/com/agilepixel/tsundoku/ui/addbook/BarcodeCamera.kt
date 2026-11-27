package com.agilepixel.tsundoku.ui.addbook

import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode

/**
 * A live camera view that reports every book-style barcode it sees. It stays open, so several
 * books can be scanned in a row. The caller decides which codes to act on.
 */
@Composable
fun BarcodeCamera(onBarcode: (String) -> Unit, modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val currentOnBarcode by rememberUpdatedState(onBarcode)

  val scanner = remember {
    // Books carry EAN-13 barcodes; looking for nothing else keeps scanning quick.
    BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_EAN_13).build())
  }
  val controller = remember {
    LifecycleCameraController(context).apply {
      val executor = ContextCompat.getMainExecutor(context)
      setImageAnalysisAnalyzer(
        executor,
        MlKitAnalyzer(listOf(scanner), ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED, executor) { result ->
          result.getValue(scanner)?.firstNotNullOfOrNull { it.rawValue }?.let { currentOnBarcode(it) }
        },
      )
    }
  }

  DisposableEffect(lifecycleOwner) {
    controller.bindToLifecycle(lifecycleOwner)
    onDispose {
      controller.unbind()
      scanner.close()
    }
  }

  AndroidView(
    modifier = modifier,
    factory = { viewContext ->
      PreviewView(viewContext).apply {
        scaleType = PreviewView.ScaleType.FILL_CENTER
        this.controller = controller
      }
    },
  )
}
