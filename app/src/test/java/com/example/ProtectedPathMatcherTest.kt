package com.example

import com.example.core.ProtectedPathMatcher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtectedPathMatcherTest {

    @Test
    fun matchesExactFolderAndNestedChildrenCaseInsensitively() {
        val allowlist = setOf("DCIM/Camera", "/storage/emulated/0/Music/")

        assertTrue(ProtectedPathMatcher.isProtected("/storage/emulated/0/DCIM/Camera", allowlist))
        assertTrue(ProtectedPathMatcher.isProtected("/storage/emulated/0/DCIM/Camera/IMG_001.jpg", allowlist))
        assertTrue(ProtectedPathMatcher.isProtected("/storage/emulated/0/dcim/camera/2026/trip.png", allowlist))
        assertTrue(ProtectedPathMatcher.isProtected("/storage/emulated/0/Music/rock/track.flac", allowlist))
    }

    @Test
    fun normalizesWindowsSeparatorsAndIgnoresPrefixCollisions() {
        val allowlist = setOf("Music", " ", "")

        assertTrue(ProtectedPathMatcher.isProtected("\\storage\\emulated\\0\\Music\\song.mp3", allowlist))
        assertFalse(ProtectedPathMatcher.isProtected("/storage/emulated/0/MusicBackup/song.mp3", allowlist))
        assertFalse(ProtectedPathMatcher.isProtected("/storage/emulated/0/Downloads/file.pdf", allowlist))
        assertFalse(ProtectedPathMatcher.isProtected("/storage/emulated/0/DCIM/Camera/a.jpg", emptySet()))
    }
}
