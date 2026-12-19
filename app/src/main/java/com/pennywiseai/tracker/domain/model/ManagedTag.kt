package com.pennywiseai.tracker.domain.model

/** A tag and the number of transaction links it currently has. */
data class ManagedTag(val id: Long, val name: String, val linkCount: Int)
