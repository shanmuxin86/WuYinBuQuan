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
}
