package com.boxtv.features.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.own.owntv.core.content.AdultCategoryClassifier
import tv.own.owntv.core.database.entity.CategoryEntity
import tv.own.owntv.core.model.MediaType

/**
 * Unit tests for the category-name contract the global "Hide adult content" gate relies on.
 *
 * BoxTV is a player, so there is no dependable adult flag on streams — only the category name a
 * provider exposes. [AdultCategoryClassifier] (shared with the phone app) is the single source of
 * that truth; [AdultFilter.isAdult] just resolves a category id to its name. These tests pin the
 * classifier's behaviour so the name-based gate stays consistent across every screen.
 */
class AdultFilterTest {

    @Test
    fun `adult category name blocks`() {
        assertTrue(AdultCategoryClassifier.isAdult("Adults 18+"))
        assertTrue(AdultCategoryClassifier.isAdult("For Adults Only"))
        assertTrue(AdultCategoryClassifier.isAdult("18+"))
        assertTrue(AdultCategoryClassifier.isAdult("XXX"))
        assertTrue(AdultCategoryClassifier.isAdult("Pornography"))
    }

    @Test
    fun `ordinary category name does not block`() {
        assertFalse(AdultCategoryClassifier.isAdult("Sports"))
        assertFalse(AdultCategoryClassifier.isAdult("Movies"))
        assertFalse(AdultCategoryClassifier.isAdult("News"))
        assertFalse(AdultCategoryClassifier.isAdult(null))
        assertFalse(AdultCategoryClassifier.isAdult(""))
    }

    @Test
    fun `adult swim exception is not flagged`() {
        assertFalse(AdultCategoryClassifier.isAdult("Adult Swim"))
    }

    @Test
    fun `hidden category ids follow the kids profile flag`() {
        val cats = listOf(
            CategoryEntity(id = 1L, sourceId = 1L, mediaType = MediaType.LIVE, name = "Sports"),
            CategoryEntity(id = 2L, sourceId = 1L, mediaType = MediaType.LIVE, name = "Adults 18+"),
        )
        val hiddenWhenKids = AdultCategoryClassifier.hiddenCategoryIds(cats, emptySet(), isKidsProfile = true)
        val hiddenWhenOff = AdultCategoryClassifier.hiddenCategoryIds(cats, emptySet(), isKidsProfile = false)

        assertTrue(2L in hiddenWhenKids)
        assertFalse(2L in hiddenWhenOff)
        assertFalse(1L in hiddenWhenKids)
    }
}