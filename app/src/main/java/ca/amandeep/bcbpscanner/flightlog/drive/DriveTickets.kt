package ca.amandeep.bcbpscanner.flightlog.drive

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ca.amandeep.bcbpscanner.R
import ca.amandeep.bcbpscanner.flightlog.FlightLogTransfer
import ca.amandeep.bcbpscanner.flightlog.TransferState
import ca.amandeep.bcbpscanner.ui.boardingpass.TicketPerforation
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date

@Composable
internal fun timestamp(millis: Long): String {
    val day = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    val time = DateFormat.getTimeFormat(LocalContext.current).format(Date(millis))
    return when (day) {
        today -> stringResource(R.string.drive_today, time)
        today.minusDays(1) -> stringResource(R.string.drive_yesterday, time)
        else -> {
            val locale = LocalConfiguration.current.locales[0]
            val pattern = DateFormat.getBestDateTimePattern(locale, if (day.year == today.year) "MMMd" else "yMMMd")
            stringResource(R.string.drive_date_time, day.format(DateTimeFormatter.ofPattern(pattern, locale)), time)
        }
    }
}

@Composable
internal fun DriveTicket(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = colorResource(R.color.boarding_pass_ticket),
        contentColor = colorResource(R.color.boarding_pass_ink),
    ) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
internal fun DriveHeader(subtitle: @Composable () -> Unit, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.padding(start = 18.dp, end = 6.dp, top = 16.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_drive_outline), null)
        Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.drive_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            subtitle()
        }
        actions()
    }
}

@Composable
internal fun OptionsMenu(description: String, items: @Composable (close: () -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, description) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = colorResource(R.color.boarding_pass_sheet)) {
            items { open = false }
        }
    }
}

@Composable
internal fun DriveHistory(transfer: FlightLogTransfer, snapshots: List<Snapshot>) {
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    DriveTicket {
        DriveHeader(subtitle = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Lock, null, Modifier.size(16.dp))
                Text(
                    stringResource(R.string.drive_limit),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorResource(R.color.boarding_pass_secondary),
                )
            }
        })
        TicketPerforation(16.dp, dotted = true)
        snapshots.forEachIndexed { index, item ->
            if (index > 0) DottedRule()
            val date = timestamp(item.file.created.toEpochMilli())
            val count = pluralStringResource(R.plurals.drive_flights, item.count, item.count)
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = stringResource(R.string.drive_review)) {
                    transfer.preview(item)
                }.padding(start = 18.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.History, null)
                Text(
                    stringResource(R.string.drive_summary, date, count),
                    Modifier.weight(1f).padding(start = 14.dp, end = 6.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (index == 0) {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ) {
                        Text(
                            stringResource(R.string.drive_latest),
                            Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                OptionsMenu(stringResource(R.string.drive_backup_options, date)) { close ->
                    DropdownMenuItem(text = { Text(stringResource(R.string.drive_restore)) }, onClick = {
                        close()
                        transfer.preview(item)
                    })
                    DropdownMenuItem(text = {
                        Text(stringResource(R.string.drive_delete), color = MaterialTheme.colorScheme.error)
                    }, onClick = {
                        close()
                        deletingId = item.file.id
                    })
                }
            }
        }
    }
    snapshots.find { it.file.id == deletingId }?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingId = null },
            title = { Text(stringResource(R.string.drive_delete_title)) },
            text = { Text(stringResource(R.string.drive_delete_detail, timestamp(target.file.created.toEpochMilli()))) },
            confirmButton = {
                TextButton(onClick = {
                    deletingId = null
                    transfer.delete(target)
                }) {
                    Text(stringResource(R.string.drive_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deletingId = null }) { Text(stringResource(android.R.string.cancel)) } },
            containerColor = colorResource(R.color.boarding_pass_sheet),
            titleContentColor = colorResource(R.color.boarding_pass_ink),
            textContentColor = colorResource(R.color.boarding_pass_secondary),
        )
    }
}

@Composable
private fun DottedRule() {
    Box(Modifier.padding(horizontal = 14.dp)) {
        TicketPerforation(2.dp, dotted = true, notched = false)
    }
}

@Composable
private fun ChangeRow(icon: ImageVector, label: Int, count: Int) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, null)
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(count.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun DriveReview(review: TransferState.Review, confirm: () -> Unit, cancel: () -> Unit) {
    val item = review.snapshot
    val plan = review.plan
    val changes = plan.added + plan.updated > 0
    val secondary = colorResource(R.color.boarding_pass_secondary)
    DriveTicket {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(Icons.Outlined.History, null, Modifier.size(28.dp))
            Column {
                Text(
                    timestamp(item.file.created.toEpochMilli()),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    pluralStringResource(R.plurals.drive_flights, item.count, item.count),
                    color = secondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        TicketPerforation(16.dp, dotted = true)
        ChangeRow(Icons.Outlined.Add, R.string.drive_add_count, plan.added)
        DottedRule()
        ChangeRow(Icons.Outlined.Edit, R.string.drive_update_count, plan.updated)
        DottedRule()
        ChangeRow(Icons.Outlined.Check, R.string.drive_skip_count, plan.skipped)
        TicketPerforation(16.dp, dotted = true)
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 8.dp)) {
            Text(
                stringResource(if (changes) R.string.drive_merge else R.string.backup_unchanged),
                color = secondary,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(bottom = 16.dp),
            )
            if (changes) {
                Button(onClick = confirm, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
                    Text(stringResource(R.string.drive_restore), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            TextButton(onClick = cancel, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(if (changes) android.R.string.cancel else android.R.string.ok),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}
