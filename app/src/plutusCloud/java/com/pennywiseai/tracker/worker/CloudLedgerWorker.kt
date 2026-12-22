package com.pennywiseai.tracker.worker

import android.content.Context
import androidx.annotation.Keep
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.pennywiseai.tracker.data.cloud.CloudLedgerProjection
import com.pennywiseai.tracker.data.cloud.CloudLedgerState
import com.pennywiseai.tracker.data.cloud.CloudLedgerSync
import com.pennywiseai.tracker.data.cloud.CloudSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** Read-only web projection; never consumes or mutates the recovery snapshot or Room rows. */
@Keep
class CloudLedgerWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = mutex.withLock {
        val state = CloudLedgerState(applicationContext)
        val lease = state.consent()
        val uid = lease.uid ?: return@withLock Result.success()
        val publisher = lease.publisher ?: return@withLock Result.success()
        if (!lease.enabled) return@withLock Result.success()
        fun retry(): Result {
            state.update(lease, if (runAttemptCount < 3) "retry" else "error")
            return if (runAttemptCount < 3) Result.retry() else Result.success()
        }
        try {
            withTimeout(90_000L) {
                val session = CloudSession.get(applicationContext)
                if (session.auth.currentUser?.uid != uid) {
                    state.update(lease, "account", pause = true)
                    return@withTimeout Result.success()
                }
                val source = CloudLedgerSync.entry(applicationContext)
                val rows = CloudLedgerProjection.rows(
                    source.transactionDao().getAllTransactions().first(),
                    source.tagDao().getAllTransactionTagPairs().first()
                )
                val ref = session.firestore.collection("plutusCloud").document(uid).collection("live").document("ledger")
                val published = session.firestore.runTransaction { transaction ->
                    check(state.isCurrent(lease) && session.auth.currentUser?.uid == uid)
                    val existing = transaction.get(ref)
                    if (existing.exists() && existing.getString("publisher") != publisher) return@runTransaction false
                    check(state.isCurrent(lease) && session.auth.currentUser?.uid == uid)
                    if (!existing.exists()) {
                        transaction.set(ref, mapOf("format" to 1L, "publisher" to publisher, "savedAt" to FieldValue.serverTimestamp(), "rows" to rows))
                    } else {
                        check(existing.getLong("format") == 1L)
                        val raw = existing.get("rows") as? Map<*, *> ?: error("Unsupported ledger")
                        val old = raw.entries.associate { (key, value) -> (key as String) to (value as String) }
                        val changed = CloudLedgerProjection.changed(old, rows)
                        if (changed.isNotEmpty()) {
                            val updates = mutableMapOf<String, Any>("savedAt" to FieldValue.serverTimestamp())
                            for (key in changed) {
                                check(key.matches(Regex("r[0-9]+")))
                                updates["rows.$key"] = rows[key] ?: FieldValue.delete()
                            }
                            transaction.update(ref, updates)
                        }
                    }
                    true
                }.await()
                if (published) state.update(lease, "ready", savedAt = System.currentTimeMillis())
                else state.update(lease, "conflict", pause = true)
                Result.success()
            }
        } catch (_: TimeoutCancellationException) {
            retry()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                e.code == FirebaseFirestoreException.Code.UNAUTHENTICATED) {
                state.update(lease, "error")
                Result.success()
            } else retry()
        } catch (_: Exception) {
            state.update(lease, "error")
            Result.success()
        }
    }

    companion object { private val mutex = Mutex() }
}
