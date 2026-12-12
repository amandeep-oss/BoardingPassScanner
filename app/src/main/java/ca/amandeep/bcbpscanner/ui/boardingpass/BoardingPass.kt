package ca.amandeep.bcbpscanner.ui.boardingpass

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ca.amandeep.bcbpscanner.R
import ca.amandeep.bcbpscanner.ui.theme.BCBPScannerTheme
import com.ncredinburgh.iata.model.FlightSegment
import com.ncredinburgh.iata.model.IataCode
import com.ncredinburgh.iata.specs.Element
import java.text.SimpleDateFormat
import java.util.Locale

private enum class PassField(
    @get:StringRes val label: Int,
    @get:StringRes val explanation: Int,
) {
    Flight(R.string.boarding_pass_flight, R.string.boarding_pass_explain_flight),
    Seat(R.string.boarding_pass_seat, R.string.boarding_pass_explain_seat),
    Sequence(R.string.boarding_pass_sequence, R.string.boarding_pass_explain_sequence),
    Date(R.string.boarding_pass_date, R.string.boarding_pass_explain_date),
    Locator(R.string.boarding_pass_locator, R.string.boarding_pass_explain_locator),
    FrequentFlyer(R.string.boarding_pass_frequent_flyer, R.string.boarding_pass_explain_frequent_flyer),
    PreCheck(R.string.tsa_precheck, R.string.boarding_pass_explain_precheck),
    Ssss(R.string.boarding_pass_ssss, R.string.boarding_pass_explain_ssss),
}

private val fieldHorizontalPadding = 8.dp

@Composable
private fun SecurityIndicator(field: PassField, onExplain: (PassField) -> Unit) {
    val label = stringResource(field.label)
    Row(
        modifier = Modifier.explainableField(label) { onExplain(field) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (field == PassField.PreCheck) {
            Icon(
                modifier = Modifier.size(width = 70.dp, height = 20.dp),
                painter = painterResource(R.drawable.pre),
                tint = Color.Unspecified,
                contentDescription = label,
            )
        } else {
            Text(label, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
        }
    }
}

@Composable
private fun TicketFieldRows(
    vararg fields: Pair<PassField, String?>,
    onExplain: (PassField) -> Unit,
) {
    val visibleFields = fields.mapNotNull { (field, data) ->
        data?.takeUnless { it.isBlank() }?.let { field to it }
    }
    if (visibleFields.isEmpty()) return

    val typography = MaterialTheme.typography
    val valueStyle = typography.titleMedium.copy(fontWeight = FontWeight.Bold)
    val textMeasurer = rememberTextMeasurer()
    val widestText = visibleFields.maxOf { (field, data) ->
        maxOf(
            textMeasurer.measure(stringResource(field.label), style = typography.labelMedium, maxLines = 1).size.width,
            textMeasurer.measure(data, style = valueStyle, maxLines = 1).size.width,
        )
    }
    val spacing = 4.dp
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val spacingPx = with(density) { spacing.roundToPx() }
        val cellWidth = widestText + with(density) { fieldHorizontalPadding.roundToPx() } * 2
        val columns = ((constraints.maxWidth + spacingPx) / (cellWidth + spacingPx))
            .coerceIn(1, visibleFields.size)
        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            for (row in visibleFields.chunked(columns)) {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    for ((field, data) in row) {
                        ExplainedTicketField(field, data, onExplain, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun Modifier.explainableField(label: String, onClick: () -> Unit): Modifier = this
    .clip(RoundedCornerShape(8.dp))
    .clickable(
        interactionSource = null,
        indication = ripple(color = colorResource(R.color.boarding_pass_ink)),
        role = Role.Button,
        onClickLabel = stringResource(R.string.boarding_pass_explain_field, label),
        onClick = onClick,
    )
    .widthIn(min = 48.dp)
    .heightIn(min = 48.dp)
    .padding(horizontal = fieldHorizontalPadding, vertical = 4.dp)

@Composable
private fun ExplainedTicketField(
    field: PassField,
    data: String,
    onExplain: (PassField) -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(field.label)
    TicketField(field.label, data, modifier.explainableField(label) { onExplain(field) })
}

@Composable
private fun FieldExplanation(field: PassField, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Info, contentDescription = null)
                Text(stringResource(field.label))
            }
        },
        text = { Text(stringResource(field.explanation)) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.boarding_pass_explanation_done)) }
        },
        containerColor = colorResource(R.color.boarding_pass_sheet),
        titleContentColor = colorResource(R.color.boarding_pass_ink),
        textContentColor = colorResource(R.color.boarding_pass_secondary),
    )
}

@Composable
internal fun TicketPerforation(height: Dp = 18.dp) {
    val sheetColor = colorResource(R.color.boarding_pass_sheet)
    val perforationColor = colorResource(R.color.boarding_pass_perforation)

    Canvas(Modifier.fillMaxWidth().height(height)) {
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
    var explanation by remember(iataCode) { mutableStateOf<PassField?>(null) }
    val explain: (PassField) -> Unit = { explanation = it }
    val passenger = iataCode.passengerName.trim()
    val flight = iataCode.firstFlightSegment
    val operatingCarrier = flight.operatingCarrierDesignator?.trim()?.uppercase(Locale.US)
    val airline = (
        flight.marketingCarrierDesignator
            .let { if (it.isNullOrBlank()) null else it }
            ?: operatingCarrier
    )?.trim()?.uppercase(Locale.US)
    val securityField = when (flight.selecteeIndicator?.trim()) {
        "1" -> PassField.Ssss
        "3" -> PassField.PreCheck
        else -> null
    }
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
                    modifier = Modifier.padding(start = 12.dp, top = 4.dp, end = 12.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (passenger.isNotBlank() || securityField != null) {
                        // The badge can use the empty edge of the passenger line for its touch target.
                        Column(verticalArrangement = Arrangement.spacedBy((-4).dp)) {
                            if (passenger.isNotBlank()) {
                                TicketField(
                                    R.string.boarding_pass_passenger,
                                    passenger,
                                    Modifier.padding(horizontal = fieldHorizontalPadding),
                                )
                            }
                            securityField?.let { SecurityIndicator(it, explain) }
                        }
                    }
                    TicketFieldRows(
                        PassField.Flight to flightNum,
                        PassField.Seat to seat,
                        PassField.Sequence to seq,
                        onExplain = explain,
                    )
                    TicketFieldRows(
                        PassField.Date to date,
                        PassField.Locator to locator,
                        onExplain = explain,
                    )
                    if (frequentFlyer.isNotBlank()) {
                        ExplainedTicketField(PassField.FrequentFlyer, frequentFlyer, explain)
                    }
                }
            }
        }
    }

    explanation?.let { field ->
        FieldExplanation(field) { explanation = null }
    }
}

@Composable
private fun TicketField(
    @StringRes label: Int,
    data: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.Center) {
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
