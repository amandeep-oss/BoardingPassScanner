package ca.amandeep.bcbpscanner.flightlog

import com.ncredinburgh.iata.Parser
import com.ncredinburgh.iata.model.FlightSegment
import com.ncredinburgh.iata.model.IataCode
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

data class SavedBarcode(val text: String, val segmentIndex: Int) {
    override fun toString() = "SavedBarcode(segmentIndex=$segmentIndex)"

    // A future parser may reject an old payload. Keep its summary usable either way.
    val details: FlightDetails? by lazy {
        try {
            val pass = Parser().parse(text)
            val segment = pass.flightSegments[segmentIndex]
            FlightDetails(
                passenger = pass.passengerName.ifBlank { null },
                bookingReference = segment.pNR?.trim()?.uppercase(Locale.ROOT)?.ifBlank { null },
                securityIndicator = segment.selecteeIndicator?.trim()?.takeIf { it == "1" || it == "3" },
                seat = segment.seatNumber?.trim()?.trimStart('0')?.ifBlank { null },
            )
        } catch (_: Exception) {
            null
        }
    }
}

data class FlightDetails(
    val passenger: String? = null,
    val bookingReference: String? = null,
    val securityIndicator: String? = null,
    val seat: String? = null,
) {
    override fun toString() = "FlightDetails(redacted)"
}

data class FlightLogEntry(
    val id: String,
    val from: String,
    val to: String,
    val carrier: String,
    val flightNumber: String,
    val date: LocalDate,
    val scannedDate: LocalDate = date,
    val marketingCarrier: String? = null,
    val barcode: SavedBarcode? = null,
    val fallback: FlightDetails = FlightDetails(),
) {
    val passenger get() = barcode?.details?.passenger ?: fallback.passenger
    val bookingReference get() = barcode?.details?.bookingReference ?: fallback.bookingReference
    val securityIndicator get() = barcode?.details?.securityIndicator ?: fallback.securityIndicator
    val seat get() = barcode?.details?.seat ?: fallback.seat

    fun dateInYear(year: Int): LocalDate = LocalDate.ofYearDay(year, scannedDate.dayOfYear)

    val logoCarrier: String
        get() = marketingCarrier ?: carrier

    val flightLabel: String
        get() = listOf(carrier, flightNumber).filter(String::isNotBlank).joinToString(" ")

    fun isSameFlightAs(other: FlightLogEntry): Boolean =
        date == other.date && hasSameFlightDetails(other)

    fun matchesScannedFlight(scan: FlightLogEntry): Boolean {
        // A corrected flight can be reimported through a different photo provider.
        val correctedPass = date != scannedDate && barcode != null && barcode == scan.barcode
        return (date == scan.date || scannedDate == scan.date || correctedPass) && hasSameFlightDetails(scan)
    }

    internal fun hasSameFlightDetails(other: FlightLogEntry): Boolean =
        from == other.from &&
            to == other.to &&
            carrier == other.carrier &&
            flightNumber == other.flightNumber &&
            (passenger == null || other.passenger == null || passenger.equals(other.passenger, ignoreCase = true)) &&
            (bookingReference == null || other.bookingReference == null || bookingReference == other.bookingReference)

    companion object {
        fun from(pass: IataCode) = ScannedFlight.pages(pass).mapNotNull { from(it) }

        internal fun from(page: ScannedFlight): FlightLogEntry? {
            val segment = page.segment
            val from = segment.fromCity?.trim()?.uppercase(Locale.US).orEmpty()
            val to = segment.toCity?.trim()?.uppercase(Locale.US).orEmpty()
            if (from.isEmpty() || to.isEmpty()) return null
            return FlightLogEntry(
                id = UUID.randomUUID().toString(),
                from = from,
                to = to,
                carrier = segment.operatingCarrierDesignator.orEmpty().trim().uppercase(Locale.US),
                flightNumber = segment.flightNumber.trim().trimStart('0'),
                date = page.date ?: return null,
                marketingCarrier = segment.marketingCarrier,
                barcode = SavedBarcode(requireNotNull(page.pass.barcodeText), page.index),
            )
        }
    }
}
