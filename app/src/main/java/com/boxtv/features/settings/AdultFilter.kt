package com.boxtv.features.settings

import tv.own.owntv.core.database.dao.CategoryDao
import tv.own.owntv.core.content.AdultCategoryClassifier

/**
 * Shared helper for the global "Hide adult content" switch: given a category id, decide whether the
 * item behind it must be blocked. One implementation so every playback/download gate behaves the same.
 *
 * The flag blocks adult categories for every profile; kids profiles are blocked regardless (handled by
 * the caller's existing [AdultCategoryClassifier.allows] check, which this complements).
 *
 * [isAdult] resolves a single id — one [CategoryDao.getById] per call, right for the one-off playback
 * gates (play, catch-up, downloads). Filtering a whole list goes through [Pass] instead: it loads each
 * distinct id once per pass and memoizes the verdict, which turns the per-row N+1 a `filterNot` used to
 * produce into one query per distinct category id. [CategoryDao] has no batch `getByIds` and is core's
 * interface, so the deduplication lives here rather than in a query.
 */
object AdultFilter {

    /** True when [categoryId] names an adult category (null / unknown category never blocks). */
    suspend fun isAdult(categoryId: Long?, categoryDao: CategoryDao): Boolean =
        categoryId != null && AdultCategoryClassifier.isAdult(categoryDao.getById(categoryId)?.name)

    /**
     * A memoizing resolver for one filtering pass. [isAdult] resolves [categoryId] on first use and
     * caches the verdict for the rest of the pass (including the null id and unknown-category cases),
     * so filtering N rows costs at most the distinct-id count of database reads.
     *
     * Deliberately NOT thread-safe: build one per pass on the pass's own coroutine — the call sites
     * filter a list inside a single suspend function and never share a pass.
     */
    class Pass(private val categoryDao: CategoryDao) {
        private val verdicts = HashMap<Long?, Boolean>()

        suspend fun isAdult(categoryId: Long?): Boolean =
            verdicts.getOrPut(categoryId) { AdultFilter.isAdult(categoryId, categoryDao) }
    }
}