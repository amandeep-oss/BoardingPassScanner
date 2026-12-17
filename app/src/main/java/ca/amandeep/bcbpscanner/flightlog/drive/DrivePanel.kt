package ca.amandeep.bcbpscanner.flightlog.drive

import android.accounts.AccountManager
import android.app.Activity
import android.content.SharedPreferences
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ca.amandeep.bcbpscanner.R
import ca.amandeep.bcbpscanner.flightlog.FlightLogTransfer
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.TimeUnit

private fun timestamp(millis: Long) = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))

@Composable
internal fun DrivePanel(transfer: FlightLogTransfer, count: Int) {
    val context = LocalContext.current
    val drive = transfer.drive
    val scope = rememberCoroutineScope()
    val client = remember(context) { Identity.getAuthorizationClient(context) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var disconnect by rememberSaveable { mutableStateOf(false) }
    var connecting by remember { mutableStateOf(false) }
    var settings by remember(drive) { mutableStateOf(drive.preferences.all) }
    DisposableEffect(drive) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, _ -> settings = prefs.all }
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
    Surface(shape = MaterialTheme.shapes.large, color = colorResource(R.color.boarding_pass_ticket), contentColor = ink) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.Cloud, null)
                Text(stringResource(R.string.drive_title), style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(R.string.drive_description), color = secondary, style = MaterialTheme.typography.bodyMedium)
            if (account == null) {
                TextButton(enabled = !connecting, onClick = {
                    try {
                        choose.launch(AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null))
                    } catch (_: android.content.ActivityNotFoundException) {
                        transfer.message(R.string.drive_auth_error)
                    }
                }) { Text(stringResource(if (connecting) R.string.drive_busy else R.string.drive_connect)) }
            } else {
                Text(account, style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(stringResource(R.string.drive_auto), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.drive_auto_detail), style = MaterialTheme.typography.bodySmall, color = secondary)
                    }
                    Switch(checked = settings["automatic"] == true, onCheckedChange = drive::enable)
                }
                val last = settings["last"] as? Long ?: 0L
                val status = when {
                    settings["failed"] == true -> stringResource(R.string.drive_failed)
                    settings["pending"] != null -> stringResource(R.string.drive_pending)
                    last > 0 -> stringResource(R.string.drive_last, timestamp(last))
                    else -> stringResource(R.string.drive_never)
                }
                Text(status, style = MaterialTheme.typography.bodyMedium, color = secondary)
                Row {
                    TextButton(onClick = transfer::backup, enabled = count > 0) { Text(stringResource(R.string.drive_now)) }
                    TextButton(onClick = transfer::history) { Text(stringResource(R.string.drive_manage)) }
                }
                HorizontalDivider(color = secondary.copy(alpha = 0.2f))
                Row {
                    TextButton(enabled = !connecting, onClick = { authorize(account) }) { Text(stringResource(R.string.drive_reconnect)) }
                    TextButton(onClick = { disconnect = true }) { Text(stringResource(R.string.drive_disconnect)) }
                }
            }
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
internal fun DriveHistory(transfer: FlightLogTransfer, snapshots: List<Snapshot>) {
    var deleting by remember { mutableStateOf<Snapshot?>(null) }
    val target = deleting
    AlertDialog(
        onDismissRequest = { if (target != null) deleting = null else transfer.dismiss() },
        title = { Text(stringResource(if (target == null) R.string.drive_manage else R.string.drive_delete_title)) },
        text = {
            if (target != null) {
                Text(stringResource(R.string.drive_delete_detail, timestamp(target.file.created.toEpochMilli())))
            } else {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    for (item in snapshots) {
                        Text(timestamp(item.file.created.toEpochMilli()), style = MaterialTheme.typography.titleSmall)
                        Text(pluralStringResource(R.plurals.drive_flights, item.count, item.count))
                        Row {
                            TextButton(onClick = { transfer.preview(item) }) { Text(stringResource(R.string.drive_restore)) }
                            TextButton(onClick = { deleting = item }) { Text(stringResource(R.string.drive_delete)) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (target == null) {
                TextButton(onClick = transfer::dismiss) { Text(stringResource(android.R.string.ok)) }
            } else {
                TextButton(onClick = { transfer.delete(target) }) { Text(stringResource(R.string.drive_delete)) }
            }
        },
        dismissButton = {
            if (target != null) TextButton(onClick = { deleting = null }) { Text(stringResource(android.R.string.cancel)) }
        },
        containerColor = colorResource(R.color.boarding_pass_sheet),
        titleContentColor = colorResource(R.color.boarding_pass_ink),
        textContentColor = colorResource(R.color.boarding_pass_secondary),
    )
}
