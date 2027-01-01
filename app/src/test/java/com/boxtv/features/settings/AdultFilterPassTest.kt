package com.boxtv.features.settings

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.own.owntv.core.database.dao.CategoryDao
import tv.own.owntv.core.database.entity.CategoryEntity
import tv.own.owntv.core.model.MediaType

/**
 * [AdultFilter.Pass] — the memoizing resolver the list-filtering call sites use instead of the
 * per-row [AdultFilter.isAdult]. Pinned on two contracts: the verdict matches the single-shot path,
 * and a repeated id costs one database read per pass, not one per row.
 */
class AdultFilterPassTest {

    /** Counts [getById] calls so the memoization contract is observable, not just asserted. */
    private class FakeCategoryDao(private val rows: Map<Long, String>) : CategoryDao {
        var getByIdCalls = 0
        override suspend fun getById(id: Long): CategoryEntity? {
            getByIdCalls++
            val name = rows[id] ?: return null
            return CategoryEntity(id = id, sourceId = 1L, mediaType = MediaType.MOVIE, name = name)
        }

        override suspend fun upsertAll(categories: List<CategoryEntity>): List<Long> = emptyList()
        override suspend fun insertAll(categories: List<CategoryEntity>): List<Long> = emptyList()
        override suspend fun updateAll(categories: List<CategoryEntity>) = Unit
        override fun observe(sourceIds: List<Long>, type: MediaType): Flow<List<CategoryEntity>> = flowOf(emptyList())
        override fun count(sourceIds: List<Long>, type: MediaType): Flow<Int> = flowOf(0)
        override suspend fun clear(sourceId: Long, type: MediaType) = Unit
        override suspend fun findByRemoteIds(sourceId: Long, type: MediaType, remoteIds: List<String>): List<CategoryEntity> = emptyList()
        override suspend fun remoteIdsForSource(sourceId: Long, type: MediaType): List<String> = emptyList()
        override suspend fun deleteByRemoteIds(sourceId: Long, type: MediaType, remoteIds: List<String>) = Unit
    }

    private val dao = FakeCategoryDao(
        mapOf(
            1L to "Sports",
            2L to "Adults 18+",
            3L to "Movies",
        ),
    )

    @Test
    fun `verdicts match the single-shot path`() = runBlocking {
        val pass = AdultFilter.Pass(dao)
        assertEquals(AdultFilter.isAdult(2L, dao), pass.isAdult(2L))
        assertTrue(pass.isAdult(2L))
        assertFalse(pass.isAdult(1L))
        assertFalse(pass.isAdult(null)) // unknown category never blocks
        assertFalse(pass.isAdult(99L)) // missing row never blocks
    }

    @Test
    fun `repeated ids cost one read per pass`() = runBlocking {
        val pass = AdultFilter.Pass(dao)
        // Ten rows across three distinct ids (including the null case): one read each for the real
        // ids, and none for null — AdultFilter.isAdult never queries a null id.
        repeat(10) { pass.isAdult(2L); pass.isAdult(1L); pass.isAdult(99L); pass.isAdult(null) }
        assertEquals(2, dao.getByIdCalls) // ids 2 and 1 resolve; 99 and null cost nothing after first miss
    }

    @Test
    fun `a pass does not leak verdicts across instances`() = runBlocking {
        val first = AdultFilter.Pass(FakeCategoryDao(mapOf(2L to "Adults 18+")))
        assertTrue(first.isAdult(2L))
        // A second pass over a database where that id is now ordinary: the memo must not carry over.
        val second = AdultFilter.Pass(FakeCategoryDao(mapOf(2L to "Sports")))
        assertFalse(second.isAdult(2L))
        assertNull(first.isAdult(99L))
    }
}