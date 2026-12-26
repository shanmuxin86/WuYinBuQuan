package com.musicfusion.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** fix124 演奏骨架：六乐器、民族/西洋分类、乐器名搜索匹配。 */
class PerformanceInstrumentsTest {
    @Test
    fun sixInstrumentsInPrototypeOrder() {
        assertEquals(
            listOf("钢琴", "吉他", "尤克里里", "架子鼓", "古筝", "二胡"),
            PERFORMANCE_INSTRUMENTS.map { it.name },
        )
    }

    @Test
    fun categoryFilter() {
        assertEquals(
            listOf("古筝", "二胡"),
            filterInstruments("", InstrumentCategory.FOLK)
                .map { it.name },
        )
        assertEquals(
            listOf("钢琴", "吉他", "尤克里里", "架子鼓"),
            filterInstruments("", InstrumentCategory.WESTERN)
                .map { it.name },
        )
        assertEquals(6, filterInstruments("", null).size)
    }

    @Test
    fun nameAndAliasSearch() {
        assertEquals(
            listOf("古筝"),
            filterInstruments("古筝", null).map { it.name },
        )
        assertEquals(
            listOf("尤克里里"),
            filterInstruments("ukulele", null).map { it.name },
        )
        // 分类与搜索叠加：西洋里搜古筝为空，不串类
        assertTrue(
            filterInstruments("古筝", InstrumentCategory.WESTERN)
                .isEmpty(),
        )
        assertTrue(filterInstruments("唢呐", null).isEmpty())
    }
}
