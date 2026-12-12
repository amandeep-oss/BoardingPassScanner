package ca.amandeep.bcbpscanner.flightlog

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.time.LocalDate

internal class FlightLogStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "flight-log.json"))

    fun read(): List<FlightLogEntry> = synchronized(fileLock) { readFile() }

    fun save(entries: List<FlightLogEntry>): List<FlightLogEntry> = update { flights ->
        flights.toMutableList().apply {
            for (entry in entries) {
                val index = indexOfFirst { it.matchesScannedFlight(entry) }
                if (index < 0) {
                    add(entry)
                } else if (entry.marketingCarrier != null) {
                    this[index] = this[index].copy(marketingCarrier = entry.marketingCarrier)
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
