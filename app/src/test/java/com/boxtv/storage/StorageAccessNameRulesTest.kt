package com.boxtv.storage

import org.junit.Assert.assertEquals
import org.junit.Test
import tv.own.owntv.core.storage.StorageAccess

/**
 * The filename rules the downloads and backup paths run every user-chosen name through. These are
 * pure string functions on the core [StorageAccess] object — pinned here because a regression would
 * silently produce paths Android rejects (illegal characters, empty names, over-long names) or the
 * wrong file extension for a stream URL.
 */
class StorageAccessNameRulesTest {

    @Test
    fun `sanitize replaces illegal filename characters`() {
        assertEquals("my movie", StorageAccess.sanitize("my\\movie"))
        assertEquals("my movie", StorageAccess.sanitize("my/movie"))
        assertEquals("my movie", StorageAccess.sanitize("my:movie"))
        assertEquals("my movie", StorageAccess.sanitize("my*movie"))
        assertEquals("my movie", StorageAccess.sanitize("my?movie"))
        assertEquals("my movie", StorageAccess.sanitize("my\"movie"))
        assertEquals("my movie", StorageAccess.sanitize("my<movie>"))
        assertEquals("my movie", StorageAccess.sanitize("my|movie"))
    }

    @Test
    fun `sanitize trims and falls back for blank names`() {
        assertEquals("untitled", StorageAccess.sanitize(""))
        assertEquals("untitled", StorageAccess.sanitize("   "))
        assertEquals("untitled", StorageAccess.sanitize("///"))
        assertEquals("kept", StorageAccess.sanitize("  kept  "))
    }

    @Test
    fun `sanitize caps the name length`() {
        val long = "a".repeat(500)
        assertEquals(120, StorageAccess.sanitize(long).length)
    }

    @Test
    fun `extOf takes the last path segment's extension`() {
        assertEquals("mp4", StorageAccess.extOf("http://host/path/movie.mp4"))
        assertEquals("mkv", StorageAccess.extOf("http://host/path/movie.mkv"))
        assertEquals("MKV", StorageAccess.extOf("http://host/path/movie.MKV"))
        assertEquals("ts", StorageAccess.extOf("http://host/live/channel.ts"))
    }

    @Test
    fun `extOf ignores query strings and paths`() {
        assertEquals("mp4", StorageAccess.extOf("http://host/stream?id=42&token=abc"))
        assertEquals("mp4", StorageAccess.extOf("http://host/dir.with.dots/movie"))
        assertEquals("mp4", StorageAccess.extOf(""))
    }

    @Test
    fun `extOf defaults for unusable extensions`() {
        // Empty extension -> default
        assertEquals("mp4", StorageAccess.extOf("http://host/movie."))
        // Over-long extension -> default
        assertEquals("mp4", StorageAccess.extOf("http://host/movie.abcdefghij"))
    }
}