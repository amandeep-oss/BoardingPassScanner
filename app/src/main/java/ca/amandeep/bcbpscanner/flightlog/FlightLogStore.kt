package ca.amandeep.bcbpscanner.flightlog

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.time.LocalDate

internal class FlightLogStore(path: File, private val cipher: FlightLogCipher = FlightLogCipher()) {
    constructor(context: Context) : this(File(context.noBackupFilesDir, "flight-log.json"))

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
            if (original != updated) writeFile(updated)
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
            val date = LocalDate.parse(item.getString("date"))
            FlightLogEntry(
                id = item.getString("id"),
                from = item.getString("from"),
                to = item.getString("to"),
                carrier = item.getString("carrier"),
                marketingCarrier = item.optString("marketingCarrier").takeIf { it.isNotBlank() },
                barcode = if (item.has("barcode")) {
                    require(!legacy)
                    SavedBarcode(item.getString("barcode"), item.getInt("segmentIndex"))
                } else {
                    null
                },
                fallback = FlightDetails(
                    passenger = item.optString("passenger").ifBlank { null },
                    bookingReference = item.optString("bookingReference").ifBlank { null },
                    securityIndicator = item.optString("securityIndicator").ifBlank { null },
                    seat = item.optString("seat").ifBlank { null },
                ),
                flightNumber = item.getString("flightNumber"),
                date = date,
                scannedDate = LocalDate.parse(item.optString("scannedDate", date.toString())),
            )
        }
        if (legacy) writeFile(flights)
        return flights
    }

    private fun writeFile(flights: List<FlightLogEntry>) {
        val data = JSONArray()
        for (flight in flights) {
            data.put(
                JSONObject()
                    .put("id", flight.id)
                    .put("from", flight.from)
                    .put("to", flight.to)
                    .put("carrier", flight.carrier)
                    .put("marketingCarrier", flight.marketingCarrier)
                    .put("barcode", flight.barcode?.text)
                    .put("segmentIndex", flight.barcode?.segmentIndex)
                    .put("passenger", flight.fallback.passenger)
                    .put("bookingReference", flight.fallback.bookingReference)
                    .put("securityIndicator", flight.fallback.securityIndicator)
                    .put("flightNumber", flight.flightNumber)
                    .put("date", flight.date.toString())
                    .put("scannedDate", flight.scannedDate.toString())
                    .put("seat", flight.fallback.seat),
            )
        }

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
