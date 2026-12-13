@file:OptIn(ExperimentalMaterial3Api::class)

package ca.amandeep.bcbpscanner.flightlog

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.amandeep.bcbpscanner.R
import ca.amandeep.bcbpscanner.ui.boardingpass.EXPANSION_DURATION
import ca.amandeep.bcbpscanner.ui.boardingpass.SavedBoardingPass
import ca.amandeep.bcbpscanner.ui.boardingpass.TicketPart
import ca.amandeep.bcbpscanner.ui.boardingpass.TicketTransition
import ca.amandeep.bcbpscanner.ui.boardingpass.flightLogIcon
import ca.amandeep.bcbpscanner.ui.boardingpass.ticketDetail
import ca.amandeep.bcbpscanner.ui.boardingpass.ticketDrag
import ca.amandeep.bcbpscanner.ui.boardingpass.ticketPart
import ca.amandeep.bcbpscanner.ui.boardingpass.ticketShape
import ca.amandeep.bcbpscanner.ui.boardingpass.ticketSize
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private enum class FlightDialog { Details, Date, Remove }

@Composable
fun FlightLogScreen(
    flights: List<FlightLogEntry>,
    onBack: () -> Unit,
    onRemove: (String) -> Unit,
    onChangeDate: (String, LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var dialog by rememberSaveable { mutableStateOf(FlightDialog.Details) }
    val sheet = colorResource(R.color.boarding_pass_sheet)
    val ink = colorResource(R.color.boarding_pass_ink)
    val secondary = colorResource(R.color.boarding_pass_secondary)
    val selection = flights.firstOrNull { it.id == selectedId }
    val visibility = remember(selectedId) { MutableTransitionState(false).apply { targetState = selectedId != null } }
    val close = { visibility.targetState = false }
    BackHandler(enabled = selection != null, onBack = close)
    LaunchedEffect(visibility.isIdle, visibility.targetState) {
        if (visibility.isIdle && !visibility.targetState) selectedId = null
    }

    SharedTransitionLayout(modifier.fillMaxSize()) {
        FlightList(
            flights = flights,
            expandedId = selectedId.takeIf { visibility.targetState },
            onBack = onBack,
            onOpen = {
                selectedId = it
                dialog = FlightDialog.Details
            },
        )
        if (selection != null) {
            AnimatedVisibility(
                visibleState = visibility,
                enter = fadeIn(tween(EXPANSION_DURATION)),
                exit = fadeOut(tween(EXPANSION_DURATION)),
            ) {
                val motion = TicketTransition(selection.id, this@SharedTransitionLayout, this)
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.42f))
                            .pointerInput(Unit) { detectTapGestures { close() } },
                    )
                    val route = stringResource(R.string.flight_log_route, selection.from, selection.to)
                    Surface(
                        modifier = ticketSize.ticketDrag(tilt = 0f, onDismiss = close).ticketPart(motion, TicketPart.Card)
                            .semantics { paneTitle = route },
                        shape = ticketShape,
                        color = sheet,
                        contentColor = ink,
                    ) {
                        SavedBoardingPass(
                            flight = selection,
                            motion = motion,
                            onEditDate = { dialog = FlightDialog.Date },
                            onRemove = { dialog = FlightDialog.Remove },
                        )
                    }
                }
            }
        }
    }

    selection?.let { flight ->
        when (dialog) {
            FlightDialog.Details -> Unit
            FlightDialog.Date -> {
                val picker = rememberDatePickerState(
                    initialSelectedDateMillis = flight.date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
                    yearRange = 1900..(LocalDate.now().year + 2),
                )
                DatePickerDialog(
                    onDismissRequest = { dialog = FlightDialog.Details },
                    confirmButton = {
                        TextButton(
                            enabled = picker.selectedDateMillis != null,
                            onClick = {
                                picker.selectedDateMillis?.let { millis ->
                                    onChangeDate(flight.id, Instant.ofEpochMilli(millis).atOffset(ZoneOffset.UTC).toLocalDate())
                                }
                                selectedId = null
                            },
                        ) { Text(stringResource(R.string.flight_log_save_date)) }
                    },
                    dismissButton = {
                        TextButton(onClick = { dialog = FlightDialog.Details }) { Text(stringResource(android.R.string.cancel)) }
                    },
                ) { DatePicker(state = picker) }
            }

            FlightDialog.Remove -> AlertDialog(
                onDismissRequest = { dialog = FlightDialog.Details },
                title = { Text(stringResource(R.string.flight_log_remove_title)) },
                text = { Text(stringResource(R.string.flight_log_route, flight.from, flight.to)) },
                confirmButton = {
                    TextButton(onClick = {
                        onRemove(flight.id)
                        selectedId = null
                    }) { Text(stringResource(R.string.flight_log_remove)) }
                },
                dismissButton = {
                    TextButton(onClick = { dialog = FlightDialog.Details }) { Text(stringResource(android.R.string.cancel)) }
                },
                containerColor = sheet,
                titleContentColor = ink,
                textContentColor = secondary,
            )
        }
    }
}

