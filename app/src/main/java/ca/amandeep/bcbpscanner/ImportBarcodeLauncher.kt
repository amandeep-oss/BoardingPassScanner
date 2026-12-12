package ca.amandeep.bcbpscanner

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.canhub.cropper.CropImageContract
import com.canhub.cropper.CropImageContractOptions
import com.canhub.cropper.CropImageOptions
import com.canhub.cropper.CropImageView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.mlkit.vision.common.InputImage
import com.ncredinburgh.iata.model.IataCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.resume

class ImportBarcodeLauncher(
    private val activity: ComponentActivity,
    private val onBegin: () -> Unit,
    private val onBarcodeSelected: (IataCode) -> Unit,
    private val onCancel: () -> Unit,
) {
    private val scanner = BarcodeProcessor.createScanner()
    private var decoding: Job? = null

    init {
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                scanner.close()
            }
        })
    }

    private val pickMediaLauncher =
        activity.registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) importImage(uri) else onCancel()
        }

    private val cropImageLauncher =
        activity.registerForActivityResult(CropImageContract()) { result ->
            val uri = result.uriContent
            if (result.isSuccessful && uri != null) {
                processImage(uri, allowCrop = false)
            } else {
                onCancel()
            }
        }

    fun launch() {
        onBegin()
        if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(activity)) {
            pickMediaLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } else {
            cropImage()
        }
    }

    fun importImage(uri: Uri) {
        onBegin()
        processImage(uri, allowCrop = true)
    }

    fun showInvalidImage() = showError(R.string.barcode_fail_open_body)

    private fun processImage(uri: Uri, allowCrop: Boolean) {
        decoding?.cancel()
        decoding = activity.lifecycleScope.launch {
            val image = try {
                withContext(Dispatchers.IO) { InputImage.fromFilePath(activity, uri) }
            } catch (_: IOException) {
                showInvalidImage()
                return@launch
            } catch (_: SecurityException) {
                showInvalidImage()
                return@launch
            } catch (_: IllegalArgumentException) {
                showInvalidImage()
                return@launch
            }

            val code = suspendCancellableCoroutine { continuation ->
                scanner.process(image).addOnCompleteListener { task ->
                    val parsed = if (task.isSuccessful) {
                        task.result.orEmpty().firstNotNullOfOrNull(BarcodeProcessor::parseBarcode)
                    } else {
                        null
                    }
                    continuation.resume(parsed)
                }
            }

            if (code != null) {
                onBarcodeSelected(code)
            } else if (allowCrop) {
                cropImage(uri)
            } else {
                showError(R.string.barcode_fail_parse_body)
            }
        }
    }

    private fun showError(
        @StringRes body: Int,
    ) {
        onBegin()
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.barcode_fail_parse_title)
            .setMessage(body)
            .setPositiveButton(android.R.string.ok, null)
            .setOnDismissListener { onCancel() }
            .show()
    }

    private fun cropImage(uri: Uri? = null) =
        cropImageLauncher.launch(
            CropImageContractOptions(
                uri = uri,
                cropImageOptions = CropImageOptions(
                    guidelines = CropImageView.Guidelines.ON,
                    imageSourceIncludeCamera = false,
                ),
            ),
        )
}
