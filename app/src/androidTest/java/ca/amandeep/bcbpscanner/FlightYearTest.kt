package ca.amandeep.bcbpscanner

import ca.amandeep.bcbpscanner.flightlog.FlightLogEntry
import com.ncredinburgh.iata.UTCCalendarFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Calendar

class FlightYearTest {
    private val flight = FlightLogEntry(
        id = "test",
        from = "JFK",
        to = "LHR",
        carrier = "BA",
        flightNumber = "100",
        date = LocalDate.of(2025, 4, 10),
        seat = null,
    )

    @Test
    fun usesOriginalDayEvenAfterManualCorrection() {
        val corrected = flight.copy(date = LocalDate.of(2023, 7, 1))
        assertEquals(LocalDate.of(2024, 4, 9), corrected.dateInYear(2024))
        assertEquals(flight.date, corrected.dateInYear(2025))
    }

    @Test
    fun daySixtyMovesBetweenFebruaryAndMarch() {
        val march = flight.copy(scannedDate = LocalDate.of(2025, 3, 1))
        assertEquals(LocalDate.of(2024, 2, 29), march.dateInYear(2024))
        assertEquals(LocalDate.of(2023, 3, 1), march.dateInYear(2023))
    }

    @Test
    fun lastLeapDayOfYearNeverRollsIntoJanuary() {
        val date = UTCCalendarFactory.getInstanceForDayOfYear(366)
        assertEquals(366, date[Calendar.DAY_OF_YEAR])
        assertEquals(Calendar.DECEMBER, date[Calendar.MONTH])
        assertEquals(31, date[Calendar.DAY_OF_MONTH])
    }
}
