package com.pennywiseai.tracker.worker

import android.content.Context
import android.content.SharedPreferences
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.pennywiseai.tracker.data.database.dao.TagDao
import com.pennywiseai.tracker.data.database.dao.TransactionDao
import com.pennywiseai.tracker.data.cloud.CloudLedgerState
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

@EntryPoint
@InstallIn(SingletonComponent::class)
interface CloudLedgerEntryPoint {
    fun transactionDao(): TransactionDao
    fun tagDao(): TagDao
}

internal object CloudLedgerSync {
    private const val CHANGE = "plutus_live_ledger_change"
    private const val CATCHUP = "plutus_live_ledger_catchup"
    private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun entry(context: Context): CloudLedgerEntryPoint =
        EntryPointAccessors.fromApplication(context.applicationContext, CloudLedgerEntryPoint::class.java)

    fun enable(context: Context, uid: String) {
        CloudLedgerState(context).enable(uid)
        try {
            periodic(context)
            enqueue(context)
        } catch (e: Exception) {
            CloudLedgerState(context).pause()
            throw e
        }
    }

    fun pause(context: Context) {
        CloudLedgerState(context).pause()
        WorkManager.getInstance(context).cancelUniqueWork(CHANGE)
        WorkManager.getInstance(context).cancelUniqueWork(CATCHUP)
    }

    private fun periodic(context: Context) {
        val work = PeriodicWorkRequestBuilder<CloudLedgerWorker>(15, TimeUnit.MINUTES)
            .setInitialDelay(15, TimeUnit.MINUTES).setConstraints(constraints).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(CATCHUP, ExistingPeriodicWorkPolicy.KEEP, work)
    }

    private fun enqueue(context: Context) {
        val work = OneTimeWorkRequestBuilder<CloudLedgerWorker>().setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
        // Do not cancel a pending server transaction. A change during a run queues a successor.
        WorkManager.getInstance(context).enqueueUniqueWork(CHANGE, ExistingWorkPolicy.APPEND_OR_REPLACE, work)
    }

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    fun start(context: Context, scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            val state = CloudLedgerState(context)
            callbackFlow {
                val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(state.consent()) }
                state.register(listener)
                trySend(state.consent())
                awaitClose { state.unregister(listener) }
            }.distinctUntilChanged().collectLatest { lease ->
                if (!lease.enabled) return@collectLatest
                try {
                    periodic(context)
                    val source = entry(context)
                    combine(source.transactionDao().getAllTransactions(), source.tagDao().getAllTransactionTagPairs()) { _, _ -> Unit }
                        .debounce(2_000L).collect {
                            if (state.isCurrent(lease)) enqueue(context)
                        }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    state.update(lease, "error")
                }
            }
        }
    }
}
