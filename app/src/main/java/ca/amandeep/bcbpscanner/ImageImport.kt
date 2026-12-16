package ca.amandeep.bcbpscanner

import ca.amandeep.bcbpscanner.flightlog.FlightLogEntry
import ca.amandeep.bcbpscanner.flightlog.FlightLogStore
import ca.amandeep.bcbpscanner.flightlog.ScannedFlight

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
