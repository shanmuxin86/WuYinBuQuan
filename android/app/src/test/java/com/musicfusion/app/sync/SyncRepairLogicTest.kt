package com.musicfusion.app.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** fix266子项8定版 修复明细定位：缺失/重复/签名。 */
class SyncRepairLogicTest {

    private fun item(id: String, title: String) =
        SyncDiffItem(id, title, listOf("歌手"), "原因", "修复")

    @Test
    fun `定位服务器缺失与多出条目`() {
        val local = listOf(item("a", "甲"), item("b", "乙"))
        val server = listOf(item("a", "甲"), item("c", "丙"))
        assertEquals(listOf("b"), SyncRepairLogic
            .missingOnServer(local, setOf("a", "c"))
            .map { it.id })
        assertEquals(listOf("c"), SyncRepairLogic
            .extraOnServer(server, setOf("a", "b"))
            .map { it.id })
    }

    @Test
    fun `本地重复收藏逐组明示`() {
        val groups = SyncRepairLogic.duplicateFavorites(
            listOf(
                item("r1", "天地龙鳞"),
                item("r2", "天地龙鳞"),
                item("r3", "晴天"),
            ))
        assertEquals(1, groups.size)
        assertEquals("天地龙鳞", groups[0].title)
        assertEquals(listOf("r1", "r2"),
            groups[0].recordingIds)
    }

    @Test
    fun `空标题收藏不进重复分组防误删`() {
        // 空标题+空歌手、空标题+同歌手不同歌都不分组
        val groups = SyncRepairLogic.duplicateFavorites(
            listOf(
                SyncDiffItem("e1", "", emptyList(), "r", "a"),
                SyncDiffItem("e2", "", emptyList(), "r", "a"),
                SyncDiffItem("e3", "  ", listOf("歌手"), "r", "a"),
                SyncDiffItem("e4", "", listOf("歌手"), "r", "a"),
            ))
        assertEquals(emptyList<DuplicateFavoriteGroup>(), groups)
    }

    @Test
    fun `重复组保留首与成员区分信息`() {
        val first = SyncDiffItem(
            "r1", "天地龙鳞", listOf("歌手"), "r", "a",
            sourceLabel = "本地文件", durationMs = 245000,
            favoritedAt = "2026-12-01T10:20:30Z")
        val second = SyncDiffItem(
            "r2", "天地龙鳞", listOf("歌手"), "r", "a",
            sourceLabel = "NAS曲库", durationMs = 240000,
            favoritedAt = "2026-12-02T11:00:00Z")
        val groups = SyncRepairLogic
            .duplicateFavorites(listOf(first, second))
        assertEquals(1, groups.size)
        assertEquals(listOf("r1", "r2"),
            groups[0].recordingIds)
        assertEquals("r1", groups[0].members.first().id)
        assertTrue(SyncRepairLogic.memberDetailText(first)
            .contains("本地文件"))
        assertTrue(SyncRepairLogic.memberDetailText(first)
            .contains("4:05"))
        assertTrue(SyncRepairLogic.memberDetailText(second)
            .contains("2026-12-02 11:00"))
    }

    @Test
    fun `duplicate确认后不再计任务缺失`() {
        val missing = listOf(
            item("dl1", "库已有歌"), item("dl2", "真缺失歌"))
        assertEquals(listOf("dl2"), SyncRepairLogic
            .taskMissingExcludingDuplicateConfirmed(
                missing, setOf("dl1")).map { it.id })
        assertEquals(missing, SyncRepairLogic
            .taskMissingExcludingDuplicateConfirmed(
                missing, emptySet()))
    }

    @Test
    fun `修复预记revive排除去重与本地不存在`() {
        assertEquals(setOf("a"), SyncRepairLogic
            .reviveIdsForRepair(
                missingFavoriteIds = listOf("a", "b", "c"),
                dedupeIds = listOf("b"),
                localFavoriteIds = setOf("a", "b")))
    }

    @Test
    fun `报告不一致与签名`() {
        val report = SyncRepairReport(
            downloadMissingOnServer =
                listOf(item("dl1", "天地龙鳞")))
        assertTrue(report.inconsistent)
        assertEquals("dl1", report.signature)
        assertFalse(SyncRepairReport().inconsistent)
    }

    @Test
    fun `下载缺失原因写具体歌名`() {
        // fix267 不一致原因含具体歌名，不只写口径
        val report = SyncRepairReport(
            downloadMissingOnServer = listOf(
                SyncDiffItem(
                    "dl1", "天地龙鳞", listOf("歌手"),
                    "《天地龙鳞》服务器缺失此下载记录",
                    "修复")))
        assertTrue(report.downloadMissingOnServer
            .first().reason.contains("《天地龙鳞》"))
        assertTrue(report.inconsistent)
    }

    @Test
    fun `重复收藏计入不一致与剩余条数`() {
        // fix268 没勾选去重只修下载仍不一致：
        // 重复组计入 inconsistent 与 remaining
        val report = SyncRepairReport(
            duplicateFavorites = listOf(
                DuplicateFavoriteGroup(
                    title = "晴天",
                    artists = listOf("周杰伦"),
                    recordingIds = listOf("a", "b"))))
        assertTrue(report.inconsistent)
        assertEquals(1, SyncRepairLogic
            .remainingInconsistent(report))
    }
}
