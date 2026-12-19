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
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.amandeep.bcbpscanner.R
import ca.amandeep.bcbpscanner.ui.boardingpass.EXPANSION_DURATION
import ca.amandeep.bcbpscanner.ui.boardingpass.PosterStore
import ca.amandeep.bcbpscanner.ui.boardingpass.SavedBoardingPass
import ca.amandeep.bcbpscanner.ui.boardingpass.TicketPart
import ca.amandeep.bcbpscanner.ui.boardingpass.TicketTransition
import ca.amandeep.bcbpscanner.ui.boardingpass.flightLogIcon
import ca.amandeep.bcbpscanner.ui.boardingpass.ticketDetail
import ca.amandeep.bcbpscanner.ui.boardingpass.ticketDrag
import ca.amandeep.bcbpscanner.ui.boardingpass.ticketPart
import ca.amandeep.bcbpscanner.ui.boardingpass.ticketShape
import ca.amandeep.bcbpscanner.ui.boardingpass.ticketSize
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private enum class FlightDialog { Details, Date, Remove }

@Composable
internal fun FlightLogScreen(
    transfer: FlightLogTransfer,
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
    val context = LocalContext.current
    val selection = flights.firstOrNull { it.id == selectedId }
    val visibility = remember(selectedId) { MutableTransitionState(false).apply { targetState = selectedId != null } }
    val close = { visibility.targetState = false }
    BackHandler(enabled = selection != null, onBack = close)
    LaunchedEffect(visibility.isIdle, visibility.targetState) {
        if (visibility.isIdle && !visibility.targetState) selectedId = null
    }

    SharedTransitionLayout(modifier.fillMaxSize()) {
        FlightList(
            backup = { back -> BackupScreen(transfer, flights.size, back) },
            flights = flights,
            expandedId = selectedId.takeIf { visibility.targetState },
            onBack = onBack,
            onOpen = { flight ->
                PosterStore.get(context).request(flight.to)
                selectedId = flight.id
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
            FlightDialog.Date -> FlightYearDialog(
                flight = flight,
                onDismiss = { dialog = FlightDialog.Details },
                onSave = { date ->
                    onChangeDate(flight.id, date)
                    selectedId = null
                },
            )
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
private fun FlightYearDialog(
    flight: FlightLogEntry,
    onDismiss: () -> Unit,
    onSave: (LocalDate) -> Unit,
) {
    val years = remember(flight) {
        val latest = maxOf(LocalDate.now().year + 2, flight.scannedDate.year, flight.date.year)
        (latest downTo 1900).filter { flight.scannedDate.dayOfYear != 366 || Year.isLeap(it.toLong()) }
    }
    var selected by rememberSaveable(flight.id) {
        mutableIntStateOf(if (flight.date.year in years) flight.date.year else flight.scannedDate.year)
    }
    val preview = flight.dateInYear(selected)
    val grid = rememberLazyGridState(initialFirstVisibleItemIndex = (years.indexOf(selected) / 3 - 1).coerceAtLeast(0) * 3)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.flight_log_edit_date)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    preview.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    state = grid,
                    modifier = Modifier.height(240.dp),
                ) {
                    items(years, key = { it }) { year ->
                        val active = year == selected
                        Surface(
                            selected = active,
                            onClick = { selected = year },
                            shape = RoundedCornerShape(24.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
                        ) {
                            Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) {
                                Text(year.toString(), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(preview) }) { Text(stringResource(R.string.flight_log_save_date)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

@Composable
internal fun SharedTransitionScope.FlightList(
    backup: @Composable (() -> Unit) -> Unit,
    flights: List<FlightLogEntry>,
    expandedId: String?,
    onBack: () -> Unit,
    onOpen: (FlightLogEntry) -> Unit,
) {
    val sheet = colorResource(R.color.boarding_pass_sheet)
    val ink = colorResource(R.color.boarding_pass_ink)
    val secondary = colorResource(R.color.boarding_pass_secondary)
    val accent = colorResource(R.color.flight_log_rail)
    var menu by remember { mutableStateOf(false) }
    var showBackup by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    BackHandler(enabled = showAbout) { showAbout = false }
    if (showBackup) {
        backup { showBackup = false }
        return
    }
    if (showAbout) {
        AboutScreen(onBack = { showAbout = false })
        return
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
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Filled.MoreVert, stringResource(R.string.flight_log_menu), tint = secondary)
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = sheet) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.backup_title)) },
                                leadingIcon = { Icon(Icons.Outlined.ImportExport, null) },
                                onClick = {
                                    menu = false
                                    showBackup = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.about)) },
                                leadingIcon = { Icon(Icons.Outlined.Info, null) },
                                onClick = {
                                    menu = false
                                    showAbout = true
                                },
                            )
                        }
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
                state = listState,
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
                    items(entries, key = { it.id }) { flight ->
                        FlightLogTicket(flight, flight.id == expandedId) {
                            onOpen(flight)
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
    expanded: Boolean,
    onClick: () -> Unit,
) {
    // Keep the list anchored while the whole ticket moves into the overlay.
    var height by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        if (expanded) Spacer(Modifier.height(with(LocalDensity.current) { height.toDp() }))
        AnimatedVisibility(
            visible = !expanded,
            enter = fadeIn(tween(EXPANSION_DURATION)),
            exit = fadeOut(tween(EXPANSION_DURATION)),
        ) {
            FlightStub(
                flight,
                onClick,
                TicketTransition(flight.id, this@FlightLogTicket, this),
                Modifier.onSizeChanged { height = it.height },
            )
        }
    }
}

@Composable
private fun FlightStub(
    flight: FlightLogEntry,
    onClick: () -> Unit,
    motion: TicketTransition,
    modifier: Modifier = Modifier,
) {
    val secondary = colorResource(R.color.boarding_pass_secondary)
    val sheet = colorResource(R.color.boarding_pass_sheet)
    val compact = LocalDensity.current.fontScale > 1.25f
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
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            DateStub(flight.date, motion, compact)
            Row(
                modifier = Modifier.fillMaxHeight().padding(start = 18.dp, end = 14.dp, top = 11.dp, bottom = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FlightLogLogo(flight.logoCarrier, Modifier.ticketPart(motion, TicketPart.Logo))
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
}

@Composable
private fun FlightLogLogo(carrier: String, modifier: Modifier = Modifier) {
    val logo = flightLogIcon(carrier)
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier.size(44.dp)
            .border(1.dp, colorResource(R.color.flight_log_logo_outline), shape)
            .clip(shape)
            .background(colorResource(R.color.boarding_pass_brand_strip)),
        contentAlignment = Alignment.Center,
    ) {
        if (logo != null) {
            Image(
                painterResource(logo),
                contentDescription = null,
                modifier = if (hasSquareBackground(logo)) Modifier.fillMaxSize() else Modifier.size(38.dp),
            )
        } else {
            Icon(
                painterResource(R.drawable.ic_plane),
                contentDescription = null,
                tint = colorResource(R.color.boarding_pass_brand_ink),
            )
        }
    }
}

// Match the drawable so codes sharing a mark always get the same fit.
private fun hasSquareBackground(logo: Int) = when (logo) {
    R.drawable.mark_ak,
    R.drawable.mark_b6,
    R.drawable.mark_cm,
    R.drawable.mark_de,
    R.drawable.mark_dy,
    R.drawable.mark_ek,
    R.drawable.mark_f8,
    R.drawable.mark_ix,
    R.drawable.mark_ll,
    R.drawable.mark_n0,
    R.drawable.mark_nk,
    R.drawable.mark_pd,
    R.drawable.mark_rj,
    R.drawable.mark_su,
    R.drawable.mark_tr,
    R.drawable.mark_ua,
    R.drawable.mark_vy,
    R.drawable.mark_w6,
    R.drawable.mark_wg,
    R.drawable.mark_x5t,
    R.drawable.mark_xp,
    -> true
    else -> false
}

@Composable
private fun DateStub(date: LocalDate, motion: TicketTransition, compact: Boolean) {
    val accent = colorResource(R.color.flight_log_rail)
    val sheet = colorResource(R.color.boarding_pass_sheet)
    Column(
        modifier = Modifier.width(if (compact) 76.dp else 64.dp)
            .fillMaxHeight()
            .ticketDetail(motion)
            .background(accent.copy(alpha = 0.10f))
            .drawBehind {
                val x = if (layoutDirection == LayoutDirection.Ltr) size.width else 0f
                val notch = 6.dp.toPx()
                drawLine(
                    color = accent.copy(alpha = 0.65f),
                    start = Offset(x, notch),
                    end = Offset(x, size.height - notch),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
                )
                drawCircle(sheet, notch, Offset(x, 0f))
                drawCircle(sheet, notch, Offset(x, size.height))
            }.padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(date.dayOfMonth.toString(), fontSize = 23.sp, fontWeight = FontWeight.Bold)
        Text(date.format(DateTimeFormatter.ofPattern("EEE")), style = MaterialTheme.typography.bodyMedium)
    }
}
