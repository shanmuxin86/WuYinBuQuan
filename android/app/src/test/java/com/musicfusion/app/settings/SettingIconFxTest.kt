package com.musicfusion.app.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** fix293 同步封面特效映射表：全枚举同形态。 */
class SettingIconFxTest {
    private fun sync(style: CoverStyle, fx: CoverFx) =
        resolveSettingIconFx(SettingIconFx.SYNC_COVER, style, fx)

    @Test fun coverFxMappingSameShapeAllEight() {
        assertEquals(
            SettingIconFx.SPEAKER,
            sync(CoverStyle.VINYL, CoverFx.SPEAKER))
        assertEquals(
            SettingIconFx.GLOW,
            sync(CoverStyle.SQUARE, CoverFx.GLOW))
        assertEquals(
            SettingIconFx.RIPPLE,
            sync(CoverStyle.SQUARE, CoverFx.RIPPLE))
        assertEquals(
            SettingIconFx.SPECTRUM,
            sync(CoverStyle.SQUARE, CoverFx.SPECTRUM))
        // 双环粒子摇摆不再冒充呼吸光晕
        assertEquals(
            SettingIconFx.PARTICLES_SWAY,
            sync(CoverStyle.VINYL, CoverFx.PARTICLES))
        assertEquals(
            SettingIconFx.PARTICLES_OUTWARD,
            sync(CoverStyle.VINYL, CoverFx.PARTICLES_OUTWARD))
        assertEquals(
            SettingIconFx.WAVE,
            sync(CoverStyle.SQUARE, CoverFx.WAVE))
        // 同名同形态：解析标签与封面特效标签一致
        for (fx in CoverFx.entries) {
            if (fx == CoverFx.NONE) continue
            val resolved = sync(CoverStyle.SQUARE, fx)
            if (fx == CoverFx.GLOW) {
                assertEquals("呼吸光晕", resolved.label)
            } else {
                assertEquals(fx.label, resolved.label)
            }
        }
    }

    @Test fun coverStyleMappingWhenNoFx() {
        assertEquals(
            SettingIconFx.ROTATE,
            sync(CoverStyle.VINYL, CoverFx.NONE))
        assertEquals(
            SettingIconFx.ROTATE,
            sync(CoverStyle.TURNTABLE, CoverFx.NONE))
        assertEquals(
            SettingIconFx.ROTATE,
            sync(CoverStyle.CD, CoverFx.NONE))
        assertEquals(
            SettingIconFx.ROTATE,
            sync(CoverStyle.CIRCLE, CoverFx.NONE))
        assertEquals(
            SettingIconFx.SWAY,
            sync(CoverStyle.CASSETTE, CoverFx.NONE))
        // 无对应形态明示，不冒充呼吸光晕
        assertEquals(
            SettingIconFx.NO_FORM,
            sync(CoverStyle.SQUARE, CoverFx.NONE))
        assertEquals(
            SettingIconFx.NO_FORM,
            sync(CoverStyle.FULLSCREEN, CoverFx.NONE))
        assertEquals(
            SettingIconFx.NO_FORM,
            sync(CoverStyle.LYRICS_ONLY, CoverFx.NONE))
    }

    @Test fun syncFormsNotSelectable() {
        assertTrue(SettingIconFx.SYNC_COVER.selectable)
        assertFalse(SettingIconFx.PARTICLES_SWAY.selectable)
        assertFalse(SettingIconFx.PARTICLES_OUTWARD.selectable)
        assertFalse(SettingIconFx.NO_FORM.selectable)
        assertEquals(
            5, SettingIconFx.entries.count { it.selectable })
    }

    @Test fun nonSyncPassesThrough() {
        assertEquals(
            SettingIconFx.SWAY,
            resolveSettingIconFx(
                SettingIconFx.SWAY,
                CoverStyle.VINYL, CoverFx.SPEAKER))
    }
}
