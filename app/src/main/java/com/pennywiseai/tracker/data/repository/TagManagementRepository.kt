package com.pennywiseai.tracker.data.repository

import com.pennywiseai.tracker.data.database.PennyWiseDatabase
import com.pennywiseai.tracker.data.database.dao.ManagedTag
import com.pennywiseai.tracker.data.database.dao.RuleDao
import com.pennywiseai.tracker.data.database.dao.TagDao
import com.pennywiseai.tracker.data.database.entity.TagEntity
import com.pennywiseai.tracker.data.database.withTransaction
import com.pennywiseai.tracker.domain.model.rule.RuleAction
import com.pennywiseai.tracker.domain.model.rule.TransactionField
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

enum class TagChangeResult {
    SUCCESS, INVALID_NAME, DUPLICATE, NOT_FOUND, USED_BY_RULE
}

/** Explicit management of saved tags, reusing the existing many-to-many table. */
class TagManagementRepository @Inject constructor(
    private val database: PennyWiseDatabase,
    private val tagDao: TagDao,
    private val ruleDao: RuleDao
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun observeTags(): Flow<List<ManagedTag>> = tagDao.observeManagedTags()

    suspend fun create(name: String): TagChangeResult = database.withTransaction {
        val clean = name.trim()
        if (!validName(clean)) return@withTransaction TagChangeResult.INVALID_NAME
        if (tagDao.getTagByName(clean) != null) return@withTransaction TagChangeResult.DUPLICATE
        if (tagDao.insertTag(TagEntity(name = clean)) == -1L) TagChangeResult.DUPLICATE
        else TagChangeResult.SUCCESS
    }

    suspend fun rename(id: Long, name: String): TagChangeResult = database.withTransaction {
        val clean = name.trim()
        if (!validName(clean)) return@withTransaction TagChangeResult.INVALID_NAME
        val original = tagDao.getTagById(id) ?: return@withTransaction TagChangeResult.NOT_FOUND
        if (clean == original.name) return@withTransaction TagChangeResult.SUCCESS
        val existing = tagDao.getTagByName(clean)
        if (existing != null && existing.id != id) return@withTransaction TagChangeResult.DUPLICATE
        if (usedByRule(original.name)) return@withTransaction TagChangeResult.USED_BY_RULE
        if (tagDao.renameTag(id, clean) == 1) TagChangeResult.SUCCESS else TagChangeResult.NOT_FOUND
    }

    suspend fun delete(id: Long): TagChangeResult = database.withTransaction {
        val original = tagDao.getTagById(id) ?: return@withTransaction TagChangeResult.NOT_FOUND
        if (usedByRule(original.name)) return@withTransaction TagChangeResult.USED_BY_RULE
        // Existing FK cascade removes tag links, never transactions.
        if (tagDao.deleteTag(id) == 1) TagChangeResult.SUCCESS else TagChangeResult.NOT_FOUND
    }

    private fun validName(name: String): Boolean = name.isNotBlank() && name.length <= 64

    // A rule stores a tag by name, not by ID. Protect rules (even disabled ones)
    // instead of silently changing their behaviour. Unreadable rules fail closed.
    private suspend fun usedByRule(name: String): Boolean = ruleDao.getAllRulesSync().any { rule ->
        val actions = runCatching { json.decodeFromString<List<RuleAction>>(rule.actions) }.getOrNull()
        actions == null || actions.any {
            it.field == TransactionField.TAGS && it.value.trim().equals(name, ignoreCase = true)
        }
    }
}
