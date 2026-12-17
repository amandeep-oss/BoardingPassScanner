package ca.amandeep.bcbpscanner.flightlog.drive

import android.accounts.Account
import android.content.Context
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import ca.amandeep.bcbpscanner.flightlog.FlightLogStore
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

internal class NeedsConsent : Exception()

internal fun driveRequest(email: String): AuthorizationRequest = AuthorizationRequest.builder()
    .setAccount(Account(email, "com.google"))
    .setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/drive.appdata")))
    .build()

internal class DriveBackup(private val context: Context) {
    val preferences = context.getSharedPreferences("drive-backup", Context.MODE_PRIVATE)
    val email get() = preferences.getString("email", null)
    val automatic get() = preferences.getBoolean("automatic", false)

    fun connect(account: String) {
        if (email != account) disconnect()
        preferences.edit { putString("email", account) }
        if (automatic && preferences.contains("pending")) changed()
    }

    fun disconnect() {
        preferences.edit {
            remove("email")
            remove("automatic")
            remove("pending")
            remove("last")
            remove("failed")
        }
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    fun enable(value: Boolean) {
        preferences.edit {
            putBoolean("automatic", value)
            remove("pending")
            remove("failed")
        }
        if (value) changed() else WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    fun changed() {
        if (!automatic || email == null) return
        preferences.edit { putString("pending", UUID.randomUUID().toString()) }
        val work = OneTimeWorkRequestBuilder<DriveBackupWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, work)
    }

    // Manual operations and automatic rotation share one lock, always off the UI thread.
    fun <T> access(block: (DriveVault) -> T): T = synchronized(lock) {
        val account = email ?: throw NeedsConsent()
        val client = Identity.getAuthorizationClient(context)
        val result = Tasks.await(client.authorize(driveRequest(account)), 45, TimeUnit.SECONDS)
        val token = result.accessToken ?: throw NeedsConsent()
        if (email != account) throw NeedsConsent()
        try {
            block(DriveVault(DriveApi(token), context.packageName))
        } catch (error: DriveError) {
            if (error.status != 401) throw error
            client.clearToken(ClearTokenRequest.builder().setToken(token).build())
            throw NeedsConsent()
        }
    }

    fun upload(background: Boolean): List<Snapshot> = synchronized(lock) {
        val revision = preferences.getString("pending", null)
        val account = email
        if (background && (revision == null || !automatic || account == null)) return emptyList()
        val entries = FlightLogStore(context).read()
        val snapshots = if (entries.isEmpty()) {
            emptyList()
        } else {
            access { vault ->
                if (account != email || (background && !automatic)) return@access emptyList()
                vault.backup(entries, revision)
            }
        }
        if (email == account) {
            if (snapshots.isNotEmpty()) rememberLatest(snapshots)
            if (preferences.getString("pending", null) == revision) {
                preferences.edit {
                    remove("pending")
                    remove("failed")
                }
            }
        }
        snapshots
    }

    fun rememberLatest(snapshots: List<Snapshot>) {
        preferences.edit { putLong("last", snapshots.firstOrNull()?.file?.created?.toEpochMilli() ?: 0) }
    }

    private companion object {
        val lock = Any()
        const val WORK = "flight-log-drive"
    }
}

internal class DriveBackupWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val backup = DriveBackup(applicationContext)
        return try {
            backup.upload(background = true)
            Result.success()
        } catch (error: Exception) {
            if (isStopped || !backup.automatic) return Result.success()
            val transient = when (error) {
                is NeedsConsent -> false
                is DriveError -> error.status == 429 || error.status >= 500
                is IOException, is java.util.concurrent.TimeoutException, is java.util.concurrent.ExecutionException -> true
                else -> false
            }
            if (transient && runAttemptCount < 6) return Result.retry()
            backup.preferences.edit { putBoolean("failed", true) }
            Result.failure()
        }
    }
}
