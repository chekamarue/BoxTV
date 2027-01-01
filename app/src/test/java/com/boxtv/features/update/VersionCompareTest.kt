package com.boxtv.features.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [VersionCompare], the comparison every in-app update prompt is decided by.
 *
 * A wrong verdict is user-visible in both directions: `false` when it should be `true` hides a
 * release forever, `true` when it should be `false` shows an "update" the user installs and finds
 * nothing changed. The cases below are the ones the release pipeline can actually produce — a plain
 * `vMAJOR.MINOR.PATCH` tag, the local-build placeholder, and a segment count that differs between
 * the two sides.
 */
class VersionCompareTest {

    @Test
    fun `a higher major version is newer`() {
        assertTrue(VersionCompare.isNewer("5.0.0", "4.2.5"))
    }

    @Test
    fun `a higher minor version is newer`() {
        assertTrue(VersionCompare.isNewer("4.3.0", "4.2.5"))
    }

    @Test
    fun `a higher patch version is newer`() {
        assertTrue(VersionCompare.isNewer("4.2.6", "4.2.5"))
    }

    @Test
    fun `segment width is compared numerically, not lexically`() {
        // The classic bug this guards: "10" < "9" as text, but 10 > 9 as a version segment.
        assertTrue(VersionCompare.isNewer("4.10.0", "4.9.3"))
        assertFalse(VersionCompare.isNewer("4.9.3", "4.10.0"))
    }

    @Test
    fun `an equal version is not newer`() {
        assertFalse(VersionCompare.isNewer("4.2.5", "4.2.5"))
    }

    @Test
    fun `a lower version is not newer`() {
        assertFalse(VersionCompare.isNewer("4.2.4", "4.2.5"))
        assertFalse(VersionCompare.isNewer("4.1.0", "4.2.5"))
        assertFalse(VersionCompare.isNewer("3.9.9", "4.2.5"))
    }

    @Test
    fun `the local build placeholder is never offered an update`() {
        // Local/debug builds pin versionName to 99.99.99 so they install over any release; the
        // updater must then report up-to-date rather than "downgrading" the user.
        assertFalse(VersionCompare.isNewer("4.2.5", "99.99.99"))
    }

    @Test
    fun `a missing trailing segment counts as zero`() {
        assertTrue(VersionCompare.isNewer("4.2.5.1", "4.2.5"))
        assertFalse(VersionCompare.isNewer("4.2.5", "4.2.5.1"))
        assertFalse(VersionCompare.isNewer("4.2", "4.2.0"))
        assertTrue(VersionCompare.isNewer("4.2.1", "4.2"))
    }

    @Test
    fun `non-numeric segments degrade to zero instead of throwing`() {
        assertTrue(VersionCompare.isNewer("4.3.0", "4.2.-beta"))
        assertFalse(VersionCompare.isNewer("release", "4.2.5"))
        assertFalse(VersionCompare.isNewer("", ""))
    }

    @Test
    fun `a pre-release suffix compares as its numeric prefix`() {
        // Documented behaviour, not a promise: "4.3-beta1" is treated as 4.3, so a beta tag does not
        // look newer than the 4.3 release it precedes. Publishing pre-releases needs a real
        // semver comparator, not this one.
        assertTrue(VersionCompare.isNewer("4.3", "4.2.5"))
        assertFalse(VersionCompare.isNewer("4.3-beta1", "4.3.0"))
    }
}