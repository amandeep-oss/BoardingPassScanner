package ca.amandeep.bcbpscanner.ui.boardingpass

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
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
import ca.amandeep.bcbpscanner.flightlog.FlightLogEntry
import ca.amandeep.bcbpscanner.flightlog.ScannedFlight
import ca.amandeep.bcbpscanner.flightlog.marketingCarrier
import ca.amandeep.bcbpscanner.ui.theme.BCBPScannerTheme
import com.ncredinburgh.iata.model.FlightSegment
import com.ncredinburgh.iata.model.IataCode
import com.ncredinburgh.iata.specs.Element
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

private enum class PassField(
    @get:StringRes val label: Int,
    @get:StringRes val explanation: Int,
) {
    Flight(R.string.boarding_pass_flight, R.string.boarding_pass_explain_flight),
    Seat(R.string.boarding_pass_seat, R.string.boarding_pass_explain_seat),
    Sequence(R.string.boarding_pass_sequence, R.string.boarding_pass_explain_sequence),
    Date(R.string.boarding_pass_date, R.string.boarding_pass_explain_date),
    Locator(R.string.boarding_pass_locator, R.string.boarding_pass_explain_locator),
    Booking(R.string.boarding_pass_booking, R.string.boarding_pass_explain_locator),
    Distance(R.string.boarding_pass_distance, R.string.boarding_pass_explain_distance),
    Operator(R.string.boarding_pass_operator, R.string.boarding_pass_explain_operator),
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
    motion: TicketTransition? = null,
    onExplain: (PassField) -> Unit,
) {
    val visibleFields = fields.mapNotNull { (field, data) ->
        data?.takeUnless { it.isBlank() }?.let { field to it }
    }
    if (visibleFields.isEmpty()) return

    val typography = MaterialTheme.typography
    val valueStyle = typography.titleMedium.copy(fontWeight = FontWeight.Bold)
    val textMeasurer = rememberTextMeasurer()
    val textWidths = visibleFields.map { (field, data) ->
        maxOf(
            textMeasurer.measure(stringResource(field.label), style = typography.labelMedium, maxLines = 1).size.width,
            textMeasurer.measure(data, style = valueStyle, maxLines = 1).size.width,
        )
    }
    val spacing = 4.dp
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val spacingPx = with(density) { spacing.roundToPx() }
        val paddingPx = with(density) { fieldHorizontalPadding.roundToPx() } * 2
        val widths = textWidths.map { maxOf(it + paddingPx, with(density) { 48.dp.roundToPx() }) }
        // Align successive rows using the widest value in each column. Reflow at larger font sizes.
        val maxColumns = if (visibleFields.size == 4) 2 else minOf(3, visibleFields.size)
        for (columns in maxColumns downTo 1) {
            val required = IntArray(columns)
            widths.forEachIndexed { index, width ->
                required[index % columns] = maxOf(required[index % columns], width)
            }
            val available = constraints.maxWidth - spacingPx * (columns - 1)
            val extra = available - required.sum()
            if (extra < 0 && columns > 1) continue
            val equal = required.max() * columns <= available
            Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
                for (row in visibleFields.chunked(columns)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                        // Keep the same column widths when the last row has fewer fields.
                        repeat(columns) { index ->
                            val weight = if (equal || columns == 1) 1f else required[index] + extra.toFloat() / columns
                            val cell = Modifier.weight(weight)
                            if (index < row.size) {
                                val (field, data) = row[index]
                                ExplainedTicketField(field, data, onExplain, cell, motion)
                            } else {
                                Spacer(cell)
                            }
                        }
                    }
                }
            }
            break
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
    motion: TicketTransition? = null,
) {
    val label = stringResource(field.label)
    TicketField(field.label, data, modifier.explainableField(label) { onExplain(field) }, motion)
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
internal fun TicketPerforation(height: Dp = 18.dp, dotted: Boolean = false, notched: Boolean = true) {
    val sheetColor = colorResource(R.color.boarding_pass_sheet)
    val perforationColor = colorResource(R.color.boarding_pass_perforation)

    Canvas(Modifier.fillMaxWidth().height(height)) {
        val notchRadius = if (notched) size.height / 2 else 0f
        drawLine(
            color = perforationColor,
            start = Offset(notchRadius, center.y),
            end = Offset(size.width - notchRadius, center.y),
            strokeWidth = if (dotted) 1.5.dp.toPx() else 1.dp.toPx(),
            cap = if (dotted) StrokeCap.Round else StrokeCap.Butt,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(if (dotted) 0.1f else 5.dp.toPx(), 5.dp.toPx())),
        )
        drawCircle(sheetColor, notchRadius, Offset(0f, center.y))
        drawCircle(sheetColor, notchRadius, Offset(size.width, center.y))
    }
}

private fun securityField(indicator: String?): PassField? = when (indicator?.trim()) {
    "1" -> PassField.Ssss
    "3" -> PassField.PreCheck
    else -> null
}

