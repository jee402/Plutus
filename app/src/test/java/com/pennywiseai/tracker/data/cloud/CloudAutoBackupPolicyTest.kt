package com.pennywiseai.tracker.data.cloud

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudAutoBackupPolicyTest {
    @Test
    fun freshDeviceNeverOverwritesCloudAutomatically() {
        val fresh = CloudBackupCheckpoint()
        assertFalse(fresh.canEnable("owner", null))
        assertFalse(fresh.canEnable("owner", "remote"))
        assertFalse(fresh.canUpload("owner", "remote"))
    }

    @Test
    fun manualReplacementRequiresRecoveredOrConfirmedCheckpoint() {
        val fresh = CloudBackupCheckpoint()
        val current = CloudBackupCheckpoint(uid = "owner", revision = "saved")
        assertTrue(fresh.canReplace("owner", null))
        assertFalse(fresh.canReplace("owner", "saved"))
        assertTrue(current.canReplace("owner", "saved"))
        assertFalse(current.canReplace("owner", "newer"))
        assertFalse(current.canReplace("other", "saved"))
    }

    @Test
    fun explicitConsentAndMatchingCheckpointAreBothRequired() {
        val manual = CloudBackupCheckpoint(uid = "owner", revision = "confirmed")
        assertTrue(manual.canEnable("owner", "confirmed"))
        assertFalse(manual.canUpload("owner", "confirmed"))
        val enabled = manual.copy(enabled = true)
        assertTrue(enabled.canUpload("owner", "confirmed"))
        assertFalse(enabled.canUpload("other", "confirmed"))
        assertFalse(enabled.canUpload("owner", "newer"))
        assertFalse(enabled.canUpload("owner", null))
    }

    @Test
    fun successfulUploadAdvancesTheCheckpoint() {
        val enabled = CloudBackupCheckpoint(uid = "owner", revision = "first", enabled = true)
        val next = enabled.copy(revision = "next")
        assertTrue(next.canUpload("owner", "next"))
        assertFalse(next.canUpload("owner", "first"))
    }
}
