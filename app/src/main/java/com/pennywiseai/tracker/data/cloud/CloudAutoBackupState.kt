package com.pennywiseai.tracker.data.cloud

import android.content.Context
import android.content.SharedPreferences
import java.util.UUID

/** Device-local consent and checkpoint. Never included in a portable financial backup. */
internal data class CloudBackupCheckpoint(
    val uid: String? = null,
    val revision: String? = null,
    val enabled: Boolean = false,
    val status: String = "off",
    val generation: String? = null,
    val savedAtMillis: Long = 0L
) {
    fun canEnable(owner: String, remoteRevision: String?): Boolean =
        uid == owner && revision != null && revision == remoteRevision

    // An unknown installation must recover the existing snapshot before replacing it.
    fun canReplace(owner: String, remoteRevision: String?): Boolean =
        remoteRevision == null || canEnable(owner, remoteRevision)

    fun canUpload(owner: String, remoteRevision: String?): Boolean =
        enabled && canEnable(owner, remoteRevision)
}

internal class CloudAutoBackupState(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("plutus_cloud_auto_v1", Context.MODE_PRIVATE)

    fun read(): CloudBackupCheckpoint = synchronized(lock) {
        CloudBackupCheckpoint(
            uid = prefs.getString("uid", null),
            revision = prefs.getString("revision", null),
            enabled = prefs.getBoolean("enabled", false),
            status = prefs.getString("status", "off") ?: "off",
            generation = prefs.getString("generation", null),
            savedAtMillis = prefs.getLong("savedAt", 0L)
        )
    }

    private fun write(state: CloudBackupCheckpoint) {
        check(prefs.edit().putString("uid", state.uid).putString("revision", state.revision)
            .putBoolean("enabled", state.enabled).putString("status", state.status)
            .putString("generation", state.generation).putLong("savedAt", state.savedAtMillis).commit())
    }

    // Every action that changes consent/checkpoint uses the same lock on this device.
    fun rememberManual(owner: String, revision: String, savedAtMillis: Long) = synchronized(lock) {
        write(CloudBackupCheckpoint(uid = owner, revision = revision, savedAtMillis = savedAtMillis))
    }

    fun enable(owner: String, remoteRevision: String?) = synchronized(lock) {
        val current = read()
        check(current.canEnable(owner, remoteRevision))
        write(current.copy(enabled = true, status = "ready", generation = UUID.randomUUID().toString()))
    }

    fun pause(clearCheckpoint: Boolean = false, reason: String = "off") = synchronized(lock) {
        val current = read()
        write(if (clearCheckpoint) CloudBackupCheckpoint(status = reason) else current.copy(enabled = false, status = reason, generation = null))
    }

    // Compare the owner and revision, not status: a failed attempt may have set a retry message.
    fun isCurrent(lease: CloudBackupCheckpoint): Boolean = synchronized(lock) {
        val current = read()
        current.enabled && current.uid == lease.uid && current.revision == lease.revision &&
            current.generation != null && current.generation == lease.generation
    }

    fun updateIfCurrent(lease: CloudBackupCheckpoint, revision: String? = null, status: String, pause: Boolean = false, savedAtMillis: Long? = null): Unit = synchronized(lock) {
        if (isCurrent(lease)) {
            val current = read()
            write(current.copy(revision = revision ?: current.revision, enabled = !pause, status = status, generation = if (pause) null else current.generation,
                savedAtMillis = savedAtMillis ?: current.savedAtMillis))
        }
    }

    fun register(listener: SharedPreferences.OnSharedPreferenceChangeListener) = prefs.registerOnSharedPreferenceChangeListener(listener)
    fun unregister(listener: SharedPreferences.OnSharedPreferenceChangeListener) = prefs.unregisterOnSharedPreferenceChangeListener(listener)

    companion object {
        private val lock = Any()
    }
}
