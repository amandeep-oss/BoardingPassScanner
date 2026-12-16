package ca.amandeep.bcbpscanner

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import ca.amandeep.bcbpscanner.flightlog.FlightLogStore
import ca.amandeep.bcbpscanner.flightlog.ScannedFlight
import ca.amandeep.bcbpscanner.flightlog.inferFlightDate
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.ncredinburgh.iata.Parser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

class BatchImportTest {
    @get:Rule val folder = TemporaryFolder()
    private val first = "M1BATCH/AVERY         EZZA111 LAXJFKAA 00451001Y010A0042 100"
    private val multi = "M2BATCH/BLAIR         EZZB222 SFOCDGAF 00083060Y018A0042 100ZZB222 CDGLHRAF 01006061Y004C0001 100"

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

    @Test
    fun duplicatesAndCorrectionsSurviveMixedBatchAndRestart() {
        val file = folder.newFile().apply { writeText("[]") }
        val store = FlightLogStore(file)
        val one = ScannedFlight.pages(Parser().parse(first), LocalDate.of(2022, 12, 31))
        val two = ScannedFlight.pages(Parser().parse(multi), LocalDate.of(2024, 2, 29))
        val undated = ScannedFlight.pages(Parser().parse(first.replace("001Y", "000Y")), LocalDate.now())
        val result = store.importPages(one + two + one + undated)
        assertEquals(3, result.added)
        assertEquals(4, result.matched)
        assertEquals(4, result.pages.size)
        assertNull(result.pages.last().date)
        assertEquals(listOf("2023-01-01", "2024-02-29", "2024-03-01"), result.flights.map { it.date.toString() })
        assertEquals(listOf("BATCH/AVERY", "BATCH/BLAIR", "BATCH/BLAIR"), result.flights.map { it.passenger })
        val corrected = LocalDate.of(2020, 1, 1)
        store.changeDate(result.flights.first().id, corrected)
        val repeat = FlightLogStore(file).importPages(one + two + one.single().copy(date = LocalDate.of(2027, 1, 1)))
        assertEquals(0, repeat.added)
        assertEquals(3, repeat.pages.size)
        assertEquals(corrected, repeat.pages.first().date)
        assertEquals(corrected, FlightLogStore(file).read().first().date)
    }

    @Test
    fun latestSeatIsShownAndSavedInOriginalOrder() {
        val file = folder.newFile().apply { writeText("[]") }
        val pages = listOf(first, multi, first.replace("010A", "012C")).flatMap {
            ScannedFlight.pages(Parser().parse(it), LocalDate.of(2024, 1, 1))
        }
        val result = FlightLogStore(file).importPages(pages)
        assertEquals(3, result.pages.size)
        assertEquals("012C", result.pages.first().segment.seatNumber)
        assertEquals("12C", FlightLogStore(file).read().first().seat)
    }

    @Test
    fun mixedImagesAndCroppedOriginalDate() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bitmap = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888)

        fun image(): Uri {
            val file = folder.newFile()
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return Uri.fromFile(file)
        }
        val blank = image()
        val matrix = MultiFormatWriter().encode(first, BarcodeFormat.QR_CODE, 320, 320)
        for (y in 0 until 320) {
            for (x in 0 until 320) bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
        }
        val pass = image()
        val invalid = Uri.fromFile(folder.newFile())
        val progress = mutableListOf<Int>()
        val batch = decodeImages(context, listOf(blank, invalid, pass), false, null) { progress.add(it) } as ImageImport.Decoded
        assertEquals(listOf(1, 2, 3), progress)
        assertEquals(2, batch.unreadable)
        assertEquals(1, batch.pages.size)
        val crop = decodeImages(context, listOf(blank), false, null) {} as ImageImport.NeedsCrop
        assertEquals(blank, crop.uri)
        assertEquals(ImageImport.NoBarcode, decodeImages(context, listOf(blank), true, null) {})
        assertEquals(ImageImport.InvalidImage, decodeImages(context, listOf(invalid), false, null) {})
        val cropped = decodeImages(context, listOf(pass), true, LocalDate.of(2022, 12, 31)) {} as ImageImport.Decoded
        assertEquals(LocalDate.of(2023, 1, 1), cropped.pages.single().date)
    }
}
