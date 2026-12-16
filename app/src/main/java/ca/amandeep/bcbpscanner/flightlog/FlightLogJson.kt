package ca.amandeep.bcbpscanner.flightlog

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

internal object FlightLogJson {
    fun decode(item: JSONObject, legacy: Boolean = false): FlightLogEntry {
        val date = LocalDate.parse(item.getString("date"))
        return FlightLogEntry(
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

    fun encode(flights: List<FlightLogEntry>): JSONArray {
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
        return data
    }
}
