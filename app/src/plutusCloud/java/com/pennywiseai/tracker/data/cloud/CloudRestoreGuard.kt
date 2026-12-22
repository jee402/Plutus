package com.pennywiseai.tracker.data.cloud

import android.content.Context

internal object CloudRestoreGuard {
    fun beforeRestore(context: Context) {
        CloudAutoBackupState(context).pause(clearCheckpoint = true, reason = "restore")
        // Revoke consent before changing Room. Pending workers check their lease before publishing.
        CloudLedgerState(context).pause()
    }
}
