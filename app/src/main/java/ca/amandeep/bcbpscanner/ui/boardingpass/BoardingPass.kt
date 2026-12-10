package ca.amandeep.bcbpscanner.ui.boardingpass

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import ca.amandeep.bcbpscanner.R
import ca.amandeep.bcbpscanner.ui.theme.BCBPScannerTheme
import com.ncredinburgh.iata.model.FlightSegment
import com.ncredinburgh.iata.model.IataCode
import com.ncredinburgh.iata.specs.Element
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
private fun SecurityIndicator(status: String?) {
    when (status?.trim()) {
        "1" -> Text(
            text = "SSSS",
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
        )

        "3" -> Icon(
            modifier = Modifier.size(width = 70.dp, height = 20.dp),
            painter = painterResource(id = R.drawable.pre),
            tint = Color.Unspecified,
            contentDescription = stringResource(R.string.tsa_precheck),
        )
    }
}

@Composable
private fun RowScope.TicketColumn(
    @StringRes label: Int,
    data: String?,
) {
    if (!data.isNullOrBlank()) {
        TicketField(label, data, Modifier.weight(1f))
    }
}

@Composable
private fun TicketPerforation() {
    val sheetColor = colorResource(R.color.boarding_pass_sheet)
    val perforationColor = colorResource(R.color.boarding_pass_perforation)

    Canvas(Modifier.fillMaxWidth().height(18.dp)) {
        val notchRadius = size.height / 2
        drawLine(
            color = perforationColor,
            start = Offset(notchRadius, center.y),
            end = Offset(size.width - notchRadius, center.y),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())),
        )
        drawCircle(sheetColor, notchRadius, Offset(0f, center.y))
        drawCircle(sheetColor, notchRadius, Offset(size.width, center.y))
    }
}

@Composable
fun BoardingPass(
    iataCode: IataCode,
    modifier: Modifier = Modifier,
) {
    val passenger = iataCode.passengerName.trim()
    val flight = iataCode.firstFlightSegment
    val operatingCarrier = flight.operatingCarrierDesignator?.trim()?.uppercase(Locale.US)
    val airline = (
        flight.marketingCarrierDesignator
            .let { if (it.isNullOrBlank()) null else it }
            ?: operatingCarrier
    )?.trim()?.uppercase(Locale.US)
    val selectee = flight.selecteeIndicator
    val seat = flight.seatNumber?.trimStart('0')?.trim()
    val seq = flight.checkInSequenceNumber.trimStart('0').trim()
    val flightNum = flight.flightNumber.trimStart('0').trim().takeIf { it.isNotEmpty() }?.let { number ->
        listOfNotNull(operatingCarrier?.takeIf { it.isNotEmpty() }, number).joinToString(" ")
    }
    val date = SimpleDateFormat("MMM d, yyyy", Locale.US)
        .format(flight.dateOfFlight?.time ?: return)
    val fromCity = flight.fromCity?.trim()?.uppercase(Locale.US) ?: return
    val toCity = flight.toCity?.trim()?.uppercase(Locale.US) ?: return
    val frequentFlyer = listOfNotNull(
        flight.frequentFlyerDesignator?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() },
        flight.frequentFlyerNumber?.trim()?.takeIf { it.isNotEmpty() },
    ).joinToString(" ")
    val locator = flight.pNR?.trim()?.uppercase(Locale.US)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp)
            .padding(top = 10.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = colorResource(R.color.boarding_pass_brand_strip),
        ) {
            Airline(airline, Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = colorResource(R.color.boarding_pass_ticket),
            contentColor = colorResource(R.color.boarding_pass_ink),
        ) {
            Column {
                Route(fromCity, toCity, Modifier.padding(horizontal = 20.dp, vertical = 14.dp))
                TicketPerforation()
                Column(
                    modifier = Modifier.padding(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (passenger.isNotBlank()) {
                            TicketField(R.string.boarding_pass_passenger, passenger)
                        }
                        SecurityIndicator(selectee)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TicketColumn(R.string.boarding_pass_flight, flightNum)
                        TicketColumn(R.string.boarding_pass_seat, seat)
                        TicketColumn(R.string.boarding_pass_sequence, seq)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TicketColumn(R.string.boarding_pass_date, date)
                        TicketColumn(R.string.boarding_pass_locator, locator)
                    }
                    if (frequentFlyer.isNotBlank()) {
                        TicketField(R.string.boarding_pass_frequent_flyer, frequentFlyer)
                    }
                }
            }
        }
    }
}

@Composable
private fun TicketField(
    @StringRes label: Int,
    data: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            color = colorResource(R.color.boarding_pass_secondary),
        )
        Text(
            text = data,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
    }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun Sample(
    @PreviewParameter(IataCodePreviewProvider::class) iataCode: IataCode,
) {
    BCBPScannerTheme {
        Surface(color = colorResource(R.color.boarding_pass_sheet)) {
            BoardingPass(iataCode)
        }
    }
}

private class IataCodePreviewProvider : PreviewParameterProvider<IataCode> {
    override val values = sequenceOf(
        IataCode.Builder()
            .element(Element.PASSENGER_NAME, "WILLIAM H GATES")
            .flightSegment(
                FlightSegment.Builder()
                    .element(Element.FROM_CITY_AIRPORT_CODE, "JFK")
                    .element(Element.TO_CITY_AIRPORT_CODE, "DFW")
                    .element(Element.FLIGHT_NUMBER, "01608")
                    .element(Element.SEAT_NUMBER, "001A")
                    .element(Element.MARKETING_CARRIER_DESIGNATOR, "DL")
                    .element(Element.SELECTEE_INDICATOR, "3")
                    .element(Element.DATE_OF_FLIGHT, "311")
                    .element(Element.FREQUENT_FLYER_AIRLINE_DESIGNATOR, "AA")
                    .element(Element.FREQUENT_FLYER_NUMBER, "VBIPY782H")
                    .element(Element.CHECK_IN_SEQUENCE_NUMBER, "006")
                    .build(),
            ),
        IataCode.Builder()
            .element(Element.PASSENGER_NAME, "HILARY A PORTER")
            .flightSegment(
                FlightSegment.Builder()
                    .element(Element.FROM_CITY_AIRPORT_CODE, "YYZ")
                    .element(Element.TO_CITY_AIRPORT_CODE, "SFo")
                    .element(Element.FLIGHT_NUMBER, "08")
                    .element(Element.SEAT_NUMBER, "016F")
                    .element(Element.MARKETING_CARRIER_DESIGNATOR, "AC")
                    .element(Element.SELECTEE_INDICATOR, "1")
                    .element(Element.DATE_OF_FLIGHT, "125")
                    .element(Element.CHECK_IN_SEQUENCE_NUMBER, "073")
                    .build(),
            ),
        IataCode.Builder()
            .element(Element.PASSENGER_NAME, "HILARY A PORTER")
            .flightSegment(
                FlightSegment.Builder()
                    .element(Element.FROM_CITY_AIRPORT_CODE, "DEL")
                    .element(Element.TO_CITY_AIRPORT_CODE, "MUC")
                    .element(Element.FLIGHT_NUMBER, "086")
                    .element(Element.SEAT_NUMBER, "016F")
                    .element(Element.MARKETING_CARRIER_DESIGNATOR, "BA")
                    .element(Element.SELECTEE_INDICATOR, "")
                    .element(Element.DATE_OF_FLIGHT, "125")
                    .element(Element.CHECK_IN_SEQUENCE_NUMBER, "633")
                    .build(),
            ),
    ).map { it.build() }
}
