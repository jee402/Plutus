package com.pennywiseai.tracker.data.repository

import androidx.room3.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.entity.RuleEntity
import com.pennywiseai.tracker.data.database.entity.TransactionEntity
import com.pennywiseai.tracker.data.database.entity.TransactionType
import com.pennywiseai.tracker.domain.model.rule.ActionType
import com.pennywiseai.tracker.domain.model.rule.RuleAction
import com.pennywiseai.tracker.domain.model.rule.TransactionField
import java.math.BigDecimal
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TagManagementRepositoryTest {
    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        PennyWiseDatabase::class.java
    ).build()
    private val manager = TagManagementRepository(db, db.tagDao(), db.ruleDao())
    private val tags = TagRepository(db, db.tagDao())

    @After fun close() = db.close()

    private suspend fun transaction(): Long = db.transactionDao().insertTransaction(
        TransactionEntity(
            amount = BigDecimal("125.00"),
            merchantName = "Synthetic merchant",
            category = "Others",
            transactionType = TransactionType.EXPENSE,
            dateTime = LocalDateTime.of(2026, 1, 1, 12, 0),
            transactionHash = "synthetic-tag-test"
        )
    )

    @Test fun unusedTagsSurviveEditsAndAreReusable() = runBlocking {
        val id = transaction()
        assertEquals(TagChangeResult.SUCCESS, manager.create(" Weekend "))
        assertEquals(TagChangeResult.DUPLICATE, manager.create("weekend"))
        assertEquals(TagChangeResult.INVALID_NAME, manager.create(" "))
        tags.setTagsForTransaction(id, listOf("College", "Friends"))
        tags.setTagsForTransaction(id, listOf("Friends"))
        assertEquals(listOf("College", "Friends", "Weekend"), tags.observeAllTagNames().first())
        tags.applyTagChanges(id, listOf("Weekend"), listOf("Friends"))
        assertEquals(listOf("Weekend"), tags.getTagNamesForTransaction(id))
    }

    @Test fun renamePreservesLinksAndDeleteDoesNotDeleteTransaction() = runBlocking {
        val id = transaction()
        tags.setTagsForTransaction(id, listOf("Friends", "College"))
        val tagId = requireNotNull(db.tagDao().getTagByName("Friends")).id
        assertEquals(1, manager.observeTags().first().single { it.id == tagId }.linkCount)
        assertEquals(TagChangeResult.DUPLICATE, manager.rename(tagId, "college"))
        assertEquals(TagChangeResult.SUCCESS, manager.rename(tagId, "Social"))
        assertEquals(listOf("College", "Social"), tags.getTagNamesForTransaction(id))
        assertEquals(TagChangeResult.SUCCESS, manager.delete(tagId))
        assertEquals(listOf("College"), tags.getTagNamesForTransaction(id))
        assertNotNull(db.transactionDao().getTransactionById(id))
    }

    @Test fun ruleReferencedTagCannotBeRenamedOrDeleted() = runBlocking {
        assertEquals(TagChangeResult.SUCCESS, manager.create("Weekend"))
        val tagId = requireNotNull(db.tagDao().getTagByName("Weekend")).id
        val now = LocalDateTime.of(2026, 1, 1, 12, 0)
        db.ruleDao().insertRule(
            RuleEntity(
                id = "synthetic-rule",
                name = "Synthetic rule",
                description = null,
                priority = 100,
                conditions = "[]",
                actions = Json.encodeToString(listOf(RuleAction(TransactionField.TAGS, ActionType.ADD_TAG, "weekend"))),
                isActive = false,
                createdAt = now,
                updatedAt = now
            )
        )
        assertEquals(TagChangeResult.USED_BY_RULE, manager.rename(tagId, "Travel"))
        assertEquals(TagChangeResult.USED_BY_RULE, manager.delete(tagId))
        assertNotNull(db.tagDao().getTagById(tagId))
    }
    @Test fun bulkTagChangesPreserveOtherTags() = runBlocking {
        val id = transaction()
        tags.setTagsForTransaction(id, listOf("Keep", "Remove"))
        assertEquals(1, tags.bulkChangeTags(setOf(id), listOf("Shared"), remove = false))
        assertEquals(0, tags.bulkChangeTags(setOf(id), listOf("shared"), remove = false))
        assertEquals(1, tags.bulkChangeTags(setOf(id), listOf("Remove"), remove = true))
        assertEquals(listOf("Keep", "Shared"), tags.getTagNamesForTransaction(id))
        assertNotNull(db.transactionDao().getTransactionById(id))
    }
}