@Composable
private fun distanceLabel(from: String, to: String): String? {
    val meters = AirportToNameMap.distanceMeters(from, to) ?: return null
    val country = LocalConfiguration.current.locales[0].country
    return if (country == "US" || country == "GB") {
        stringResource(R.string.boarding_pass_distance_miles, (meters / 1609.344).roundToInt())
    } else {
        stringResource(R.string.boarding_pass_distance_km, (meters / 1000).roundToInt())
    }
}

@Composable
internal fun SavedBoardingPass(
    flight: FlightLogEntry,
    motion: TicketTransition,
    onEditDate: () -> Unit,
    onRemove: () -> Unit,
) {
    TicketCard(
        airline = flight.logoCarrier,
        fromCity = flight.from,
        toCity = flight.to,
        flightNum = flight.flightLabel,
        seat = flight.seat,
        date = flight.date,
        passenger = flight.passenger.orEmpty(),
        securityField = securityField(flight.securityIndicator),
        locator = flight.bookingReference,
        operator = flight.carrier.takeIf { it != flight.logoCarrier },
        motion = motion,
        menu = { FlightOptions(onEditDate, onRemove) },
    )
}

@Composable
private fun FlightOptions(onEditDate: () -> Unit, onRemove: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Default.MoreVert, stringResource(R.string.flight_log_options), tint = colorResource(R.color.boarding_pass_ink))
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = colorResource(R.color.boarding_pass_sheet),
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.flight_log_edit_date)) },
                onClick = {
                    expanded = false
                    onEditDate()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.flight_log_remove)) },
                onClick = {
                    expanded = false
                    onRemove()
                },
            )
        }
    }
}

@Composable
internal fun BoardingPass(
    flights: List<ScannedFlight>,
    modifier: Modifier = Modifier,
) {
    if (flights.size == 1) {
        FlightTicket(flights.first(), modifier)
        return
    }

    val pager = rememberPagerState { flights.size }
    val scope = rememberCoroutineScope()
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.Top,
        ) { index ->
            FlightTicket(flights[index])
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                enabled = pager.currentPage > 0,
                onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.boarding_pass_previous))
            }
            Text(
                stringResource(R.string.boarding_pass_leg, pager.currentPage + 1, flights.size),
                modifier = Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.labelLarge,
            )
            IconButton(
                enabled = pager.currentPage < flights.lastIndex,
                onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.boarding_pass_next))
            }
        }
    }
}

@Composable
internal fun FlightTicket(page: ScannedFlight, modifier: Modifier = Modifier, artwork: ImageBitmap? = null) {
    val flight = page.segment
    val passenger = page.pass.passengerName.trim()
    val operatingCarrier = flight.operatingCarrierDesignator?.trim()?.uppercase(Locale.US)
    val airline = flight.marketingCarrier ?: operatingCarrier
    val seat = flight.seatNumber?.trimStart('0')?.trim()
    val seq = flight.checkInSequenceNumber.trimStart('0').trim()
    val flightNum = flight.flightNumber.trimStart('0').trim().takeIf { it.isNotEmpty() }?.let { number ->
        listOfNotNull(operatingCarrier?.takeIf { it.isNotEmpty() }, number).joinToString(" ")
    }
    val fromCity = flight.fromCity.orEmpty().trim().uppercase(Locale.ROOT).ifBlank { "—" }
    val toCity = flight.toCity.orEmpty().trim().uppercase(Locale.ROOT).ifBlank { "—" }
    val frequentFlyer = listOfNotNull(
        flight.frequentFlyerDesignator?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() },
        flight.frequentFlyerNumber?.trim()?.takeIf { it.isNotEmpty() },
    ).joinToString(" ")
    val locator = flight.pNR?.trim()?.uppercase(Locale.US)

    TicketCard(
        airline = airline,
        fromCity = fromCity,
        toCity = toCity,
        flightNum = flightNum,
        seat = seat,
        date = page.date,
        artwork = artwork,
        modifier = modifier,
        passenger = passenger,
        securityField = securityField(flight.selecteeIndicator),
        seq = seq,
        locator = locator,
        frequentFlyer = frequentFlyer,
    )
}

