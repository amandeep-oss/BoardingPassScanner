package ca.amandeep.bcbpscanner.flightlog.drive

import android.accounts.AccountManager
import android.app.Activity
import android.content.SharedPreferences
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ca.amandeep.bcbpscanner.R
import ca.amandeep.bcbpscanner.flightlog.FlightLogTransfer
import ca.amandeep.bcbpscanner.ui.boardingpass.TicketPerforation
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

@Composable
internal fun DrivePanel(transfer: FlightLogTransfer, count: Int) {
    val context = LocalContext.current
    val drive = transfer.drive
    val scope = rememberCoroutineScope()
    val client = remember(context) { Identity.getAuthorizationClient(context) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var disconnect by rememberSaveable { mutableStateOf(false) }
    var connecting by remember { mutableStateOf(false) }
    var settings by remember(drive) { mutableStateOf(drive.preferences.all.toMap()) }
    DisposableEffect(drive) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, _ -> settings = prefs.all.toMap() }
        drive.preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { drive.preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun connected(email: String) {
        drive.connect(email)
        transfer.history()
    }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val account = selected
        selected = null
        if (account != null && result.resultCode == Activity.RESULT_OK) {
            try {
                checkNotNull(client.getAuthorizationResultFromIntent(result.data).accessToken)
                connected(account)
            } catch (_: Exception) {
                transfer.message(R.string.drive_auth_error)
            }
        }
    }

    fun authorize(account: String) {
        scope.launch {
            connecting = true
            try {
                val result = withContext(Dispatchers.IO) {
                    Tasks.await(client.authorize(driveRequest(account)), 45, TimeUnit.SECONDS)
                }
                if (result.hasResolution()) {
                    selected = account
                    consent.launch(IntentSenderRequest.Builder(checkNotNull(result.pendingIntent)).build())
                } else {
                    checkNotNull(result.accessToken)
                    connected(account)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                transfer.message(R.string.drive_auth_error)
            } finally {
                connecting = false
            }
        }
    }
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)?.let(::authorize)
    }
    val account = settings["email"] as? String
    val secondary = colorResource(R.color.boarding_pass_secondary)
    val sheet = colorResource(R.color.boarding_pass_sheet)
    val ink = colorResource(R.color.boarding_pass_ink)
    DriveTicket {
        DriveHeader(subtitle = {
            if (account != null) {
                Text(account, style = MaterialTheme.typography.bodyMedium, color = secondary)
            }
        }) {
            if (account != null) {
                OptionsMenu(stringResource(R.string.drive_account_options)) { close ->
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.drive_reconnect)) },
                        enabled = !connecting,
                        onClick = {
                            close()
                            authorize(account)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.drive_disconnect)) },
                        onClick = {
                            close()
                            disconnect = true
                        },
                    )
                }
            }
        }
        if (account == null) {
            Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(stringResource(R.string.drive_description), color = secondary, style = MaterialTheme.typography.bodyMedium)
                Button(shape = MaterialTheme.shapes.small, enabled = !connecting, onClick = {
                    try {
                        choose.launch(AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null))
                    } catch (_: android.content.ActivityNotFoundException) {
                        transfer.message(R.string.drive_auth_error)
                    }
                }) { Text(stringResource(if (connecting) R.string.drive_busy else R.string.drive_connect)) }
            }
        } else {
            val last = settings["last"] as? Long ?: 0L
            val (icon, status) = when {
                settings["failed"] == true -> Icons.Outlined.CloudOff to stringResource(R.string.drive_failed)
                settings["pending"] != null -> Icons.Outlined.CloudUpload to stringResource(R.string.drive_pending)
                last > 0 -> Icons.Outlined.CloudDone to stringResource(R.string.drive_last, timestamp(last))
                else -> Icons.Outlined.CloudQueue to stringResource(R.string.drive_never)
            }
            ConnectedDriveActions(
                icon = icon,
                status = status,
                automatic = settings["automatic"] == true,
                count = count,
                onEnable = drive::enable,
                onBackup = transfer::backup,
                onHistory = transfer::history,
            )
        }
    }
    if (disconnect) {
        AlertDialog(
            onDismissRequest = { disconnect = false },
            text = { Text(stringResource(R.string.drive_disconnect_detail)) },
            confirmButton = {
                TextButton(onClick = {
                    drive.disconnect()
                    disconnect = false
                }) { Text(stringResource(R.string.drive_disconnect)) }
            },
            dismissButton = { TextButton(onClick = { disconnect = false }) { Text(stringResource(android.R.string.cancel)) } },
            containerColor = sheet,
            textContentColor = ink,
        )
    }
}

@Composable
internal fun ColumnScope.ConnectedDriveActions(
    icon: ImageVector,
    status: String,
    automatic: Boolean,
    count: Int,
    onEnable: (Boolean) -> Unit,
    onBackup: () -> Unit,
    onHistory: () -> Unit,
) {
    val secondary = colorResource(R.color.boarding_pass_secondary)
    Row(
        Modifier.padding(start = 20.dp, top = 4.dp, end = 18.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp))
        Text(status, style = MaterialTheme.typography.bodyLarge, color = secondary)
    }
    TicketPerforation(16.dp, dotted = true)
    Row(
        Modifier.fillMaxWidth().toggleable(automatic, role = Role.Switch, onValueChange = onEnable)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                stringResource(R.string.drive_auto),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(stringResource(R.string.drive_auto_detail), style = MaterialTheme.typography.bodyMedium, color = secondary)
        }
        Switch(checked = automatic, onCheckedChange = null)
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = onBackup,
            modifier = Modifier.weight(1f),
            shape = MaterialTheme.shapes.small,
            contentPadding = PaddingValues(8.dp),
            enabled = count > 0,
        ) { Text(stringResource(R.string.drive_now), fontWeight = FontWeight.SemiBold) }
        TextButton(onClick = onHistory, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.drive_manage), fontWeight = FontWeight.SemiBold)
        }
    }
}
