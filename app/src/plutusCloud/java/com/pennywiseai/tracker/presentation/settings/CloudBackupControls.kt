package com.pennywiseai.tracker.presentation.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.pennywiseai.tracker.R
import com.pennywiseai.tracker.data.cloud.CloudBackupEntryPoint
import com.pennywiseai.tracker.data.cloud.CloudBackupInfo
import com.pennywiseai.tracker.data.cloud.CloudBackupRepository
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat

/** Explicit cloud actions only. Restoring still uses the existing Import Data flow. */
@Composable
internal fun CloudBackupControls(
    uid: String,
    auth: FirebaseAuth,
    firestore: FirebaseFirestore,
    busy: Boolean,
    onBusy: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember(uid, firestore) {
        val entry = EntryPointAccessors.fromApplication(context.applicationContext, CloudBackupEntryPoint::class.java)
        CloudBackupRepository(auth, firestore, entry.backupExporter())
    }
    var verified by remember { mutableStateOf(false) }
    var latest by remember { mutableStateOf<CloudBackupInfo?>(null) }
    var message by remember { mutableStateOf<Int?>(null) }
    var confirmUpload by remember { mutableStateOf(false) }
    var pendingDownload by remember { mutableStateOf<ByteArray?>(null) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val bytes = pendingDownload
        pendingDownload = null
        if (uri == null || bytes == null) {
            bytes?.fill(0)
            onBusy(false)
        } else {
            scope.launch {
                try {
                    check(auth.currentUser?.uid == uid)
                    withContext(Dispatchers.IO) {
                        val output = requireNotNull(context.contentResolver.openOutputStream(uri, "wt"))
                        output.use { it.write(bytes) }
                    }
                    message = R.string.plutus_cloud_download_done
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    message = R.string.plutus_cloud_operation_error
                } finally {
                    bytes.fill(0)
                    onBusy(false)
                }
            }
        }
    }

    Text(stringResource(R.string.plutus_cloud_owner_id), style = MaterialTheme.typography.labelMedium)
    SelectionContainer { Text(uid, style = MaterialTheme.typography.bodySmall) }
    Text(stringResource(R.string.plutus_cloud_manual_notice), style = MaterialTheme.typography.bodySmall)
    if (verified) {
        val backup = latest
        Text(
            if (backup == null) stringResource(R.string.plutus_cloud_no_backup)
            else stringResource(R.string.plutus_cloud_last_backup, DateFormat.getDateTimeInstance().format(backup.savedAt)),
            style = MaterialTheme.typography.bodyMedium
        )
        TextButton(enabled = !busy, onClick = { confirmUpload = true }) {
            Text(stringResource(if (backup == null) R.string.plutus_cloud_upload else R.string.plutus_cloud_replace))
        }
        if (backup != null) {
            TextButton(
                enabled = !busy,
                onClick = {
                    onBusy(true)
                    message = null
                    scope.launch {
                        try {
                            pendingDownload = repository.download(uid, backup)
                            save.launch("Plutus-cloud-backup.pennywisebackup")
                        } catch (e: CancellationException) {
                            pendingDownload?.fill(0)
                            pendingDownload = null
                            onBusy(false)
                            throw e
                        } catch (_: Exception) {
                            pendingDownload?.fill(0)
                            pendingDownload = null
                            verified = false
                            message = R.string.plutus_cloud_operation_error
                            onBusy(false)
                        }
                    }
                }
            ) { Text(stringResource(R.string.plutus_cloud_download)) }
        }
    }
    TextButton(
        enabled = !busy,
        onClick = {
            onBusy(true)
            verified = false
            latest = null
            message = null
            scope.launch {
                try {
                    latest = repository.verifyAccess(uid)
                    verified = true
                    message = R.string.plutus_cloud_probe_done
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    message = R.string.plutus_cloud_probe_error
                } finally {
                    onBusy(false)
                }
            }
        }
    ) { Text(stringResource(R.string.plutus_cloud_probe)) }
    if (busy) Text(stringResource(R.string.plutus_cloud_working))
    message?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }

    if (confirmUpload) {
        AlertDialog(
            onDismissRequest = { confirmUpload = false },
            title = { Text(stringResource(R.string.plutus_cloud_confirm_title)) },
            text = { Text(stringResource(R.string.plutus_cloud_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmUpload = false
                    onBusy(true)
                    message = null
                    val expected = latest
                    scope.launch {
                        try {
                            latest = repository.upload(uid, expected)
                            message = R.string.plutus_cloud_upload_done
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            verified = false
                            message = R.string.plutus_cloud_operation_error
                        } finally {
                            onBusy(false)
                        }
                    }
                }) { Text(stringResource(R.string.plutus_cloud_upload)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmUpload = false }) { Text(stringResource(R.string.plutus_cloud_close)) }
            }
        )
    }
}
