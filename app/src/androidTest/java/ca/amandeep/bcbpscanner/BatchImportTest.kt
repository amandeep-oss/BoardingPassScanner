package ca.amandeep.bcbpscanner

import ca.amandeep.bcbpscanner.flightlog.ScannedFlight
import ca.amandeep.bcbpscanner.flightlog.inferFlightDate
import com.ncredinburgh.iata.Parser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class BatchImportTest {
    private val first = "M1BATCH/AVERY         EZZA111 LAXJFKAA 00451001Y010A0042 100"

    @Test
    fun screenshotNamesAndCalendarBoundaries() {
        val december = LocalDate.of(2022, 12, 31)
        assertEquals(december, screenshotDate("Screenshot_20221231-235959.png"))
        assertEquals(december, screenshotDate("Screenshot 2022-12-31 at 10.00.png"))
        assertNull(screenshotDate("Screenshot_20230229.png"))
        assertNull(screenshotDate("221.png"))
        assertEquals(LocalDate.of(2023, 1, 1), inferFlightDate(1, december, null))
        assertEquals(december, inferFlightDate(365, december.plusDays(1), null))
        assertEquals(LocalDate.of(2024, 12, 31), inferFlightDate(366, LocalDate.of(2025, 1, 1), null))
        assertNull(inferFlightDate(0, december, null))
        assertNull(inferFlightDate(367, december, null))
    }

    @Test
    fun checksIssuanceAgainstTheFlightDay() {
        val downloaded = LocalDate.of(2026, 12, 16)
        val issued = Parser().parse(first.dropLast(2) + "0B>6071WW2365")
        assertEquals("2365", issued.dateOfPassIssuance)
        assertEquals(LocalDate.of(2023, 1, 1), ScannedFlight.pages(issued, downloaded).single().date)
        assertEquals(LocalDate.of(2027, 1, 1), inferFlightDate(1, downloaded, "2140"))
        assertEquals(LocalDate.of(2027, 1, 1), inferFlightDate(1, downloaded, "0000"))
    }
}
