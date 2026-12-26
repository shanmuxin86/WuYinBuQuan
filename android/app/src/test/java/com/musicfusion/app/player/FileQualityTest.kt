package com.musicfusion.app.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileQualityTest {
    @Test fun losslessByFormat() {
        assertEquals("高品质 FLAC",
            FileQuality.label("flac", null, null, null))
        assertEquals("无损 WAV",
            FileQuality.label("wav", null, null, null))
    }
    @Test fun downloadedTierWins() {
        assertEquals("超清 FLAC 24bit",
            FileQuality.label("flac", "SUPER", null, null))
        assertEquals("标准 320k",
            FileQuality.label("mp3", "STANDARD", null, null))
    }
    @Test fun bitrateFromSizeDuration() {
        // 320kbps × 180s ≈ 7.2MB
        assertEquals("标准 320k", FileQuality.label(
            "mp3", null, 7_200_000, 180_000))
        assertEquals("流畅 128k", FileQuality.label(
            "m4a", "128k", null, null))
    }
    @Test fun unknownNotFabricated() {
        assertNull(FileQuality.label(null, null, null, null))
        assertEquals("MP3 音质",
            FileQuality.label("mp3", null, null, null))
    }
}
