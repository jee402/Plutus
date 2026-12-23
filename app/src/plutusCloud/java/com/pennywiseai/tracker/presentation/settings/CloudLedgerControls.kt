package com.pennywiseai.tracker.presentation.settings

import android.content.SharedPreferences
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.cloud.CloudAutoBackupState
import com.pennywiseai.tracker.data.cloud.CloudLedgerState
import com.pennywiseai.tracker.data.cloud.CloudSession
import com.pennywiseai.tracker.worker.CloudLedgerSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
internal fun CloudLedgerControls(uid: String, busy: Boolean, onBusy: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember(context) { CloudLedgerState(context) }
    var consent by remember(uid) { mutableStateOf(state.consent()) }
    var status by remember(uid) { mutableStateOf(state.status()) }
    var saved by remember(uid) { mutableStateOf(state.savedAt()) }
    var confirm by remember(uid) { mutableStateOf(false) }
    var error by remember(uid) { mutableStateOf(false) }
    var confirmTransfer by remember(uid) { mutableStateOf(false) }

    DisposableEffect(state, uid) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            consent = state.consent()
            status = state.status()
            saved = state.savedAt()
        }
        state.register(listener)
        onDispose { state.unregister(listener) }
    }

    val enabled = consent.enabled && consent.uid == uid
    Text(stringResource(R.string.plutus_live_heading), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(if (enabled) R.string.plutus_live_enabled else R.string.plutus_live_disabled), style = MaterialTheme.typography.titleSmall)
    Text(stringResource(R.string.plutus_live_notice), style = MaterialTheme.typography.bodySmall)
    if (consent.uid == uid) {
        val label = when (status) {
            "waiting" -> R.string.plutus_live_waiting
            "ready" -> R.string.plutus_live_ready
            "retry" -> R.string.plutus_live_waiting
            "error" -> R.string.plutus_live_error
            "conflict" -> R.string.plutus_live_conflict
            "account" -> R.string.plutus_live_account
            else -> null
        }
        label?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
        if (enabled && saved > 0) Text(
            stringResource(R.string.plutus_live_last_check, DateFormat.getDateTimeInstance().format(Date(saved))),
            style = MaterialTheme.typography.bodySmall
        )
    }
    TextButton(enabled = !busy, onClick = {
        error = false
        if (enabled) {
            try { CloudLedgerSync.pause(context) } catch (_: Exception) { error = true }
        } else confirm = true
    }) { Text(stringResource(if (enabled) R.string.plutus_live_pause else R.string.plutus_live_enable)) }
    if (consent.uid == uid && status == "conflict" && consent.publisher != null) {
        TextButton(enabled = !busy, onClick = { confirmTransfer = true }) {
            Text(stringResource(R.string.plutus_live_takeover))
        }
    }
    if (confirmTransfer) AlertDialog(
        onDismissRequest = { confirmTransfer = false },
        title = { Text(stringResource(R.string.plutus_live_takeover)) },
        text = { Text(stringResource(R.string.plutus_live_takeover_confirm)) },
        confirmButton = {
            TextButton(onClick = {
                confirmTransfer = false
                onBusy(true)
                error = false
                scope.launch {
                    try {
                        val checkpoint = CloudAutoBackupState(context).read()
                        check(checkpoint.uid == uid)
                        val publisher = requireNotNull(state.consent().publisher)
                        val revision = requireNotNull(checkpoint.revision)
                        CloudSession.get(context).repository(context).transferLedger(uid, revision, publisher)
                        CloudLedgerSync.enable(context, uid)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        error = true
                    } finally {
                        onBusy(false)
                    }
                }
            }) { Text(stringResource(R.string.plutus_live_takeover)) }
        },
        dismissButton = {
            TextButton(onClick = { confirmTransfer = false }) { Text(stringResource(android.R.string.cancel)) }
        }
    )
    if (error) Text(stringResource(R.string.plutus_live_error), style = MaterialTheme.typography.bodySmall)

    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.plutus_live_enable)) },
        text = { Text(stringResource(R.string.plutus_live_consent)) },
        confirmButton = {
            TextButton(onClick = {
                confirm = false
                try { CloudLedgerSync.enable(context, uid) } catch (_: Exception) { error = true }
            }) { Text(stringResource(R.string.plutus_live_enable)) }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(android.R.string.cancel)) } }
    )
}
