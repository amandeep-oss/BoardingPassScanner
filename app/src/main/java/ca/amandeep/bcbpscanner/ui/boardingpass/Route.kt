package ca.amandeep.bcbpscanner.ui.boardingpass

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.amandeep.bcbpscanner.R
import ca.amandeep.bcbpscanner.ui.theme.BCBPScannerTheme

/**
 * Displays the route of the flight.
 *  - The departure and arrival IATA codes are displayed above the city names.
 *  - The IATA codes are separated by a plane icon.
 *  - The departure and arrival cities can wrap to two lines.
 *
 * @param fromCity The IATA code of the departure city.
 * @param toCity The IATA code of the arrival city.
 */
@Composable
internal fun Route(
    fromCity: String,
    toCity: String,
    modifier: Modifier = Modifier,
    motion: TicketTransition? = null,
) {
    val codeStyle = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Black)
    val codeSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = codeStyle.fontSize)
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                modifier = Modifier.weight(1.0f).wrapContentWidth(Alignment.Start).ticketPart(motion, TicketPart.From),
                text = fromCity,
                style = codeStyle,
                autoSize = codeSize,
                maxLines = 1,
            )
            Icon(
                modifier = Modifier.size(26.dp).ticketPart(motion, TicketPart.Plane),
                painter = painterResource(id = R.drawable.ic_plane),
                tint = LocalContentColor.current,
                contentDescription = null,
            )
            Text(
                modifier = Modifier.weight(1.0f).wrapContentWidth(Alignment.End).ticketPart(motion, TicketPart.To),
                text = toCity,
                style = codeStyle,
                autoSize = codeSize,
                maxLines = 1,
                textAlign = TextAlign.End,
            )
        }
        Row(
            Modifier.fillMaxWidth().ticketDetail(motion),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                modifier = Modifier.weight(1.0f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                text = AirportToNameMap.getCityForCode(fromCity),
                style = MaterialTheme.typography.bodyMedium,
                color = colorResource(R.color.boarding_pass_secondary),
            )
            Text(
                modifier = Modifier.weight(1.0f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                text = AirportToNameMap.getCityForCode(toCity),
                style = MaterialTheme.typography.bodyMedium,
                color = colorResource(R.color.boarding_pass_secondary),
                textAlign = TextAlign.End,
            )
        }
    }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RouteSample() {
    BCBPScannerTheme {
        Route("ORD", "JFK")
    }
}
