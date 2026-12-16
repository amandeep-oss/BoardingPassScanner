package ca.amandeep.bcbpscanner

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.IntentCompat
import ca.amandeep.bcbpscanner.ScanningViewModel.State
import com.canhub.cropper.CropImageContract
import com.canhub.cropper.CropImageContractOptions
import com.canhub.cropper.CropImageOptions
import com.canhub.cropper.CropImageView

// Only the picker and cropper need the activity. A running batch belongs to the view model.
internal class ImportBarcodeLauncher(activity: ComponentActivity, private val model: ScanningViewModel) {
    private val picker = activity.registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { images ->
        if (model.state == State.Picking) {
            if (images.isEmpty()) model.cancelImport() else model.importImages(images)
        }
    }

    private val cropper = activity.registerForActivityResult(CropImageContract()) { result ->
        val pending = model.state as? State.Cropping ?: return@registerForActivityResult
        val uri = result.uriContent
        if (result.isSuccessful && uri != null) {
            model.importImages(listOf(uri), pending)
        } else {
            model.cancelImport()
        }
    }

    fun launch() {
        if (!model.startPicking()) return
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    fun crop(request: State.NeedsCrop) {
        if (!model.startCrop(request)) return
        cropper.launch(
            CropImageContractOptions(
                uri = request.uri,
                cropImageOptions = CropImageOptions(
                    guidelines = CropImageView.Guidelines.ON,
                    imageSourceIncludeCamera = false,
                ),
            ),
        )
    }

    fun handleShare(intent: Intent) {
        if (intent.type?.startsWith("image/") != true) return
        val streams = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> return
        }
        val images = streams.ifEmpty {
            intent.clipData?.let { clip -> List(clip.itemCount) { clip.getItemAt(it).uri } }.orEmpty().filterNotNull()
        }.filter { it.scheme == ContentResolver.SCHEME_CONTENT }
        model.importImages(images)
    }
}
