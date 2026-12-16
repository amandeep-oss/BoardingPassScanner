package ca.amandeep.bcbpscanner.flightlog

import com.ncredinburgh.iata.model.IataCode
import java.time.LocalDate
import java.time.Year
import kotlin.math.abs

data class ScannedFlight(val pass: IataCode, val index: Int, val date: LocalDate?) {
    val segment get() = pass.flightSegments[index]

    companion object {
        fun pages(pass: IataCode, captured: LocalDate? = null) = pass.flightSegments.mapIndexed { index, segment ->
            val date = captured?.let { inferFlightDate(segment.julianDateOfFlight, it, pass.dateOfPassIssuance) }
            ScannedFlight(pass, index, date ?: segment.flightDate)
        }
    }
}

internal fun inferFlightDate(day: Int?, captured: LocalDate, issuance: String?): LocalDate? {
    if (day == null || day !in 1..366) return null

    fun candidate(year: Int, ordinal: Int): LocalDate? =
        if (ordinal in 1..Year.of(year).length()) LocalDate.ofYearDay(year, ordinal) else null

    // The issue code is YDDD. Trust its decade only near capture and its day only
    // when it precedes departure by a plausible check-in interval.
    if (issuance?.length == 4) {
        val digit = issuance.first().digitToIntOrNull()
        val issuedDay = issuance.drop(1).toIntOrNull()
        if (digit != null && issuedDay != null) {
            val issued = (captured.year - 5..captured.year + 4)
                .firstOrNull { it % 10 == digit }?.let { candidate(it, issuedDay) }
            if (issued != null && issued <= captured.plusDays(1)) {
                for (year in issued.year - 1..issued.year + 1) {
                    val date = candidate(year, day) ?: continue
                    if (date in issued.minusDays(1)..issued.plusDays(7)) return date
                }
            }
        }
    }
    return (captured.year - 8..captured.year + 8)
        .mapNotNull { candidate(it, day) }
        .minByOrNull { abs(it.toEpochDay() - captured.toEpochDay()) }
}
