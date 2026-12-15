package ca.amandeep.bcbpscanner

import android.Manifest
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidViewBinding
import androidx.core.content.IntentCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.amandeep.bcbpscanner.ScanningViewModel.State
import ca.amandeep.bcbpscanner.databinding.CameraBinding
import ca.amandeep.bcbpscanner.flightlog.FlightLogScreen
import ca.amandeep.bcbpscanner.ui.boardingpass.BoardingPass
import ca.amandeep.bcbpscanner.ui.boardingpass.BoardingPassDialog
import ca.amandeep.bcbpscanner.ui.boardingpass.PosterStore
import ca.amandeep.bcbpscanner.ui.camera.CameraOverlay
import ca.amandeep.bcbpscanner.ui.camera.PermissionRequestScreen
import ca.amandeep.bcbpscanner.ui.theme.BCBPScannerTheme
import com.github.ajalt.timberkt.d
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState

class ScanningActivity : ComponentActivity() {
    private val viewModel by viewModels<ScanningViewModel>()
    private val importBarcodeLauncher = ImportBarcodeLauncher(
        activity = this,
        onBegin = { viewModel.startImport() },
        onBarcodeSelected = { viewModel.setDetected(it) },
        onCancel = { viewModel.cancelImport() },
    )

    override fun onStart() {
        super.onStart()
        PosterStore.get(this).start()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSharedImage(intent)
    }

    private fun handleSharedImage(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND || intent.type?.startsWith("image/") != true) return
        val image = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        if (image?.scheme == ContentResolver.SCHEME_CONTENT) {
            importBarcodeLauncher.importImage(image)
        } else {
            importBarcodeLauncher.showInvalidImage()
        }
    }

    @OptIn(
        ExperimentalPermissionsApi::class,
    )
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scanningCameraController = ScanningCameraController(
            lifecycleOwner = this,
            viewModelProvider = ViewModelProvider(this),
        )
        if (savedInstanceState == null) handleSharedImage(intent)

        setContent {
            val state by viewModel.stateFlow.collectAsStateWithLifecycle()
            val flashOn by viewModel.flashOnFlow.collectAsStateWithLifecycle()
            val savedFlights by viewModel.savedFlights.collectAsStateWithLifecycle()
            val logError by viewModel.flightLogError.collectAsStateWithLifecycle()

            val cameraPermissionState = rememberPermissionState(permission = Manifest.permission.CAMERA)
            BackHandler(enabled = state == State.FlightLog, onBack = viewModel::closeFlightLog)
            LaunchedEffect(logError) {
                logError?.let { error ->
                    Toast.makeText(this@ScanningActivity, error, Toast.LENGTH_SHORT).show()
                    viewModel.flightLogError.value = null
                }
            }
            // Start detecting when the permission is granted.
            LaunchedEffect(cameraPermissionState) {
                if (cameraPermissionState.status.isGranted) {
                    viewModel.setStateDetecting()
                }
            }

            BCBPScannerTheme {
                if (state == State.FlightLog) {
                    FlightLogScreen(
                        flights = savedFlights,
                        onBack = viewModel::closeFlightLog,
                        onRemove = viewModel::removeFlight,
                        onChangeDate = viewModel::changeFlightDate,
                    )
                } else if (cameraPermissionState.status.isGranted) {
                    Box(Modifier.fillMaxSize()) {
                        // The camera preview is an Android view
                        AndroidViewBinding(
                            modifier = Modifier.fillMaxSize(),
                            factory = { inflater, parent, attachToParent ->
                                CameraBinding.inflate(inflater, parent, attachToParent).apply {
                                    d { "Camera preview update" }
                                    scanningCameraController.attachPreview(
                                        cameraPreview = cameraPreview,
                                        cameraPreviewGraphicOverlay = cameraPreviewGraphicOverlay,
                                    )
                                    viewModel.setStateDetecting()
                                }
                            },
                        )
                        CameraOverlay(
                            state = state,
                            isFlashOn = flashOn,
                            setFlash = { viewModel.flashOn = !flashOn },
                            onOpenLibrary = importBarcodeLauncher::launch,
                            onOpenFlightLog = viewModel::openFlightLog,
                        )
                    }
                } else {
                    PermissionRequestScreen(
                        onOpenLibrary = importBarcodeLauncher::launch,
                        onOpenFlightLog = viewModel::openFlightLog,
                        launchCameraPermissionRequest = cameraPermissionState::launchPermissionRequest,
                    )
                }

                if (state == State.Importing) {
                    BackHandler(onBack = importBarcodeLauncher::cancel)
                    // Block scanner shortcuts until the pending import completes.
                    Surface(modifier = Modifier.fillMaxSize(), color = androidx.compose.ui.graphics.Color.Transparent) {
                        if (importBarcodeLauncher.showProgress) {
                            Box(contentAlignment = Alignment.Center) {
                                ScanningImageIndicator()
                            }
                        }
                    }
                }

                val detectedPass = state as? State.Detected
                if (detectedPass != null) {
                    BoardingPassDialog(onDismiss = viewModel::dismissPass) {
                        BoardingPass(iataCode = detectedPass.code)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanningImageIndicator() {
    Surface(
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        shape = CircleShape,
        color = colorResource(R.color.boarding_pass_sheet),
        contentColor = colorResource(R.color.boarding_pass_ink),
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = colorResource(R.color.boarding_pass_ink),
            )
            Text(stringResource(R.string.scanning_image), style = MaterialTheme.typography.labelLarge)
        }
    }
}
