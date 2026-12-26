package com.musicfusion.app.ui

import com.musicfusion.app.settings.NavSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** fix116 新手向导场景模式落底部菜单开关口径。 */
class WizardSceneTest {
    @Test
    fun sceneTabSwitches() {
        assertTrue(WizardScene.FULL.mv)
        assertTrue(WizardScene.FULL.karaoke)
        assertTrue(WizardScene.FULL.performance)
        assertTrue(WizardScene.FULL.radio)
        assertTrue(WizardScene.PERFORMANCE.performance)
        assertFalse(WizardScene.PERFORMANCE.mv)
        assertFalse(WizardScene.LISTEN.performance)
        assertFalse(WizardScene.LISTEN.mv)
        assertFalse(WizardScene.LISTEN.karaoke)
        assertFalse(WizardScene.LISTEN.radio)
        assertTrue(WizardScene.MV.mv)
        assertFalse(WizardScene.MV.karaoke)
        assertTrue(WizardScene.KARAOKE.karaoke)
        assertFalse(WizardScene.KARAOKE.radio)
        assertTrue(WizardScene.RADIO.radio)
        assertFalse(WizardScene.RADIO.mv)
        // fix124 发现各场景都保留、我的默认关，设置固定常驻
        WizardScene.entries.forEach {
            assertTrue(it.discover)
            assertFalse(it.library)
        }
        assertEquals(
            "发现 · 设置",
            WizardScene.LISTEN.visibleTabsLabel,
        )
        assertEquals(
            "发现 · 演奏 · 设置",
            WizardScene.PERFORMANCE.visibleTabsLabel,
        )
    }

    @Test
    fun fromNavRoundTripAndFallback() {
        assertEquals(
            WizardScene.FULL,
            WizardScene.fromNav(NavSettings()),
        )
        assertEquals(
            WizardScene.RADIO,
            WizardScene.fromNav(
                NavSettings(
                    mvEnabled = false,
                    karaokeEnabled = false,
                    performanceEnabled = false,
                ),
            ),
        )
        // fix124 演奏场景往返（我的默认关）
        assertEquals(
            WizardScene.PERFORMANCE,
            WizardScene.fromNav(
                NavSettings(
                    mvEnabled = false,
                    karaokeEnabled = false,
                    radioEnabled = false,
                ),
            ),
        )
        // 自定义组合不对应任一场景时回落全功能预选
        assertEquals(
            WizardScene.FULL,
            WizardScene.fromNav(NavSettings(libraryEnabled = true)),
        )
    }
}
