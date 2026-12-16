package ca.amandeep.bcbpscanner

import android.content.Context
import android.net.Uri
import ca.amandeep.bcbpscanner.flightlog.FlightLogEntry
import ca.amandeep.bcbpscanner.flightlog.FlightLogStore
import ca.amandeep.bcbpscanner.flightlog.ScannedFlight
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

internal sealed interface ImageImport {
    class Decoded(val pages: List<ScannedFlight>, val unreadable: Int) : ImageImport

    class NeedsCrop(val uri: Uri, val date: LocalDate?) : ImageImport

    data object InvalidImage : ImageImport

    data object NoBarcode : ImageImport
}

// Keep the bitmap lifetime to one image. Only decoded passes survive to the save step.
internal suspend fun decodeImages(
    context: Context,
    images: List<Uri>,
    cropped: Boolean,
    originalDate: LocalDate?,
    onProgress: (Int) -> Unit,
): ImageImport {
    if (images.isEmpty()) return ImageImport.InvalidImage
    val pages = mutableListOf<ScannedFlight>()
    var unreadable = 0
    BoardingPassDecoder(tryDownscale = true).use { scanner ->
        for ((index, uri) in images.withIndex()) {
            onProgress(index + 1)
            val (date, decoded) = try {
                withContext(Dispatchers.IO) {
                    val captured = if (cropped) originalDate else context.contentResolver.captureDate(uri)
                    val pass = scanner.scanFile(context, uri)
                    captured to pass?.let { ScannedFlight.pages(it, captured) }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                if (images.size == 1) return ImageImport.InvalidImage
                unreadable++
                continue
            }
            when {
                !decoded.isNullOrEmpty() -> pages.addAll(decoded)
                images.size > 1 -> unreadable++
                cropped -> return ImageImport.NoBarcode
                else -> return ImageImport.NeedsCrop(uri, date)
            }
        }
    }
    return ImageImport.Decoded(pages, unreadable)
}

internal data class ImportResult(
    val flights: List<FlightLogEntry>,
    val pages: List<ScannedFlight>,
    val added: Int,
    val matched: Int,
)

internal fun FlightLogStore.importPages(pages: List<ScannedFlight>): ImportResult {
    val entries = pages.map { FlightLogEntry.from(it) }
    val batch = saveBatch(entries.filterNotNull())
    val resolved = batch.resolved.iterator()
    val display = mutableListOf<ScannedFlight>()
    val positions = mutableMapOf<String, Int>()
    for ((index, page) in pages.withIndex()) {
        if (entries[index] == null) {
            display.add(page)
            continue
        }
        // Preserve selection order, but show the last rescan and the user's corrected date.
        val saved = resolved.next()
        val position = positions.getOrPut(saved.id) {
            display.add(page)
            display.lastIndex
        }
        display[position] = page.copy(date = saved.date)
    }
    return ImportResult(batch.flights, display, batch.added, batch.resolved.size)
}
