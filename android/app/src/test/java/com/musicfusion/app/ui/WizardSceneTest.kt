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
        assertTrue(WizardScene.FULL.radio)
        assertFalse(WizardScene.LISTEN.mv)
        assertFalse(WizardScene.LISTEN.karaoke)
        assertFalse(WizardScene.LISTEN.radio)
        assertTrue(WizardScene.MV.mv)
        assertFalse(WizardScene.MV.karaoke)
        assertTrue(WizardScene.KARAOKE.karaoke)
        assertFalse(WizardScene.KARAOKE.radio)
        assertTrue(WizardScene.RADIO.radio)
        assertFalse(WizardScene.RADIO.mv)
        // 发现/我的各场景都保留，设置固定常驻不在开关内
        WizardScene.entries.forEach {
            assertTrue(it.discover)
            assertTrue(it.library)
        }
        assertEquals(
            "发现 · 我的 · 设置",
            WizardScene.LISTEN.visibleTabsLabel,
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
                NavSettings(mvEnabled = false, karaokeEnabled = false),
            ),
        )
        // 自定义组合不对应任一场景时回落全功能预选
        assertEquals(
            WizardScene.FULL,
            WizardScene.fromNav(NavSettings(libraryEnabled = false)),
        )
    }
}
