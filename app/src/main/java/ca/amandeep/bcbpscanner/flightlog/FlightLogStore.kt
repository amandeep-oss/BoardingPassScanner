package ca.amandeep.bcbpscanner.flightlog

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.time.LocalDate

internal class FlightLogStore(path: File) {
    constructor(context: Context) : this(File(context.noBackupFilesDir, "flight-log.json"))

    private val file = AtomicFile(path)

    fun read(): List<FlightLogEntry> = synchronized(fileLock) { readFile() }

    fun save(entries: List<FlightLogEntry>): List<FlightLogEntry> = update { flights ->
        flights.toMutableList().apply {
            for (entry in entries) {
                val index = indexOfFirst { it.matchesScannedFlight(entry) }
                if (index < 0) {
                    add(entry)
                } else {
                    // Rescans can enrich an older entry without undoing a year correction.
                    val old = this[index]
                    this[index] = old.copy(
                        marketingCarrier = entry.marketingCarrier ?: old.marketingCarrier,
                        passenger = entry.passenger ?: old.passenger,
                        bookingReference = entry.bookingReference ?: old.bookingReference,
                        securityIndicator = entry.securityIndicator,
                        seat = entry.seat ?: old.seat,
                    )
                }
            }
        }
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
        val data = try {
            JSONArray(file.readFully().decodeToString())
        } catch (error: FileNotFoundException) {
            if (file.baseFile.exists()) throw error
            return emptyList()
        }
        return List(data.length()) { index ->
            val item = data.getJSONObject(index)
            val date = LocalDate.parse(item.getString("date"))
            FlightLogEntry(
                id = item.getString("id"),
                from = item.getString("from"),
                to = item.getString("to"),
                carrier = item.getString("carrier"),
                marketingCarrier = item.optString("marketingCarrier").takeIf { it.isNotBlank() },
                passenger = item.optString("passenger").takeIf { it.isNotBlank() },
                bookingReference = item.optString("bookingReference").takeIf { it.isNotBlank() },
                securityIndicator = item.optString("securityIndicator").takeIf { it.isNotBlank() },
                flightNumber = item.getString("flightNumber"),
                date = date,
                seat = item.optString("seat").takeIf { it.isNotEmpty() },
                scannedDate = LocalDate.parse(item.optString("scannedDate", date.toString())),
            )
        }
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
                    .put("passenger", flight.passenger)
                    .put("bookingReference", flight.bookingReference)
                    .put("securityIndicator", flight.securityIndicator)
                    .put("flightNumber", flight.flightNumber)
                    .put("date", flight.date.toString())
                    .put("scannedDate", flight.scannedDate.toString())
                    .put("seat", flight.seat.orEmpty()),
            )
        }

        val stream = file.startWrite()
        try {
            stream.write(data.toString().encodeToByteArray())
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
