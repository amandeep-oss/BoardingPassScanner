package ca.amandeep.bcbpscanner.ui.camera

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.amandeep.bcbpscanner.R
import ca.amandeep.bcbpscanner.ScanningViewModel

/**
 * The overlay that is displayed on top of the camera preview.
 * It contains the scan instructions and shortcuts for flash, gallery, and the flight log.
 *
 * @param isFlashOn Whether the flash is on or not.
 * @param setFlash A function that sets the flash on or off.
 * @param onOpenLibrary A function that opens the photo library on the phone.
 */
@Composable
fun CameraOverlay(
    state: ScanningViewModel.State,
    isFlashOn: Boolean,
    setFlash: (Boolean) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenFlightLog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Background will be assumed to be dark, so content color should be bright/white
    CompositionLocalProvider(
        LocalContentColor provides Color.White,
    ) {
        Column(modifier) {
            Spacer(modifier = Modifier.fillMaxHeight(0.1f))
            Crossfade(state !is ScanningViewModel.State.Detected) { isScanning ->
                if (isScanning) {
                    Text(
                        modifier = Modifier.fillMaxWidth(),
                        text = stringResource(R.string.find_instruction),
                        textAlign = TextAlign.Center,
                        fontSize = 20.sp,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.5f),
                                offset = Offset(2f, 2f),
                                blurRadius = 8f,
                            ),
                        ),
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Box(
                Modifier.fillMaxHeight(0.3f).fillMaxWidth().padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier.widthIn(max = 272.dp).fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ScannerShortcut(stringResource(R.string.camera_flash), { setFlash(!isFlashOn) }, Modifier.weight(1f)) {
                        Icon(
                            painter = painterResource(if (isFlashOn) R.drawable.ic_flash_on else R.drawable.ic_flash_off),
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    ScannerShortcut(stringResource(R.string.camera_gallery), onOpenLibrary, Modifier.weight(1f)) {
                        Icon(painterResource(R.drawable.ic_photo_library), null, Modifier.size(28.dp))
                    }
                    ScannerShortcut(stringResource(R.string.flight_log), onOpenFlightLog, Modifier.weight(1f)) {
                        Icon(Icons.Outlined.History, null, Modifier.size(28.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannerShortcut(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxHeight().semantics { role = Role.Button },
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF2B2723).copy(alpha = 0.9f),
        contentColor = Color.White,
    ) {
        Column(
            modifier = Modifier.heightIn(min = 76.dp).padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            icon()
            Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
@Preview
private fun CameraOverlayPreview() {
    Box(Modifier.background(Color.Black)) {
        CameraOverlay(
            state = ScanningViewModel.State.Detecting,
            isFlashOn = false,
            setFlash = {},
            onOpenLibrary = {},
            onOpenFlightLog = {},
        )
    }
}
