package com.pennywiseai.tracker.worker

import android.content.Context
import androidx.annotation.Keep
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.firestore.FirebaseFirestoreException
import com.pennywiseai.tracker.data.cloud.CloudAutoBackupState
import com.pennywiseai.tracker.data.cloud.CloudSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import java.util.concurrent.TimeUnit

internal object CloudAutomaticBackup {
    private const val WORK_NAME = "plutus_daily_cloud_backup"

    fun enable(context: Context, uid: String, revision: String) {
        val state = CloudAutoBackupState(context)
        state.enable(uid, revision)
        try {
            val request = PeriodicWorkRequestBuilder<CloudBackupWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(24, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .setRequiresBatteryNotLow(true)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        } catch (e: Exception) {
            state.pause(reason = "error")
            throw e
        }
    }

    fun pause(context: Context, clearCheckpoint: Boolean = false) {
        // Persist the opt-out before cancelling; a worker already running also checks consent.
        CloudAutoBackupState(context).pause(clearCheckpoint)
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}

/** Standard WorkManager constructor; only present in the personal cloud source set. */
@Keep
class CloudBackupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val state = CloudAutoBackupState(applicationContext)
        val lease = state.read()
        val uid = lease.uid ?: return Result.success()
        if (!lease.enabled || lease.revision == null) return Result.success()

        fun failed(retryable: Boolean): Result {
            val retry = retryable && runAttemptCount < 3
            state.updateIfCurrent(lease, status = if (retry) "retry" else "error")
            // After bounded retries, the next periodic run may try again.
            return if (retry) Result.retry() else Result.success()
        }

        return try {
            withTimeout(120_000L) {
                val session = CloudSession.get(applicationContext)
                if (session.auth.currentUser?.uid != uid) {
                    state.updateIfCurrent(lease, status = "account", pause = true)
                    return@withTimeout Result.success()
                }
                val repository = session.repository(applicationContext)
                val remote = repository.latest(uid)
                if (!state.isCurrent(lease)) return@withTimeout Result.success()
                if (!lease.canUpload(uid, remote?.revision)) {
                    state.updateIfCurrent(lease, status = "conflict", pause = true)
                    return@withTimeout Result.success()
                }
                val confirmed = repository.upload(uid, remote) { state.isCurrent(lease) }
                state.updateIfCurrent(lease, revision = confirmed.revision, status = "ready", savedAtMillis = confirmed.savedAt.time)
                Result.success()
            }
        } catch (_: TimeoutCancellationException) {
            failed(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            when (e.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED,
                FirebaseFirestoreException.Code.UNAUTHENTICATED -> {
                    state.updateIfCurrent(lease, status = "account", pause = true)
                    Result.success()
                }
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
                FirebaseFirestoreException.Code.ABORTED -> failed(true)
                else -> failed(false)
            }
        } catch (_: Exception) {
            // Includes oversized exports. Never remove the last good cloud snapshot on failure.
            failed(false)
        }
    }
}