@Composable
private fun SharedTransitionScope.FlightList(
    flights: List<FlightLogEntry>,
    expandedId: String?,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val sheet = colorResource(R.color.boarding_pass_sheet)
    val ink = colorResource(R.color.boarding_pass_ink)
    val secondary = colorResource(R.color.boarding_pass_secondary)
    val accent = colorResource(R.color.flight_log_rail)
    var showPrivacy by rememberSaveable { mutableStateOf(false) }
    if (showPrivacy) {
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            containerColor = sheet,
            titleContentColor = ink,
            textContentColor = ink,
            title = { Text(stringResource(R.string.privacy_policy)) },
            text = {
                Text(
                    text = stringResource(R.string.privacy_details),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacy = false }) { Text(stringResource(android.R.string.ok)) }
            },
        )
    }
    val grouped = flights.sortedByDescending { it.date }.groupBy { YearMonth.from(it.date) }

    Scaffold(
        modifier = if (expandedId == null) Modifier else Modifier.clearAndSetSemantics { },
        containerColor = sheet,
        contentColor = ink,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.flight_log), fontWeight = FontWeight.Bold, fontSize = 28.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.flight_log_back))
                    }
                },
                actions = {
                    IconButton(onClick = { showPrivacy = true }) {
                        Icon(Icons.Outlined.PrivacyTip, stringResource(R.string.privacy_policy), tint = secondary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = sheet,
                    titleContentColor = ink,
                    navigationIconContentColor = ink,
                ),
            )
        },
    ) { padding ->
        if (flights.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(stringResource(R.string.flight_log_empty), style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(R.string.flight_log_empty_body),
                        textAlign = TextAlign.Center,
                        color = secondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 20.dp),
            ) {
                for ((month, entries) in grouped) {
                    item(month.toString()) {
                        Row(
                            modifier = Modifier.padding(top = 16.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                month.format(DateTimeFormatter.ofPattern("MMMM uuuu")),
                                modifier = Modifier.semantics { heading() },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.weight(1f).height(1.dp).background(accent.copy(alpha = .65f)))
                        }
                    }
                    itemsIndexed(entries, key = { _, flight -> flight.id }) { index, flight ->
                        FlightLogTicket(flight, index > 0, index < entries.lastIndex, flight.id == expandedId) {
                            onOpen(flight.id)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SharedTransitionScope.FlightLogTicket(
    flight: FlightLogEntry,
    connectAbove: Boolean,
    connectBelow: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val secondary = colorResource(R.color.boarding_pass_secondary)
    val accent = colorResource(R.color.flight_log_rail)
    val compact = LocalDensity.current.fontScale > 1.25f
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.width(if (compact) 58.dp else 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(flight.date.dayOfMonth.toString(), fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text(flight.date.format(DateTimeFormatter.ofPattern("EEE")), style = MaterialTheme.typography.bodyMedium)
        }
        Box(
            Modifier.width(26.dp).drawBehind {
                val x = 10.dp.toPx()
                val node = Offset(x, center.y)
                if (connectAbove) drawLine(accent, Offset(x, 0f), node, 1.dp.toPx())
                if (connectBelow) drawLine(accent, node, Offset(x, size.height), 1.dp.toPx())
                drawCircle(accent, 4.dp.toPx(), node)
            }.fillMaxHeight(),
        )
        // Preserve the date rail and list position while the ticket is in the overlay.
        var height by remember { mutableIntStateOf(0) }
        Box(Modifier.weight(1f).padding(vertical = 6.dp)) {
            if (expanded) Spacer(Modifier.height(with(LocalDensity.current) { height.toDp() }))
            androidx.compose.animation.AnimatedVisibility(
                visible = !expanded,
                enter = fadeIn(tween(EXPANSION_DURATION)),
                exit = fadeOut(tween(EXPANSION_DURATION)),
            ) {
                FlightStub(
                    flight,
                    compact,
                    onClick,
                    TicketTransition(flight.id, this@FlightLogTicket, this),
                    Modifier.onSizeChanged { height = it.height },
                )
            }
        }
    }
}

@Composable
private fun FlightStub(
    flight: FlightLogEntry,
    compact: Boolean,
    onClick: () -> Unit,
    motion: TicketTransition,
    modifier: Modifier = Modifier,
) {
    val secondary = colorResource(R.color.boarding_pass_secondary)
    val sheet = colorResource(R.color.boarding_pass_sheet)
    val route = stringResource(R.string.flight_log_route, flight.from, flight.to)
    Surface(
        onClick = onClick,
        modifier = modifier.ticketPart(motion, TicketPart.Card).drawWithContent {
            drawContent()
            drawCircle(sheet, 6.dp.toPx(), Offset(0f, center.y))
            drawCircle(sheet, 6.dp.toPx(), Offset(size.width, center.y))
        },
        shape = RoundedCornerShape(12.dp),
        color = colorResource(R.color.boarding_pass_ticket),
        contentColor = colorResource(R.color.boarding_pass_ink),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val logo = flightLogIcon(flight.logoCarrier)
            Box(
                modifier = Modifier.size(44.dp).ticketPart(motion, TicketPart.Logo)
                    .background(colorResource(R.color.boarding_pass_brand_strip), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (logo != null) {
                    Image(painterResource(logo), contentDescription = null, modifier = Modifier.size(34.dp))
                } else {
                    Icon(
                        painterResource(R.drawable.ic_plane),
                        contentDescription = null,
                        tint = colorResource(R.color.boarding_pass_brand_ink),
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = route
                    },
                ) {
                    Text(flight.from, Modifier.ticketPart(motion, TicketPart.From), fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Icon(
                        painterResource(R.drawable.ic_plane),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp).ticketPart(motion, TicketPart.Plane).align(Alignment.CenterVertically),
                    )
                    Text(flight.to, Modifier.ticketPart(motion, TicketPart.To), fontSize = 19.sp, fontWeight = FontWeight.Bold)
                }
                if (flight.flightLabel.isNotBlank()) {
                    Text(
                        flight.flightLabel,
                        Modifier.ticketPart(motion, TicketPart.Flight),
                        color = secondary,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            if (!compact) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = secondary,
                    modifier = Modifier.size(20.dp).ticketDetail(motion),
                )
            }
        }
    }
}
