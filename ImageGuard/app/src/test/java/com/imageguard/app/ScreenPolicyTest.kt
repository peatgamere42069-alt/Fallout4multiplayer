package com.imageguard.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenPolicyTest {
    @Test fun tilesCoverATallScreen() {
        val tiles = ScreenPolicy.tiles(360, 800)
        assertEquals(3, tiles.size)
        assertEquals(ScreenPolicy.Tile(0, 0, 360), tiles.first())
        assertEquals(ScreenPolicy.Tile(0, 440, 360), tiles.last())
        assertEquals(3, ScreenPolicy.tiles(800, 360).size)
        assertEquals(ScreenPolicy.Tile(440, 0, 360), ScreenPolicy.tiles(800, 360).last())
        assertTrue(ScreenPolicy.tiles(800, 360).all { it.y == 0 && it.x + it.size <= 800 })
        assertEquals(1, ScreenPolicy.tiles(360, 400).size)
        assertTrue(ScreenPolicy.tiles(0, 0).isEmpty())
    }

    @Test fun cropBoxesAreShiftedClippedAndFiltered() {
        val B = ScreenPolicy::Box
        val boxes = ScreenPolicy.cropBoxes(
            listOf(B(0, 100, 50, 150), B(100, 300, 700, 900), B(-50, 2250, 500, 2600), B(100, 300, 700, 900)),
            offsetX = 0, offsetY = 100, width = 1080, height = 2300,
        )
        assertEquals(listOf(B(100, 200, 700, 800), B(0, 2150, 500, 2300)), boxes)
        assertTrue(ScreenPolicy.cropBoxes(listOf(B(0, 0, 100, 100)), 0, 0, 1080, 2400).isEmpty())
    }

    @Test fun coverUsesHysteresis() {
        assertTrue(ScreenPolicy.shouldCover(0.7f, 0.6f, covered = false))
        assertFalse(ScreenPolicy.shouldCover(0.55f, 0.6f, covered = false))
        assertTrue(ScreenPolicy.shouldCover(0.55f, 0.6f, covered = true))
        assertFalse(ScreenPolicy.shouldCover(0.4f, 0.6f, covered = true))
    }

    @Test fun youtubeAndNetflixAreExcluded() {
        assertTrue("com.google.android.youtube" in ScreenPolicy.EXCLUDED_APPS)
        assertTrue("com.netflix.mediaclient" in ScreenPolicy.EXCLUDED_APPS)
        for (url in listOf("youtube.com/watch?v=abc", "https://m.youtube.com/", "youtu.be/abc",
            "www.netflix.com/browse", "NETFLIX.COM")) assertTrue(url, ScreenPolicy.isExcludedUrl(url))
        for (url in listOf("notyoutube.com", "youtube.com.evil.net/x", "google.com/search?q=youtube.com",
            "Search or type web address", "")) assertFalse(url, ScreenPolicy.isExcludedUrl(url))
    }
}
