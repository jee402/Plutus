package com.pennywiseai.tracker.data.cloud

import android.content.Context

internal object CloudRestoreGuard {
    fun beforeRestore(context: Context) {
        CloudAutoBackupState(context).pause(clearCheckpoint = true, reason = "restore")
        CloudLedgerSync.pause(context)
    }
}
