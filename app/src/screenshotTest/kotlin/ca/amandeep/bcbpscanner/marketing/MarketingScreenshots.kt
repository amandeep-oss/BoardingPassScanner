package ca.amandeep.bcbpscanner.marketing

import android.content.res.Configuration
import android.graphics.BitmapFactory
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ca.amandeep.bcbpscanner.R
import ca.amandeep.bcbpscanner.ScanningViewModel
import ca.amandeep.bcbpscanner.flightlog.BackupActions
import ca.amandeep.bcbpscanner.flightlog.BackupLayout
import ca.amandeep.bcbpscanner.flightlog.FlightList
import ca.amandeep.bcbpscanner.flightlog.FlightLogEntry
import ca.amandeep.bcbpscanner.flightlog.ScannedFlight
import ca.amandeep.bcbpscanner.flightlog.drive.ConnectedDriveActions
import ca.amandeep.bcbpscanner.flightlog.drive.DriveHeader
import ca.amandeep.bcbpscanner.flightlog.drive.DriveTicket
import ca.amandeep.bcbpscanner.flightlog.drive.OptionsMenu
import ca.amandeep.bcbpscanner.ui.boardingpass.AirportToNameMap
import ca.amandeep.bcbpscanner.ui.boardingpass.FlightTicket
import ca.amandeep.bcbpscanner.ui.boardingpass.ticketShape
import ca.amandeep.bcbpscanner.ui.boardingpass.ticketSize
import ca.amandeep.bcbpscanner.ui.camera.CameraOverlay
import ca.amandeep.bcbpscanner.ui.theme.BCBPScannerTheme
import com.android.tools.screenshot.PreviewTest
import com.ncredinburgh.iata.Parser
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

@Preview(name = "Pixel_9_Day", device = Devices.PIXEL_9, locale = "en-rUS", uiMode = Configuration.UI_MODE_NIGHT_NO)
private annotation class PreviewPixelDay

private fun flight(date: String, from: String, to: String, carrier: String, number: String) =
    FlightLogEntry("$carrier$number-$date", from, to, carrier, number, LocalDate.parse(date))

private val paris = flight("2026-12-18", "JFK", "CDG", "AF", "7")
private val tokyo = flight("2026-12-01", "JFK", "HND", "JL", "5")
private val newYork = flight("2026-11-24", "DXB", "JFK", "EK", "201")

private val flights = listOf(
    paris,
    flight("2026-12-13", "LHR", "EWR", "UA", "17"),
    flight("2026-12-10", "SIN", "LHR", "SQ", "322"),
    flight("2026-12-05", "HND", "SIN", "NH", "841"),
    tokyo,
    newYork,
    flight("2026-11-18", "EWR", "DXB", "UA", "164"),
    flight("2026-11-09", "LHR", "EWR", "UA", "17"),
    flight("2026-11-05", "JFK", "LHR", "VS", "4"),
)

@PreviewTest
@PreviewPixelDay
@Composable
private fun ParisScreenshot() = Pass("paris", paris, seat = "1A", locator = "L7Q9VD", sequence = "12")

@PreviewTest
@PreviewPixelDay
@Composable
private fun TokyoScreenshot() = Pass("tokyo", tokyo, seat = "1K", locator = "K2HT7P", sequence = "8")

@PreviewTest
@PreviewPixelDay
@Composable
private fun NewYorkScreenshot() = Pass("new-york", newYork, seat = "2K", locator = "J9PK2S", sequence = "10")

