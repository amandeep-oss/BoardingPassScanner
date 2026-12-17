package ca.amandeep.bcbpscanner.flightlog

import android.content.Context
import android.util.AtomicFile
import ca.amandeep.bcbpscanner.flightlog.drive.DriveBackup
import org.json.JSONArray
import java.io.File
import java.io.FileNotFoundException
import java.time.LocalDate

internal class FlightLogStore(path: File, private val cipher: FlightLogCipher = FlightLogCipher(), private val onChange: () -> Unit = {}) {
    constructor(context: Context) : this(File(context.noBackupFilesDir, "flight-log.json"), onChange = { DriveBackup(context).changed() })

    private val file = AtomicFile(path)

    fun read(): List<FlightLogEntry> = synchronized(fileLock) { readFile() }

    fun save(entries: List<FlightLogEntry>): List<FlightLogEntry> = saveBatch(entries).flights

    data class BatchResult(
        val flights: List<FlightLogEntry>,
        val resolved: List<FlightLogEntry>,
        val added: Int,
    )

    // Resolve each input in order and write the encrypted log at most once.
    fun saveBatch(entries: List<FlightLogEntry>): BatchResult {
        val resolved = mutableListOf<FlightLogEntry>()
        var added = 0
        val flights = update { original ->
            val updated = original.toMutableList()
            entries.forEach { resolved.add(updated.merge(it)) }
            added = updated.size - original.size
            updated
        }
        return BatchResult(flights, resolved, added)
    }

    private fun MutableList<FlightLogEntry>.merge(entry: FlightLogEntry): FlightLogEntry {
        val index = indexOfFirst { it.matchesScannedFlight(entry) }
        if (index < 0) {
            add(entry)
            return entry
        }
        // Rescans can enrich an older entry without undoing a year correction.
        val old = this[index]
        val saved = old.copy(
            marketingCarrier = entry.marketingCarrier ?: old.marketingCarrier,
            barcode = entry.barcode,
            fallback = FlightDetails(
                passenger = old.passenger.takeIf { entry.passenger == null },
                bookingReference = old.bookingReference.takeIf { entry.bookingReference == null },
                seat = old.seat.takeIf { entry.seat == null },
            ),
        )
        this[index] = saved
        return saved
    }

    // Commit exactly what the user reviewed, or ask them to preview again.
    fun restore(plan: RestorePlan): List<FlightLogEntry> = update { current ->
        check(current == plan.original)
        plan.flights
    }

    fun remove(id: String): List<FlightLogEntry> = update { flights ->
        flights.filterNot { it.id == id }
    }

    fun changeDate(id: String, date: LocalDate): List<FlightLogEntry> = update { flights ->
        val flight = flights.firstOrNull { it.id == id } ?: return@update flights
        val edited = flight.copy(date = date)
        if (flights.any { it.id != id && it.isSameFlightAs(edited) }) {
            throw DuplicateFlightException()
        }
        flights.map { if (it.id == id) edited else it }
    }

    private fun update(change: (List<FlightLogEntry>) -> List<FlightLogEntry>): List<FlightLogEntry> =
        synchronized(fileLock) {
            val original = readFile()
            val updated = change(original)
            if (original != updated) {
                writeFile(updated)
                // Scheduling failure cannot undo a committed local write.
                try {
                    onChange()
                } catch (_: IllegalStateException) {
                    // WorkManager unavailable on this device.
                }
            }
            updated
        }

    private fun readFile(): List<FlightLogEntry> {
        val bytes = try {
            file.readFully()
        } catch (error: FileNotFoundException) {
            if (file.baseFile.exists()) throw error
            return emptyList()
        }
        // Earlier versions wrote a compact JSON array. Migrate only after parsing it in full.
        val legacy = bytes.firstOrNull() == '['.code.toByte()
        val data = JSONArray((if (legacy) bytes else cipher.decrypt(bytes)).decodeToString())
        val flights = List(data.length()) { index ->
            val item = data.getJSONObject(index)
            FlightLogJson.decode(item, legacy)
        }
        if (legacy) writeFile(flights)
        return flights
    }

    private fun writeFile(flights: List<FlightLogEntry>) {
        val data = FlightLogJson.encode(flights)
        val encrypted = cipher.encrypt(data.toString().encodeToByteArray())
        val stream = file.startWrite()
        try {
            stream.write(encrypted)
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
    }

    class DuplicateFlightException : Exception()

    private companion object {
        val fileLock = Any()
    }
}
