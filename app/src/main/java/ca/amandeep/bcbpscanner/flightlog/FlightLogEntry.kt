package ca.amandeep.bcbpscanner.flightlog

import com.ncredinburgh.iata.model.FlightSegment
import java.time.LocalDate
import java.util.Calendar
import java.util.Locale
import java.util.UUID

data class FlightLogEntry(
    val id: String,
    val from: String,
    val to: String,
    val carrier: String,
    val flightNumber: String,
    val date: LocalDate,
    val seat: String?,
    val scannedDate: LocalDate = date,
) {
    val flightLabel: String
        get() = listOf(carrier, flightNumber).filter(String::isNotBlank).joinToString(" ")

    fun isSameFlightAs(other: FlightLogEntry): Boolean =
        date == other.date && hasSameFlightDetails(other)

    fun matchesScannedFlight(scan: FlightLogEntry): Boolean =
        (date == scan.date || scannedDate == scan.date) && hasSameFlightDetails(scan)

    private fun hasSameFlightDetails(other: FlightLogEntry): Boolean =
        from == other.from &&
            to == other.to &&
            carrier == other.carrier &&
            flightNumber == other.flightNumber

    companion object {
        fun from(segment: FlightSegment): FlightLogEntry? {
            val from = segment.fromCity?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return null
            val to = segment.toCity?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return null
            val date = segment.dateOfFlight ?: return null
            val carrier = segment.operatingCarrierDesignator.orEmpty().trim().uppercase(Locale.US)
            return FlightLogEntry(
                id = UUID.randomUUID().toString(),
                from = from,
                to = to,
                carrier = carrier,
                flightNumber = segment.flightNumber.trim().trimStart('0'),
                date = LocalDate.of(date[Calendar.YEAR], date[Calendar.MONTH] + 1, date[Calendar.DAY_OF_MONTH]),
                seat = segment.seatNumber?.trim()?.trimStart('0')?.takeIf { it.isNotEmpty() },
            )
        }
    }
}
