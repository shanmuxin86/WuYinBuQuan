package com.musicfusion.app.plugin

import org.junit.Assert.assertEquals
import org.junit.Test

class MvTitleSongExtractorTest {

    @Test
    fun extractVarietyLongTitle() {
        assertEquals(
            "旁观者",
            MvTitleSongExtractor.extract(
                "《快乐大本营》20200418期精彩回顾：" +
                    "朱正廷《旁观者》舞台首秀！",
                "朱正廷",
            ),
        )
    }

    @Test
    fun extractLastNonProgramWithoutArtist() {
        assertEquals(
            "旁观者",
            MvTitleSongExtractor.extract(
                "《快乐大本营》20200418期《旁观者》", "",
            ),
        )
    }

    @Test
    fun plainTitleUnchanged() {
        assertEquals(
            "雨爱",
            MvTitleSongExtractor.extract("雨爱", "杨丞琳"),
        )
        assertEquals(
            "天龙八部之宿敌",
            MvTitleSongExtractor.extract(
                "天龙八部之宿敌", "许嵩"),
        )
    }

    @Test
    fun singleBracketSong() {
        assertEquals(
            "旁观者",
            MvTitleSongExtractor.extract(
                "朱正廷《旁观者》官方MV", "朱正廷"),
        )
    }
}
