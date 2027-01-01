package com.boxtv.features.shell

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tv.own.owntv.core.settings.EpgAutoRefresh
import tv.own.owntv.core.settings.PlaylistAutoRefresh
import tv.own.owntv.core.settings.PlaylistRefresh

/**
 * The auto-refresh staleness rules the shell runs on every cold start and resume. Pure logic over
 * core enums, so it is pinned here rather than left to a ViewModel that needs a database to test.
 * The rules: OFF never; STARTUP only on a real cold start; interval modes when the source is at
 * least as old as its threshold — and a source that never synced at all counts as infinitely stale.
 */
class AutoRefreshRulesTest {

    private val now = 1_700_000_000_000L
    private val hour = 3_600_000L

    @Test
    fun `off never refreshes`() {
        assertFalse(AutoRefreshRules.shouldRefresh(PlaylistRefresh(PlaylistAutoRefresh.OFF), null, now, true))
        assertFalse(AutoRefreshRules.shouldRefreshEpg(EpgAutoRefresh.OFF, null, now, true))
    }

    @Test
    fun `startup only refreshes on a cold start`() {
        assertTrue(AutoRefreshRules.shouldRefresh(PlaylistRefresh(PlaylistAutoRefresh.STARTUP), null, now, true))
        assertFalse(AutoRefreshRules.shouldRefresh(PlaylistRefresh(PlaylistAutoRefresh.STARTUP), null, now, false))
    }

    @Test
    fun `interval refreshes once the threshold has passed, not before`() {
        val refresh = PlaylistRefresh(PlaylistAutoRefresh.HOURS_6)
        // Synced 5h ago: below the 6h threshold.
        assertFalse(AutoRefreshRules.shouldRefresh(refresh, now - 5 * hour, now, false))
        // Synced 7h ago: past the threshold.
        assertTrue(AutoRefreshRules.shouldRefresh(refresh, now - 7 * hour, now, false))
    }

    @Test
    fun `a source that never synced counts as infinitely stale`() {
        assertTrue(AutoRefreshRules.shouldRefresh(PlaylistRefresh(PlaylistAutoRefresh.HOURS_12), null, now, false))
        assertTrue(AutoRefreshRules.shouldRefreshEpg(EpgAutoRefresh.HOURS_1, null, now, false))
    }

    @Test
    fun `the threshold boundary belongs to the refresh`() {
        val refresh = PlaylistRefresh(PlaylistAutoRefresh.HOURS_6)
        // Exactly 6h old: >= threshold, so it refreshes.
        assertTrue(AutoRefreshRules.shouldRefresh(refresh, now - 6 * hour, now, false))
    }

    @Test
    fun `manual playlist refresh honours its day count`() {
        val refresh = PlaylistRefresh(PlaylistAutoRefresh.MANUAL, manualDays = 2)
        assertFalse(AutoRefreshRules.shouldRefresh(refresh, now - 36 * hour, now, false))
        assertTrue(AutoRefreshRules.shouldRefresh(refresh, now - 49 * hour, now, false))
    }

    @Test
    fun `epg intervals follow the same threshold rules`() {
        assertFalse(AutoRefreshRules.shouldRefreshEpg(EpgAutoRefresh.HOURS_3, now - 2 * hour, now, false))
        assertTrue(AutoRefreshRules.shouldRefreshEpg(EpgAutoRefresh.HOURS_3, now - 4 * hour, now, false))
        assertTrue(AutoRefreshRules.shouldRefreshEpg(EpgAutoRefresh.STARTUP, null, now, true))
        assertFalse(AutoRefreshRules.shouldRefreshEpg(EpgAutoRefresh.STARTUP, null, now, false))
    }
}