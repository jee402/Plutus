package com.pennywiseai.tracker.data.cloud

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.pennywiseai.tracker.data.backup.BackupExporter
import com.pennywiseai.tracker.data.backup.BackupImporter
import com.pennywiseai.tracker.data.backup.ExportResult
import com.pennywiseai.tracker.data.backup.PennyWiseBackup
import com.pennywiseai.tracker.data.backup.backupJson
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.decodeFromStream
import java.util.Date
import java.util.UUID

@EntryPoint
@InstallIn(SingletonComponent::class)
interface CloudBackupEntryPoint {
    fun backupExporter(): BackupExporter
    fun backupImporter(): BackupImporter
}

internal data class CloudBackupInfo(val revision: String, val savedAt: Date)

/** Server-confirmed snapshots. Never queues an offline overwrite. */
internal class CloudBackupRepository(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val exporter: BackupExporter
) {
    private fun document(uid: String, name: String): DocumentReference {
        check(auth.currentUser?.uid == uid)
        return firestore.collection("plutusCloud").document(uid).collection("snapshots").document(name)
    }

    private fun ensureAccount(uid: String) {
        check(auth.currentUser?.uid == uid)
    }

    suspend fun verifyAccess(uid: String): CloudBackupInfo? {
        val ref = document(uid, "probe")
        val nonce = UUID.randomUUID().toString()
        // Exercise exactly the same binary transport as a backup, but with synthetic bytes.
        val sample = "Plutus synthetic probe $nonce".encodeToByteArray()
        val encoded = CloudBackupCodec.encode(sample.inputStream())
        firestore.runTransaction { transaction ->
            transaction.get(ref)
            transaction.set(ref, fields(nonce, encoded))
            Unit
        }.await()
        ensureAccount(uid)
        val snapshot = ref.get(Source.SERVER).await()
        check(snapshot.getString("revision") == nonce)
        check(decode(snapshot).contentEquals(sample))
        firestore.runTransaction { transaction ->
            check(transaction.get(ref).getString("revision") == nonce)
            transaction.delete(ref)
            Unit
        }.await()
        return latest(uid)
    }

    suspend fun latest(uid: String): CloudBackupInfo? =
        info(document(uid, "latest").get(Source.SERVER).await()).also { ensureAccount(uid) }

    suspend fun previous(uid: String): CloudBackupInfo? =
        info(document(uid, "previous").get(Source.SERVER).await()).also { ensureAccount(uid) }

    private fun info(snapshot: DocumentSnapshot): CloudBackupInfo? {
        if (!snapshot.exists()) return null
        return CloudBackupInfo(
            revision = requireNotNull(snapshot.getString("revision")),
            savedAt = requireNotNull(snapshot.getTimestamp("savedAt")).toDate()
        )
    }

    suspend fun upload(uid: String, expected: CloudBackupInfo?, canWrite: () -> Boolean = { true }): CloudBackupInfo {
        check(canWrite())
        val ref = document(uid, "latest")
        val result = exporter.exportCloudBackup()
        check(result is ExportResult.Success) { "Local backup failed" }
        val encoded = try {
            withContext(Dispatchers.IO) {
                if (expected != null) {
                    // A blank ledger must never replace an existing recovery snapshot.
                    val local = result.file.inputStream().use { backupJson.decodeFromStream<PennyWiseBackup>(it) }
                    check(local.database.transactions.any { !it.isDeleted }) { "Empty recovery replacement blocked" }
                }
                result.file.inputStream().use(CloudBackupCodec::encode)
            }
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { result.file.delete() }
        }
        ensureAccount(uid)
        check(canWrite())
        val revision = UUID.randomUUID().toString()
        firestore.runTransaction { transaction ->
            ensureAccount(uid)
            check(canWrite())
            val currentSnapshot = transaction.get(ref)
            val current = info(currentSnapshot)
            // Another phone, or another dialog, may have saved a newer backup.
            check(current?.revision == expected?.revision) { "Cloud backup changed" }
            check(canWrite())
            if (current != null) {
                // Copy the exact server snapshot in the same transaction as its replacement.
                transaction.set(document(uid, "previous"), requireNotNull(currentSnapshot.data))
            }
            transaction.set(ref, fields(revision, encoded))
            Unit
        }.await()
        val snapshot = ref.get(Source.SERVER).await()
        ensureAccount(uid)
        val confirmed = requireNotNull(info(snapshot))
        check(confirmed.revision == revision)
        check(snapshot.getString("sha256") == encoded.sha256)
        check(snapshot.getBlob("payload")?.toBytes()?.contentEquals(encoded.bytes) == true)
        return confirmed
    }

    suspend fun download(uid: String, expected: CloudBackupInfo, previous: Boolean = false): ByteArray {
        val snapshot = document(uid, if (previous) "previous" else "latest").get(Source.SERVER).await()
        check(info(snapshot)?.revision == expected.revision)
        return decode(snapshot).also { ensureAccount(uid) }
    }

    /** Explicit takeover after recovery. Change only the publisher, leaving the old rows intact. */
    suspend fun transferLedger(uid: String, recoveredRevision: String, newPublisher: String) {
        ensureAccount(uid)
        val latestRef = document(uid, "latest")
        val ledger = firestore.collection("plutusCloud").document(uid).collection("live").document("ledger")
        firestore.runTransaction { transaction ->
            ensureAccount(uid)
            check(info(transaction.get(latestRef))?.revision == recoveredRevision)
            val existing = transaction.get(ledger)
            if (existing.exists()) {
                check(existing.getLong("format") == 1L)
                transaction.update(ledger, mapOf("publisher" to newPublisher, "savedAt" to FieldValue.serverTimestamp()))
            }
            Unit
        }.await()
        ensureAccount(uid)
    }

    private fun fields(revision: String, encoded: CloudBackupCodec.Snapshot): Map<String, Any> = mapOf(
        "format" to 1L,
        "revision" to revision,
        "savedAt" to FieldValue.serverTimestamp(),
        "payload" to Blob.fromBytes(encoded.bytes),
        "sha256" to encoded.sha256
    )

    private suspend fun decode(snapshot: DocumentSnapshot): ByteArray {
        check(snapshot.getLong("format") == 1L)
        val payload = requireNotNull(snapshot.getBlob("payload")).toBytes()
        val sha = requireNotNull(snapshot.getString("sha256"))
        return withContext(Dispatchers.IO) { CloudBackupCodec.decode(payload, sha) }
    }
}
