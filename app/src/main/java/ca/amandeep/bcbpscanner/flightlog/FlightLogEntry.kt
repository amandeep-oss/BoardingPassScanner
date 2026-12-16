package ca.amandeep.bcbpscanner.flightlog

import com.ncredinburgh.iata.model.FlightSegment
import java.time.LocalDate
import java.util.Calendar
import java.util.Locale
import java.util.UUID

internal val FlightSegment.marketingCarrier: String?
    get() = marketingCarrierDesignator?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }

internal val FlightSegment.flightDate: LocalDate?
    get() {
        if (julianDateOfFlight !in 1..366) return null
        val date = dateOfFlight ?: return null
        return LocalDate.of(date[Calendar.YEAR], date[Calendar.MONTH] + 1, date[Calendar.DAY_OF_MONTH])
    }

data class FlightLogEntry(
    val id: String,
    val from: String,
    val to: String,
    val carrier: String,
    val flightNumber: String,
    val date: LocalDate,
    val seat: String?,
    val scannedDate: LocalDate = date,
    val marketingCarrier: String? = null,
    val passenger: String? = null,
    val bookingReference: String? = null,
    val securityIndicator: String? = null,
) {
    fun dateInYear(year: Int): LocalDate = LocalDate.ofYearDay(year, scannedDate.dayOfYear)

    val logoCarrier: String
        get() = marketingCarrier ?: carrier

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
            flightNumber == other.flightNumber &&
            (passenger == null || other.passenger == null || passenger.equals(other.passenger, ignoreCase = true)) &&
            (bookingReference == null || other.bookingReference == null || bookingReference == other.bookingReference)

    companion object {
        fun from(segment: FlightSegment, passenger: String): FlightLogEntry? {
            val from = segment.fromCity?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return null
            val to = segment.toCity?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return null
            val date = segment.flightDate ?: return null
            val carrier = segment.operatingCarrierDesignator.orEmpty().trim().uppercase(Locale.US)
            return FlightLogEntry(
                id = UUID.randomUUID().toString(),
                from = from,
                to = to,
                carrier = carrier,
                flightNumber = segment.flightNumber.trim().trimStart('0'),
                date = date,
                marketingCarrier = segment.marketingCarrier,
                passenger = passenger.trim().ifEmpty { null },
                bookingReference = segment.pNR?.uppercase(Locale.ROOT)?.ifBlank { null },
                securityIndicator = segment.selecteeIndicator?.trim()?.takeIf { it == "1" || it == "3" },
                seat = segment.seatNumber?.trim()?.trimStart('0')?.takeIf { it.isNotEmpty() },
            )
        }
    }
}
