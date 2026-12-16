package ca.amandeep.bcbpscanner.flightlog

import android.util.JsonReader
import android.util.JsonToken
import com.ncredinburgh.iata.Parser
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream

// The portable envelope is independent of the device's Keystore and application ID.
internal object FlightLogBackup {
    private const val FORMAT = "BoardingPassScanner"
    private const val VERSION = 1
    private const val MAX_BYTES = 8 * 1024 * 1024
    private const val MAX_FLIGHTS = 10000
    private val airport = Regex("[A-Z0-9]{3}")
    private val carrier = Regex("[A-Z0-9]{0,3}")
    private val fields = setOf(
        "id",
        "from",
        "to",
        "carrier",
        "marketingCarrier",
        "barcode",
        "segmentIndex",
        "passenger",
        "bookingReference",
        "securityIndicator",
        "flightNumber",
        "date",
        "scannedDate",
        "seat",
    )

    fun encode(flights: List<FlightLogEntry>): ByteArray {
        require(flights.size in 1..MAX_FLIGHTS)
        val bytes = JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("flights", FlightLogJson.encode(flights))
            .toString().encodeToByteArray()
        require(bytes.size <= MAX_BYTES)
        return bytes
    }

    fun decode(input: InputStream): List<FlightLogEntry> {
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            require(bytes.size() + count <= MAX_BYTES)
            bytes.write(buffer, 0, count)
        }
        val text = bytes.toByteArray().decodeToString(throwOnInvalidSequence = true)
        return JsonReader(text.reader()).use { reader ->
            val result = mutableListOf<FlightLogEntry>()
            val seen = mutableSetOf<String>()
            reader.beginObject()
            while (reader.hasNext()) {
                val name = reader.nextName()
                require(seen.add(name))
                when (name) {
                    "format" -> require(reader.nextString() == FORMAT)
                    "version" -> require(reader.peek() == JsonToken.NUMBER && reader.nextInt() == VERSION)
                    "flights" -> {
                        reader.beginArray()
                        while (reader.hasNext()) {
                            require(result.size < MAX_FLIGHTS)
                            result.add(readFlight(reader))
                        }
                        reader.endArray()
                    }
                    else -> error("Unknown backup field")
                }
            }
            reader.endObject()
            require(reader.peek() == JsonToken.END_DOCUMENT && seen.size == 3 && result.isNotEmpty())
            result
        }
    }

    private fun readFlight(reader: JsonReader): FlightLogEntry {
        val item = JSONObject()
        reader.beginObject()
        while (reader.hasNext()) {
            val key = reader.nextName()
            require(key in fields && !item.has(key))
            if (key == "segmentIndex") {
                require(reader.peek() == JsonToken.NUMBER)
                item.put(key, reader.nextInt())
            } else {
                require(reader.peek() == JsonToken.STRING)
                val value = reader.nextString()
                require(value.length <= if (key == "barcode") 16384 else 256)
                item.put(key, value)
            }
        }
        reader.endObject()
        require(item.has("scannedDate") && item.has("segmentIndex") == item.has("barcode"))
        val entry = FlightLogJson.decode(item)
        require(entry.id.isNotBlank() && airport.matches(entry.from) && airport.matches(entry.to))
        require(carrier.matches(entry.carrier) && carrier.matches(entry.marketingCarrier.orEmpty()))
        require(entry.date.year in 1900..9999 && entry.scannedDate.year in 1900..9999)
        entry.barcode?.let { barcode ->
            val pass = Parser().parse(barcode.text)
            val segment = pass.flightSegments[barcode.segmentIndex]
            require(segment.julianDateOfFlight == entry.scannedDate.dayOfYear)
            val scanned = requireNotNull(FlightLogEntry.from(ScannedFlight(pass, barcode.segmentIndex, entry.scannedDate)))
            require(scanned.isSameFlightAs(entry.copy(date = entry.scannedDate)))
        }
        return entry
    }
}
