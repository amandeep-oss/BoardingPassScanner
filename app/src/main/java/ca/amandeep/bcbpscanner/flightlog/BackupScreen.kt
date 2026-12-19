package ca.amandeep.bcbpscanner.flightlog

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.amandeep.bcbpscanner.R
import ca.amandeep.bcbpscanner.flightlog.drive.DriveHistory
import ca.amandeep.bcbpscanner.flightlog.drive.DrivePanel
import ca.amandeep.bcbpscanner.flightlog.drive.DriveReview
import ca.amandeep.bcbpscanner.ui.boardingpass.TicketPerforation
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BackupScreen(transfer: FlightLogTransfer, count: Int, onBack: () -> Unit) {
    val state = transfer.state.collectAsStateWithLifecycle().value
    var warn by rememberSaveable { mutableStateOf(false) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let(transfer::export)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let(transfer::preview)
    }
    val sheet = colorResource(R.color.boarding_pass_sheet)
    val ink = colorResource(R.color.boarding_pass_ink)
    val secondary = colorResource(R.color.boarding_pass_secondary)
    val history = when (state) {
        is TransferState.History -> state
        is TransferState.Busy -> state.history
        is TransferState.Message -> state.history
        else -> null
    }
    val title = when {
        state is TransferState.Review -> R.string.drive_review
        history != null -> R.string.drive_manage
        else -> R.string.backup_title
    }
    val mainScroll = rememberScrollState()
    val historyScroll = rememberScrollState()
    val reviewScroll = rememberScrollState()
    val scroll = when {
        state is TransferState.Review -> reviewScroll
        history != null -> historyScroll
        else -> mainScroll
    }
    val back = if (state == TransferState.Idle) onBack else transfer::dismiss
    BackHandler(onBack = back)
    BackupLayout(title, scroll, back) {
        when {
            history != null -> DriveHistory(transfer, history.snapshots)
            state is TransferState.Review -> DriveReview(state, transfer::confirm, transfer::dismiss)
            else -> {
                BackupActions(
                    count = count,
                    onExport = { warn = true },
                    onImport = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                )
                DrivePanel(transfer, count)
            }
        }
    }

    if (warn) {
        AlertDialog(
            onDismissRequest = { warn = false },
            icon = { Icon(Icons.Outlined.LockOpen, null) },
            title = { Text(stringResource(R.string.backup_warning_title)) },
            text = { Text(stringResource(R.string.backup_warning)) },
            confirmButton = {
                TextButton(onClick = {
                    warn = false
                    create.launch("BoardingPassScanner-${LocalDate.now()}.json")
                }) { Text(stringResource(R.string.backup_export_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { warn = false }) { Text(stringResource(android.R.string.cancel)) }
            },
            containerColor = sheet,
            titleContentColor = ink,
            textContentColor = secondary,
        )
    }
    when (val current = state) {
        TransferState.Idle, is TransferState.History, is TransferState.Review -> Unit
        is TransferState.Busy -> AlertDialog(
            onDismissRequest = {},
            icon = { CircularProgressIndicator() },
            title = { Text(stringResource(current.label)) },
            confirmButton = {},
            containerColor = sheet,
            titleContentColor = ink,
        )
        is TransferState.Message -> AlertDialog(
            onDismissRequest = transfer::dismiss,
            text = { Text(stringResource(current.text)) },
            confirmButton = { TextButton(onClick = transfer::dismiss) { Text(stringResource(android.R.string.ok)) } },
            containerColor = sheet,
            textContentColor = ink,
        )
        is TransferState.Preview -> {
            val plan = current.plan
            val changes = plan.added + plan.updated > 0
            AlertDialog(
                onDismissRequest = transfer::dismiss,
                title = { Text(stringResource(R.string.backup_preview)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.backup_counts, plan.added, plan.updated, plan.skipped))
                        Text(stringResource(if (changes) R.string.backup_merge else R.string.backup_unchanged))
                    }
                },
                confirmButton = {
                    if (changes) {
                        TextButton(onClick = transfer::confirm) { Text(stringResource(R.string.backup_import_confirm)) }
                    } else {
                        TextButton(onClick = transfer::dismiss) { Text(stringResource(android.R.string.ok)) }
                    }
                },
                dismissButton = {
                    if (changes) TextButton(onClick = transfer::dismiss) { Text(stringResource(android.R.string.cancel)) }
                },
                containerColor = sheet,
                titleContentColor = ink,
                textContentColor = secondary,
            )
        }
    }
}

@Composable
private fun BackupAction(icon: ImageVector, title: Int, body: Int, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = colorResource(R.color.boarding_pass_secondary))
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BackupLayout(
    title: Int,
    scroll: ScrollState,
    back: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheet = colorResource(R.color.boarding_pass_sheet)
    val ink = colorResource(R.color.boarding_pass_ink)
    Scaffold(
        containerColor = sheet,
        contentColor = ink,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = back) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.flight_log_back))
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
        Column(
            modifier = Modifier.padding(padding).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            content()
        }
    }
}

@Composable
internal fun ColumnScope.BackupActions(count: Int, onExport: () -> Unit, onImport: () -> Unit) {
    val ink = colorResource(R.color.boarding_pass_ink)
    val secondary = colorResource(R.color.boarding_pass_secondary)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Filled.FlightTakeoff, null)
        Text(
            pluralStringResource(R.plurals.backup_count, count, count),
            style = MaterialTheme.typography.bodyLarge,
            color = secondary,
        )
    }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = colorResource(R.color.boarding_pass_ticket),
        contentColor = ink,
    ) {
        Column {
            BackupAction(
                Icons.Outlined.FileUpload,
                R.string.backup_export,
                R.string.backup_export_body,
                enabled = count > 0,
                onClick = onExport,
            )
            TicketPerforation(height = 16.dp, dotted = true)
            BackupAction(Icons.Outlined.FileDownload, R.string.backup_import, R.string.backup_import_body, onClick = onImport)
        }
    }
}
