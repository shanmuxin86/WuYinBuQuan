package com.musicfusion.app.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** fix293 找版纯逻辑单测（用户定版例子）。 */
class VersionMatchLogicTest {

    private fun cand(
        locator: String,
        title: String? = "当爱已成往事",
        album: String? = null,
        durationMs: Long?,
        pluginOrder: Int = 0,
        indexInPlugin: Int = 0,
    ) = VersionMatchLogic.Candidate(
        locator, title, listOf("张国荣"), album,
        durationMs, pluginOrder, indexInPlugin)

    @Test
    fun `302秒正版排在278秒原唱合唱之前`() {
        val ranked = VersionMatchLogic.rank(
            "当爱已成往事", null, 302_000L,
            listOf(
                cand("kuwo:chorus", durationMs = 278_000L),
                cand("netease:leslie", durationMs = 302_000L),
            ))
        assertEquals("netease:leslie", ranked[0].locator)
        assertEquals("kuwo:chorus", ranked[1].locator)
    }

    @Test
    fun `278秒候选验真被拒时长不一致`() {
        assertEquals(
            VersionMatchLogic.RejectReason.DURATION_DIFF,
            VersionMatchLogic.verifyMetadata(
                "当爱已成往事", null, 302_000L,
                cand("kuwo:chorus", durationMs = 278_000L)))
        assertEquals(
            VersionMatchLogic.RejectReason.DURATION_DIFF,
            VersionMatchLogic.verifyMediaDuration(
                302_000L, 278_000L))
    }

    @Test
    fun `13秒试听被拒`() {
        assertEquals(
            VersionMatchLogic.RejectReason.TRIAL_CLIP,
            VersionMatchLogic.verifyMetadata(
                "当爱已成往事", null, 302_000L,
                cand("qq:trial", durationMs = 13_000L)))
        assertEquals(
            VersionMatchLogic.RejectReason.TRIAL_CLIP,
            VersionMatchLogic.verifyMediaDuration(
                302_000L, 13_000L))
    }

    @Test
    fun `DJ版被拒且沉底`() {
        val dj = cand("kuwo:dj",
            title = "当爱已成往事 (DJ版)",
            durationMs = 302_000L)
        assertEquals(
            VersionMatchLogic.RejectReason.BAD_VERSION,
            VersionMatchLogic.verifyMetadata(
                "当爱已成往事", null, 302_000L, dj))
        val ranked = VersionMatchLogic.rank(
            "当爱已成往事", null, 302_000L,
            listOf(dj,
                cand("netease:leslie", durationMs = 300_000L)))
        assertEquals("netease:leslie", ranked[0].locator)
        assertEquals("kuwo:dj", ranked[1].locator)
    }

    @Test
    fun `原曲本身DJ版不误杀`() {
        assertNull(VersionMatchLogic.verifyMetadata(
            "当爱已成往事 (DJ版)", null, 302_000L,
            cand("kuwo:dj", title = "当爱已成往事 (DJ版)",
                durationMs = 302_000L)))
    }

    @Test
    fun `完整时长与专辑一致加分`() {
        val ranked = VersionMatchLogic.rank(
            "当爱已成往事", "宠爱", 302_000L,
            listOf(
                cand("a:unknown", durationMs = null),
                cand("b:album", album = "宠爱",
                    durationMs = 304_000L),
                cand("c:plain", durationMs = 304_000L),
            ))
        assertEquals("b:album", ranked[0].locator)
        assertEquals("c:plain", ranked[1].locator)
        assertEquals("a:unknown", ranked[2].locator)
    }

    @Test
    fun `媒体时长差10秒内放行未知不误杀`() {
        assertNull(VersionMatchLogic.verifyMediaDuration(
            302_000L, 295_000L))
        assertNull(VersionMatchLogic.verifyMediaDuration(
            302_000L, 0L))
        assertNull(VersionMatchLogic.verifyMetadata(
            "当爱已成往事", null, 302_000L,
            cand("a:unknown", durationMs = null)))
    }

    @Test
    fun `短歌本身不误杀试听`() {
        assertNull(VersionMatchLogic.verifyMediaDuration(
            40_000L, 38_000L))
    }

    @Test
    fun `搜索带歌手名同歌手置顶异歌手降序`() {
        assertEquals(0, VersionMatchLogic.searchArtistRank(
            "当爱已成往事 张国荣", listOf("张国荣")))
        assertEquals(1, VersionMatchLogic.searchArtistRank(
            "当爱已成往事 张国荣",
            listOf("林忆莲", "李宗盛")))
        assertTrue(VersionMatchLogic.queryNamesArtist(
            "当爱已成往事 张国荣",
            listOf(listOf("张国荣"), listOf("林忆莲"))))
        assertFalse(VersionMatchLogic.queryNamesArtist(
            "当爱已成往事",
            listOf(listOf("张国荣"))))
    }

    @Test
    fun `等待策略手动前台才弹窗连播不弹窗`() {
        val ask = VersionMatchLogic.WaitStrategy.ASK
        assertEquals(VersionMatchLogic.WaitAction.PROMPT,
            VersionMatchLogic.waitAction(
                ask, manual = true, foreground = true,
                elapsedMs = 8_000L, limitMs = 8_000L))
        assertEquals(VersionMatchLogic.WaitAction.KEEP_WAITING,
            VersionMatchLogic.waitAction(
                ask, manual = false, foreground = true,
                elapsedMs = 20_000L, limitMs = 8_000L))
        assertEquals(VersionMatchLogic.WaitAction.KEEP_WAITING,
            VersionMatchLogic.waitAction(
                ask, manual = true, foreground = false,
                elapsedMs = 20_000L, limitMs = 8_000L))
        assertEquals(VersionMatchLogic.WaitAction.AUTO_SKIP,
            VersionMatchLogic.waitAction(
                VersionMatchLogic.WaitStrategy.AUTO_SKIP,
                manual = true, foreground = true,
                elapsedMs = 8_000L, limitMs = 8_000L))
        assertEquals(VersionMatchLogic.WaitAction.KEEP_WAITING,
            VersionMatchLogic.waitAction(
                VersionMatchLogic.WaitStrategy.KEEP_FINDING,
                manual = true, foreground = true,
                elapsedMs = 60_000L, limitMs = 8_000L))
        assertEquals(VersionMatchLogic.WaitAction.KEEP_WAITING,
            VersionMatchLogic.waitAction(
                ask, manual = true, foreground = true,
                elapsedMs = 3_000L, limitMs = 8_000L))
    }

    @Test
    fun `黑名单约30天过期`() {
        val now = 100L * 24 * 60 * 60 * 1000
        assertTrue(VersionMatchLogic.blacklistActive(
            now - 29L * 24 * 60 * 60 * 1000, now))
        assertFalse(VersionMatchLogic.blacklistActive(
            now - 31L * 24 * 60 * 60 * 1000, now))
    }

    @Test
    fun `熔断同曲同插件键一致异曲不同`() {
        val key = VersionMatchLogic.songKey(
            "当爱已成往事", listOf("张国荣"))
        assertEquals(
            VersionMatchLogic.breakerCountKey(key, "kuwo"),
            VersionMatchLogic.breakerCountKey(key, "kuwo"))
        assertTrue(
            VersionMatchLogic.breakerCountKey(key, "kuwo") !=
                VersionMatchLogic.breakerCountKey(
                    VersionMatchLogic.songKey(
                        "倩女幽魂", listOf("张国荣")),
                    "kuwo"))
    }
}