@PreviewTest
@PreviewPixelDay
@Preview(name = "Pixel_9_Night", device = Devices.PIXEL_9, locale = "en-rUS", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun FlightLogScreenshot() {
    Device {
        SharedTransitionLayout {
            FlightList(backup = {}, flights = flights, expandedId = null, onBack = {}, onOpen = {})
        }
    }
}

@PreviewTest
@PreviewPixelDay
@Composable
private fun BackupScreenshot() {
    Device {
        BackupLayout(R.string.backup_title, rememberScrollState(), {}) {
            BackupActions(count = 42, onExport = {}, onImport = {})
            DriveTicket {
                DriveHeader(subtitle = {
                    Text(
                        "alex@example.com",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorResource(R.color.boarding_pass_secondary),
                    )
                }) {
                    OptionsMenu(stringResource(R.string.drive_account_options)) {}
                }
                ConnectedDriveActions(
                    icon = Icons.Outlined.CloudDone,
                    status = stringResource(R.string.drive_last, stringResource(R.string.drive_today, "8:45 AM")),
                    automatic = true,
                    count = 42,
                    onEnable = {},
                    onBackup = {},
                    onHistory = {},
                )
            }
        }
    }
}

@Composable
private fun Device(camera: Boolean = false, content: @Composable () -> Unit) {
    BCBPScannerTheme(dynamicColor = false) {
        val background = if (camera) Color.Black else colorResource(R.color.boarding_pass_sheet)
        Box(Modifier.fillMaxSize().background(background)) {
            // Pin the same blue accent as the reference device, independent of wallpaper.
            MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(primary = Color(0xFF42628A))) {
                content()
            }
            val foreground = if (camera || isSystemInDarkTheme()) Color.White else Color.Black
            CompositionLocalProvider(LocalContentColor provides foreground) {
                // The camera center is 71 px below the screen edge on the 1080 px frame.
                SyntheticStatusBar(Modifier.offset(y = 4.dp))
            }
        }
    }
}

@PreviewTest
@PreviewPixelDay
@Composable
private fun ScannerScreenshot() {
    Device(camera = true) {
        Box(Modifier.fillMaxSize()) { CameraScene("paris", focused = true) }
    }
}

private val project = generateSequence(File(".").absoluteFile) { it.parentFile }
    .first { it.resolve("hosting/posters/manifest.json").isFile }

@Composable
private fun BoxScope.CameraScene(city: String, focused: Boolean = false) {
    val bytes = project.resolve("app/src/screenshotTest/camera/$city.jpg").readBytes()
    // Only Paris also supplies a full-resolution scanner view.
    val options = BitmapFactory.Options().apply { inSampleSize = if (city == "paris" && !focused) 4 else 1 }
    val photo = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)).asImageBitmap()
    Image(photo, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    if (focused) {
        val shade = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.48f), 0.21f to Color.Transparent)
        Box(Modifier.matchParentSize().background(shade))
    }
    CameraOverlay(ScanningViewModel.State.Detecting, false, {}, {}, {})
}

@Composable
private fun Pass(city: String, flight: FlightLogEntry, seat: String, locator: String, sequence: String) {
    // Compose previews skip BCBPScannerApplication and must have the labels on the first frame.
    AirportToNameMap.loadCities(LocalContext.current.assets)
    for (code in listOf(flight.from, flight.to)) {
        check(AirportToNameMap.getCityForCode(code).isNotBlank()) { "Missing city for $code" }
    }
    val security = if (flight.from == "JFK") "3" else "0"
    val row = "M1MORGAN/ALEX         E$locator " + flight.from + flight.to + flight.carrier + " " +
        flight.flightNumber.padStart(5, '0') + flight.date.dayOfYear.toString().padStart(3, '0') +
        "F" + seat.padStart(4, '0') + sequence.padStart(4, '0') + " 118>600120000000000000$security " + flight.carrier + " "
    val page = ScannedFlight(Parser().parse(row), 0, flight.date)
    // Layoutlib supports WebP byte arrays but returns null from decodeFile.
    val posters = project.resolve("hosting/posters")
    val manifest = JSONObject(posters.resolve("manifest.json").readText())
    val file = posters.resolve(manifest.getJSONObject("posters").getJSONObject(city).getString("file"))
    val bytes = file.readBytes()
    val artwork = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)).asImageBitmap()
    Device(camera = true) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CameraScene(city)
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.42f)))
            Surface(
                modifier = ticketSize,
                shape = ticketShape,
                color = colorResource(R.color.boarding_pass_sheet),
                contentColor = colorResource(R.color.boarding_pass_ink),
            ) {
                FlightTicket(page, artwork = artwork)
            }
        }
    }
}
