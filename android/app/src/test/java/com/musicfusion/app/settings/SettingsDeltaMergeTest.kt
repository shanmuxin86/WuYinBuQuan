package com.musicfusion.app.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/** fix274 整表型 store 首点增量合并（Device/订阅/播放控制）。 */
class SettingsDeltaMergeTest {

    @Test
    fun `设备连接首点不冲其它落盘开关`() {
        val base = DeviceConnectionSettings()
        val loaded = DeviceConnectionSettings(
            carAutoPlay = false, dlnaCast = false)
        val pending = base.copy(oldCarCompatMode = true)
        val merged = mergeDeviceSettingsDelta(loaded, base, pending)
        assertEquals(true, merged.oldCarCompatMode)
        assertEquals(false, merged.carAutoPlay)
        assertEquals(false, merged.dlnaCast)
    }

    @Test
    fun `订阅首点不冲落盘订阅与令牌`() {
        val base = PluginSubscriptionSettings()
        val loaded = PluginSubscriptionSettings(
            subscriptions = listOf("https://example.com/a"),
            subscriptionTokens = mapOf("https://example.com/a" to "t"),
            loaded = true)
        val pending = base.copy(
            autoUpdateMode = PluginAutoUpdateMode.AUTO, loaded = true)
        val merged = mergePluginSubscriptionDelta(loaded, base, pending)
        assertEquals(PluginAutoUpdateMode.AUTO, merged.autoUpdateMode)
        assertEquals(listOf("https://example.com/a"), merged.subscriptions)
        assertEquals(mapOf("https://example.com/a" to "t"),
            merged.subscriptionTokens)
        assertEquals(true, merged.loaded)
    }

    @Test
    fun `播放控制首点不冲落盘样式`() {
        val base = PlayerControlSettings()
        val loaded = PlayerControlSettings(showTimeLabels = false)
        val pending = base.copy(
            timeLabelPosition = TimeLabelPosition.SAME_ROW_AS_SEEK10,
            controlHintEnabled = false)
        val merged = mergePlayerControlDelta(loaded, base, pending)
        assertEquals(TimeLabelPosition.SAME_ROW_AS_SEEK10,
            merged.timeLabelPosition)
        assertEquals(false, merged.controlHintEnabled)
        assertEquals(false, merged.showTimeLabels)
    }
}
