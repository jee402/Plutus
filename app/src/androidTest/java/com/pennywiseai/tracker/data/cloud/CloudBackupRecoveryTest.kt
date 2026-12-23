package com.pennywiseai.tracker.data.cloud

import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pennywiseai.tracker.data.backup.BackupExporter
import com.pennywiseai.tracker.data.backup.BackupImporter
import com.pennywiseai.tracker.data.backup.ExportResult
import com.pennywiseai.tracker.data.backup.ImportResult
import com.pennywiseai.tracker.data.backup.ImportStrategy
import com.pennywiseai.tracker.data.backup.PennyWiseBackup
import com.pennywiseai.tracker.data.backup.backupJson
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import com.pennywiseai.tracker.data.database.entity.ReimbursementStatus
import com.pennywiseai.tracker.data.database.entity.TagEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionTagCrossRef
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.data.preferences.IgnoredAccountsStore
import com.pennywiseai.tracker.data.preferences.LearnedSendersStore
import com.pennywiseai.tracker.data.preferences.StoredLicense
import com.pennywiseai.tracker.data.preferences.TrackedNotificationAppsStore
import com.pennywiseai.tracker.data.preferences.UserPreferencesRepository
import com.pennywiseai.tracker.data.webhook.WebhookPreferences
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.math.BigDecimal
import java.time.LocalDateTime
import java.util.UUID

/** Real export -> cloud transport bytes -> real import. Both ledgers are disposable in-memory databases. */
@RunWith(AndroidJUnit4::class)
class CloudBackupRecoveryTest {
    @Test
    fun recoversLedgerRelationshipsAndDoesNotDuplicateOnSecondImport() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
            .setDriver(AndroidSQLiteDriver()).build()
        val target = Room.inMemoryDatabaseBuilder(context, PennyWiseDatabase::class.java)
            .setDriver(AndroidSQLiteDriver()).build()
        val work = CoroutineScope(Dispatchers.IO + Job())
        val folder = File(context.cacheDir, "cloud-recovery-test-" + UUID.randomUUID()).apply { mkdirs() }
        val sourcePrefs = UserPreferencesRepository(PreferenceDataStoreFactory.create(scope = work) {
            File(folder, "source.preferences_pb")
        }) {}
        val targetPrefs = UserPreferencesRepository(PreferenceDataStoreFactory.create(scope = work) {
            File(folder, "target.preferences_pb")
        }) {}
        val ignored = IgnoredAccountsStore(context) {}
        val notifications = TrackedNotificationAppsStore(context)
        val learned = LearnedSendersStore(context)
        val webhook = WebhookPreferences(context)
        val date = LocalDateTime.of(2026, 1, 2, 12, 0)
        fun row(hash: String, amount: String, type: TransactionType, category: String) = TransactionEntity(
            transactionHash = hash,
            amount = BigDecimal(amount),
            merchantName = "Synthetic $hash",
            category = category,
            transactionType = type,
            dateTime = date,
            currency = "INR"
        )

        try {
            sourcePrefs.updateBaseCurrency("INR")
            sourcePrefs.setStoredLicense(StoredLicense("synthetic-test-license", "test", 1L, null))
            val parent = source.categoryDao().insertCategory(
                CategoryEntity(name = "Test household", color = "#112233", reimbursementDefault = true)
            )
            source.categoryDao().insertCategory(
                CategoryEntity(name = "Test grocery", color = "#112233", parentId = parent, reimbursementDefault = true)
            )
            val expense = source.transactionDao().insertTransaction(
                row("expense", "100", TransactionType.EXPENSE, "Test grocery").copy(
                    description = "Synthetic note",
                    smsBody = "Synthetic purchase SMS",
                    smsSender = "TEST",
                    reimbursementStatus = ReimbursementStatus.PENDING,
                    reimbursementAutomatic = true
                )
            )
            val income = source.transactionDao().insertTransaction(
                row("refund", "40", TransactionType.INCOME, "Test reimbursement")
            )
            assertEquals(1, source.refundLinkDao().link(expense, listOf(income to BigDecimal("40"))).size)
            val tag = source.tagDao().insertTag(TagEntity(name = "Test tag"))
            source.tagDao().insertCrossRef(TransactionTagCrossRef(expense, tag))
            source.transactionDao().insertTransaction(
                row("deleted", "5", TransactionType.EXPENSE, "Test grocery").copy(
                    isDeleted = true, smsBody = "Synthetic deleted SMS", smsSender = "TEST"
                )
            )

            val exported = BackupExporter(context, source, sourcePrefs, ignored, notifications, learned, webhook)
                .exportCloudBackup()
            assertTrue("Export result: $exported", exported is ExportResult.Success)
            val file = (exported as ExportResult.Success).file
            val encoded = try {
                file.inputStream().use(CloudBackupCodec::encode)
            } finally {
                file.delete()
            }
            val restoredBytes = CloudBackupCodec.decode(encoded.bytes, encoded.sha256)
            val snapshot = backupJson.decodeFromString<PennyWiseBackup>(restoredBytes.decodeToString())
            assertNull(snapshot.preferences.app.licenseKey)
            assertTrue(snapshot.receipts.isEmpty())
            assertEquals(3, snapshot.database.transactions.size)
            val recovered = File(folder, "download.pennywisebackup").apply { writeBytes(restoredBytes) }
            restoredBytes.fill(0)

            val importer = BackupImporter(
                context, target, targetPrefs, mockk(relaxed = true), ignored, notifications, learned, webhook
            )
            val directBytes = recovered.readBytes()
            val rejected = importer.importCloudBackup(directBytes) { false }
            assertTrue(rejected is ImportResult.Error)
            assertTrue(target.transactionDao().getAllTransactions().first().isEmpty())
            val first = try {
                importer.importCloudBackup(directBytes) { true }
            } finally {
                directBytes.fill(0)
            }
            assertTrue("Import result: $first", first is ImportResult.Success)
            val second = importer.importBackup(Uri.fromFile(recovered), ImportStrategy.MERGE)
            assertTrue("Repeated import: $second", second is ImportResult.Success)

            val transactions = target.transactionDao().getAllTransactions().first()
            assertEquals(2, transactions.size)
            val purchase = transactions.single { it.description == "Synthetic note" }
            val refund = transactions.single { it.transactionType == TransactionType.INCOME }
            assertEquals("Synthetic purchase SMS", purchase.smsBody)
            assertEquals(true, purchase.reimbursementAutomatic)
            assertEquals(ReimbursementStatus.PENDING, purchase.reimbursementStatus)
            val links = target.refundLinkDao().getAllLinks()
            assertEquals(1, links.size)
            assertEquals(purchase.id, links.single().purchaseId)
            assertEquals(refund.id, links.single().refundId)
            assertEquals(0, BigDecimal("40").compareTo(links.single().amount))
            assertEquals(0, BigDecimal("40").compareTo(requireNotNull(purchase.refundedTotal)))
            assertEquals(listOf("Test tag"), target.tagDao().getTagsForTransactionSync(purchase.id).map { it.name })
            val categories = target.categoryDao().getAllCategoriesList()
            val grocery = categories.single { it.name == "Test grocery" }
            assertEquals(categories.single { it.name == "Test household" }.id, grocery.parentId)
            assertEquals(true, grocery.reimbursementDefault)
            assertEquals("Synthetic deleted SMS", target.transactionDao().getDeletedSmsTransactions().single().smsBody)
            assertFalse(targetPrefs.storedLicense.first()?.key == "synthetic-test-license")
        } finally {
            work.cancel()
            source.close()
            target.close()
            folder.deleteRecursively()
        }
    }
}
