package com.musicfusion.app.plugin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** fix284 虚拟演奏过滤单测：强/弱特征与官方 Live 豁免。 */
class MvVirtualPerformanceFilterTest {

    private fun hit(title: String, desc: String? = null) =
        MvVirtualPerformanceFilter
            .isVirtualPerformance(title, desc)

    @Test
    fun strongMarksFiltered() {
        assertTrue(hit("雨爱 - 虚拟演奏"))
        assertTrue(hit("雨爱 钢琴卷帘"))
        assertTrue(hit("Rain Love Piano Roll"))
        assertTrue(hit("雨爱 Synthesia"))
        assertTrue(hit("雨爱 MIDI演示"))
        assertTrue(hit("雨爱", "扒谱演示视频"))
    }

    @Test
    fun weakMarksFiltered() {
        assertTrue(hit("雨爱 MIDI"))
        assertTrue(hit("雨爱 纯音乐演奏"))
        assertTrue(hit("雨爱 演奏演示"))
        assertTrue(hit("雨爱 扒谱"))
    }

    @Test
    fun officialAndLiveNotKilled() {
        assertFalse(hit("雨爱 - 杨丞琳 官方MV"))
        assertFalse(hit("雨爱 Official MV"))
        assertFalse(hit("雨爱 Live 现场版"))
        assertFalse(hit("雨爱 演唱会现场"))
        // 弱特征 + 官方标记豁免
        assertFalse(hit("雨爱 MIDI 官方MV"))
        assertFalse(hit("雨爱 纯音乐演奏 Live"))
    }

    @Test
    fun normalMvKept() {
        assertFalse(hit("雨爱 - 杨丞琳"))
        assertFalse(hit("都要好好的 - 朱正廷"))
    }

    @Test
    fun filterListKeepsOrderAndDropsVirtual() {
        val list = listOf(
            MvCandidate("1", "雨爱 虚拟演奏"),
            MvCandidate("2", "雨爱 官方MV"),
            MvCandidate("3", "雨爱 Piano Roll"),
            MvCandidate("4", "雨爱 Live"),
        )
        val kept = MvVirtualPerformanceFilter
            .filterMvCandidates(list)
        assertEquals(listOf("2", "4"), kept.map {
            it.platformMvId
        })
    }

    /** fix285 真机条目特征：标题只有歌名、无歌手、卷帘封面。 */
    @Test
    fun relatedDropsNoKeywordPianoRollEntry() {
        val list = listOf(
            MvCandidate("roll", "雨爱"),
            MvCandidate("uploader", "雨爱",
                artists = listOf("某上传者")),
            MvCandidate("official", "雨爱 - 杨丞琳",
                artists = listOf("杨丞琳")),
            MvCandidate("live", "雨爱 Live 现场版"),
            MvCandidate("titled", "杨丞琳 雨爱 MV"),
        )
        val kept = MvVirtualPerformanceFilter
            .filterRelatedMvCandidates(list, "杨丞琳")
        assertEquals(
            listOf("official", "live", "titled"),
            kept.map { it.platformMvId })
    }

    @Test
    fun relatedBlankArtistFallsBackToKeywordFilter() {
        val list = listOf(
            MvCandidate("1", "雨爱"),
            MvCandidate("2", "雨爱 虚拟演奏"),
        )
        val kept = MvVirtualPerformanceFilter
            .filterRelatedMvCandidates(list, "")
        assertEquals(listOf("1"), kept.map {
            it.platformMvId
        })
    }
}