@Composable
private fun TicketCard(
    airline: String?,
    fromCity: String,
    toCity: String,
    flightNum: String?,
    seat: String?,
    date: LocalDate?,
    modifier: Modifier = Modifier,
    artwork: ImageBitmap? = null,
    passenger: String = "",
    securityField: PassField? = null,
    seq: String? = null,
    locator: String? = null,
    operator: String? = null,
    frequentFlyer: String = "",
    motion: TicketTransition? = null,
    menu: (@Composable () -> Unit)? = null,
) {
    val locale = LocalConfiguration.current.locales[0]
    val dateLabel = date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
    var explanation by remember { mutableStateOf<PassField?>(null) }
    val explain: (PassField) -> Unit = { explanation = it }

    val store = if (LocalInspectionMode.current) null else PosterStore.get(LocalContext.current)
    val poster = artwork ?: store?.let { destinationPoster(toCity, it) }
    val readyAtOpen = remember(toCity) { poster != null }
    val reservePoster = remember(toCity) { readyAtOpen || store?.hasPoster(toCity) == true }
    // Let the shared ticket animation land before changing its target bounds.
    val canExpand = readyAtOpen || motion == null || motion.visibility.transition.currentState == EnterExitState.Visible
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
    ) {
        if (reservePoster || poster != null) {
            Box(
                Modifier.fillMaxWidth().layout { measurable, constraints ->
                    val header = measurable.measure(constraints)
                    val reserved = if (reservePoster) (header.width / POSTER_ASPECT_RATIO).roundToInt() else 0
                    layout(header.width, header.height, mapOf(posterAnchor to header.height - reserved)) {
                        header.place(0, 0)
                    }
                },
            ) {
                if (poster != null && canExpand) {
                    DestinationPoster(
                        poster,
                        toCity,
                        date,
                        motion,
                        readyAtOpen,
                        stampSeed = "$fromCity/$toCity/$date/$flightNum/$seat".hashCode(),
                    )
                }
            }
        }
        TicketBranding(airline, reservePoster, motion, menu)

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(top = if (reservePoster) 10.dp else 4.dp),
            shape = RoundedCornerShape(24.dp),
            color = colorResource(R.color.boarding_pass_ticket),
            contentColor = colorResource(R.color.boarding_pass_ink),
        ) {
            Column {
                Route(fromCity, toCity, Modifier.padding(horizontal = 20.dp, vertical = 14.dp), motion)
                TicketPerforation()
                Column(
                    modifier = Modifier.padding(start = 12.dp, top = 4.dp, end = 12.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (passenger.isNotBlank() || securityField != null) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().ticketDetail(motion),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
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
                    if (menu != null) {
                        TicketFieldRows(
                            PassField.Flight to flightNum,
                            PassField.Seat to seat,
                            PassField.Date to dateLabel,
                            PassField.Distance to distanceLabel(fromCity, toCity),
                            PassField.Booking to locator,
                            PassField.Operator to operator,
                            motion = motion,
                            onExplain = explain,
                        )
                    } else {
                        TicketFieldRows(
                            PassField.Flight to flightNum,
                            PassField.Seat to seat,
                            PassField.Sequence to seq,
                            PassField.Date to dateLabel,
                            PassField.Locator to locator,
                            onExplain = explain,
                        )
                    }
                    if (frequentFlyer.isNotBlank()) {
                        ExplainedTicketField(PassField.FrequentFlyer, frequentFlyer, explain)
                    }
                    if (date == null) {
                        Text(
                            stringResource(R.string.boarding_pass_missing_date),
                            modifier = Modifier.padding(horizontal = fieldHorizontalPadding),
                            style = MaterialTheme.typography.bodySmall,
                            color = colorResource(R.color.boarding_pass_secondary),
                        )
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
private fun TicketBranding(
    airline: String?,
    reservePoster: Boolean,
    motion: TicketTransition?,
    menu: (@Composable () -> Unit)?,
) {
    val inset = isSystemInDarkTheme()
    val ivory = colorResource(R.color.boarding_pass_brand_strip)
    val row = when {
        inset -> Modifier.padding(start = 12.dp, end = if (menu == null) 12.dp else 0.dp, top = 10.dp)
        reservePoster -> Modifier.background(ivory)
        else -> Modifier.padding(horizontal = 12.dp).padding(top = 10.dp).background(ivory, RoundedCornerShape(20.dp))
    }
    Row(Modifier.fillMaxWidth().then(row), verticalAlignment = Alignment.CenterVertically) {
        val branding = if (inset) {
            Modifier.background(ivory, RoundedCornerShape(15.dp)).padding(horizontal = 14.dp, vertical = 8.dp)
        } else {
            Modifier.padding(start = 18.dp, end = if (menu == null) 18.dp else 0.dp, top = 10.dp, bottom = 10.dp)
        }
        Airline(airline, motion = motion, modifier = Modifier.weight(1f).then(branding))
        if (menu != null) Box(Modifier.ticketDetail(motion)) { menu() }
    }
}

@Composable
private fun TicketField(
    @StringRes label: Int,
    data: String,
    modifier: Modifier = Modifier,
    motion: TicketTransition? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.Center) {
        Text(
            text = stringResource(label),
            modifier = Modifier.ticketDetail(motion),
            style = MaterialTheme.typography.labelMedium,
            color = colorResource(R.color.boarding_pass_secondary),
        )
        Text(
            text = data,
            modifier = if (label == R.string.boarding_pass_flight) {
                Modifier.ticketPart(motion, TicketPart.Flight)
            } else {
                Modifier.ticketDetail(motion)
            },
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
            BoardingPass(ScannedFlight.pages(iataCode))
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
