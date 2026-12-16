package ca.amandeep.bcbpscanner

import android.Manifest
import android.content.Intent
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidViewBinding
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
import kotlinx.coroutines.delay

class ScanningActivity : ComponentActivity() {
    private val viewModel by viewModels<ScanningViewModel>()
    private lateinit var importBarcodeLauncher: ImportBarcodeLauncher

    override fun onStart() {
        super.onStart()
        PosterStore.get(this).start()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        importBarcodeLauncher.handleShare(intent)
    }

    @OptIn(
        ExperimentalPermissionsApi::class,
    )
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        importBarcodeLauncher = ImportBarcodeLauncher(this, viewModel)

        val scanningCameraController = ScanningCameraController(
            lifecycleOwner = this,
            viewModelProvider = ViewModelProvider(this),
        )
        if (savedInstanceState == null) importBarcodeLauncher.handleShare(intent)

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
                        transfer = viewModel.transfer,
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

                (state as? State.Importing)?.let {
                    ImportOverlay(it, importBarcodeLauncher::crop, viewModel::cancelImport)
                }

                val imported = state as? State.Imported
                val pages = when (val current = state) {
                    is State.Detected -> current.pages
                    is State.Imported -> current.pages
                    else -> emptyList()
                }
                if (imported?.summary != null) {
                    ImportReport(imported.summary, pages.isNotEmpty(), viewModel::viewImported, viewModel::dismissPass)
                } else if (pages.isNotEmpty()) {
                    BoardingPassDialog(onDismiss = viewModel::dismissPass) {
                        BoardingPass(pages)
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportReport(
    summary: ScanningViewModel.ImportSummary,
    hasPages: Boolean,
    onView: () -> Unit,
    onDone: () -> Unit,
) {
    val lines = listOfNotNull(
        if (summary.failed) stringResource(R.string.flight_log_error) else stringResource(R.string.import_added, summary.added),
        if (summary.duplicates > 0) stringResource(R.string.import_existing, summary.duplicates) else null,
        if (summary.unreadable > 0) stringResource(R.string.import_unreadable, summary.unreadable) else null,
        if (summary.incomplete > 0) stringResource(R.string.import_incomplete, summary.incomplete) else null,
    )
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.import_summary)) },
        text = { Text(lines.joinToString("\n")) },
        confirmButton = {
            if (hasPages) {
                TextButton(onClick = onView) { Text(stringResource(R.string.import_view)) }
            } else {
                TextButton(onClick = onDone) { Text(stringResource(android.R.string.ok)) }
            }
        },
        dismissButton = {
            if (hasPages) TextButton(onClick = onDone) { Text(stringResource(R.string.import_done)) }
        },
        containerColor = colorResource(R.color.boarding_pass_sheet),
        titleContentColor = colorResource(R.color.boarding_pass_ink),
        textContentColor = colorResource(R.color.boarding_pass_secondary),
    )
}

@Composable
private fun ImportOverlay(pending: State.Importing, crop: (State.NeedsCrop) -> Unit, cancel: () -> Unit) {
    BackHandler(onBack = cancel)
    Surface(modifier = Modifier.fillMaxSize(), color = androidx.compose.ui.graphics.Color.Transparent) {
        when (pending) {
            State.Picking, is State.Cropping -> Unit
            is State.NeedsCrop -> LaunchedEffect(pending, crop) { crop(pending) }
            is State.ImportError -> AlertDialog(
                onDismissRequest = cancel,
                title = { Text(stringResource(R.string.barcode_fail_parse_title)) },
                text = { Text(stringResource(pending.message)) },
                confirmButton = { TextButton(onClick = cancel) { Text(stringResource(android.R.string.ok)) } },
            )
            is State.Scanning, State.Saving -> {
                val show by produceState(initialValue = pending is State.Scanning && pending.total > 1) {
                    delay(300)
                    value = true
                }
                if (show) {
                    val label = when {
                        pending !is State.Scanning -> stringResource(R.string.saving_flights)
                        pending.total == 1 -> stringResource(R.string.scanning_image)
                        else -> stringResource(R.string.scanning_images, pending.current, pending.total)
                    }
                    Box(contentAlignment = Alignment.Center) { ScanningImageIndicator(label) }
                }
            }
        }
    }
}

@Composable
private fun ScanningImageIndicator(label: String) {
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
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}
