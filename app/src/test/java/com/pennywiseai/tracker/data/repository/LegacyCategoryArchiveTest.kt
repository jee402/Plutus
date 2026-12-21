package com.pennywiseai.tracker.data.repository

import com.pennywiseai.tracker.data.database.entity.CategoryEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class LegacyCategoryArchiveTest {
    private fun row(id: Long, name: String, system: Boolean = true, parent: Long? = null, hidden: Boolean = false) =
        CategoryEntity(id = id, name = name, color = "#123456", isSystem = system, parentId = parent, isHidden = hidden)

    @Test
    fun archivesOnlyUnusedLegacyBuiltins() {
        val rows = listOf(
            row(1, "Shopping"), row(2, "Groceries"), row(3, "Education"),
            row(4, "Personal", false), row(5, "Already archived", hidden = true),
            row(6, "Rent"), row(7, "My rental costs", false, 6)
        )
        assertEquals(setOf(1L), legacyCategoryIdsToArchive(rows))
    }

    @Test
    fun archivedBuiltInChildrenDoNotPreventRetirement() {
        val rows = listOf(row(1, "Rent"), row(2, "Travel", parent = 1))
        assertEquals(setOf(1L, 2L), legacyCategoryIdsToArchive(rows))
    }
}
