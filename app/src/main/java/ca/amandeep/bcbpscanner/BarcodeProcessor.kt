package ca.amandeep.bcbpscanner

import androidx.annotation.MainThread
import ca.amandeep.bcbpscanner.ScanningViewModel.State
import com.github.ajalt.timberkt.Timber.e
import com.google.mlkit.md.barcodedetection.BarcodeReticleGraphic
import com.google.mlkit.md.barcodedetection.BarcodeScrimGraphic
import com.google.mlkit.md.camera.FrameMetadata
import com.google.mlkit.md.camera.FrameProcessorBase
import com.google.mlkit.md.camera.GraphicOverlay
import com.ncredinburgh.iata.model.IataCode

class BarcodeProcessor(
    private val scanningViewModel: ScanningViewModel,
) :
    FrameProcessorBase<List<IataCode>>() {
    private val decoder = BoardingPassDecoder()

    override fun shouldProcess() = scanningViewModel.state is State.Detecting

    override suspend fun detectInImage(bytes: ByteArray, metadata: FrameMetadata) =
        decoder.scanFrame(bytes, metadata)

    @MainThread
    override fun onSuccess(
        results: List<IataCode>,
        graphicOverlay: GraphicOverlay,
    ) {
        if (scanningViewModel.state !is State.Detecting) return
        val pass = scanningViewModel.nextScannablePass(results)
        if (pass == null) {
            if (graphicOverlay.graphic is BarcodeReticleGraphic) return
            graphicOverlay.graphic = BarcodeReticleGraphic(graphicOverlay)
        } else {
            graphicOverlay.graphic = BarcodeScrimGraphic(graphicOverlay)
            scanningViewModel.setDetected(pass)
        }
    }

    override fun onFailure(e: Exception) {
        e(e) { "Barcode detection failed!" }
    }

    override fun stop() {
        super.stop()
        decoder.close()
    }
}
