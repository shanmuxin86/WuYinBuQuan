package com.musicfusion.app.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/** fix274 load 未完成首点增量合并：改的字段生效、其余保留落盘值。 */
class DiscoverSettingsDeltaTest {

    @Test
    fun `首点横幅位置不丢且不冲其它落盘设置`() {
        val base = DiscoverSourceSettings()
        val loaded = DiscoverSourceSettings(
            favoritePlugins = listOf("网易云"),
            favoritesCustomized = true,
            chartLayoutMode = ChartLayoutMode.VERTICAL,
            topicBannerCoverDisplay = TopicBannerCoverDisplay.BACKGROUND,
        )
        val pending = base.copy(
            bannerAnchor = DiscoverBannerAnchor.BEFORE_PLAYLIST)
        val merged = mergeDiscoverSettingsDelta(loaded, base, pending)
        assertEquals(DiscoverBannerAnchor.BEFORE_PLAYLIST,
            merged.bannerAnchor)
        assertEquals(listOf("网易云"), merged.favoritePlugins)
        assertEquals(true, merged.favoritesCustomized)
        assertEquals(ChartLayoutMode.VERTICAL, merged.chartLayoutMode)
        assertEquals(TopicBannerCoverDisplay.BACKGROUND,
            merged.topicBannerCoverDisplay)
    }

    @Test
    fun `无增量时等于落盘值`() {
        val base = DiscoverSourceSettings()
        val loaded = DiscoverSourceSettings(
            bannerAnchor = DiscoverBannerAnchor.BEFORE_CHART)
        assertEquals(loaded,
            mergeDiscoverSettingsDelta(loaded, base, base))
    }
}
