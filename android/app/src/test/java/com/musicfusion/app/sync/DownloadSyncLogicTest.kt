package com.musicfusion.app.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** fix266子项8 下载记录本地为准全量上行口径。 */
class DownloadSyncLogicTest {

    @Test
    fun `NAS镜像记录去前缀上行补齐服务器`() {
        // 服务器重建任务丢失：本机镜像记录上行同 id
        assertEquals("dl_1", DownloadSyncLogic
            .uploadRecordId("nas:dl_1", "nas", "done"))
        assertEquals("dl_2", DownloadSyncLogic
            .uploadRecordId("nas:dl_2", "mv", "done"))
        assertEquals("local1", DownloadSyncLogic
            .uploadRecordId("local1", "device", "done"))
    }

    @Test
    fun `他机镜像与已删除不上行`() {
        assertNull(DownloadSyncLogic
            .uploadRecordId("sync:dl_1", "device", "done"))
        assertNull(DownloadSyncLogic
            .uploadRecordId("nas:dl_1", "nas", "deleted"))
        assertNull(DownloadSyncLogic
            .uploadRecordId("local1", "device", "deleted"))
    }

    @Test
    fun `已知快照与上行同口径`() {
        assertEquals("dl_1", DownloadSyncLogic
            .knownRecordId("nas:dl_1", "nas"))
        assertEquals("dl_1", DownloadSyncLogic
            .knownRecordId("sync:dl_1", "device"))
        assertNull(DownloadSyncLogic
            .knownRecordId("sync:sync:dl_1", "device"))
    }

    @Test
    fun `下行回显不另落行撑大本机计数`() {
        val local = setOf("nas:dl_1", "local1", "sync:dl_9")
        assertTrue(DownloadSyncLogic
            .pullShouldSkip("dl_1", local))
        assertTrue(DownloadSyncLogic
            .pullShouldSkip("local1", local))
        assertTrue(DownloadSyncLogic
            .pullShouldSkip("dl_9", local))
        assertFalse(DownloadSyncLogic
            .pullShouldSkip("dl_3", local))
    }

    @Test
    fun `下行删除不删本地现存收藏`() {
        assertTrue(FavoriteSyncLogic
            .remoteDeletionKeepsLocal(localPresent = true))
        assertFalse(FavoriteSyncLogic
            .remoteDeletionKeepsLocal(localPresent = false))
    }

    @Test
    fun `sync行nas与mv按本地自有记录上行补齐`() {
        // fix267 下载同步洞：服务器重建丢记录后，
        // 本机 sync: 行（target nas/mv）去前缀上行，
        // 修复报告同口径纳入，不再下载计数永远不一致
        assertEquals("dl_1", DownloadSyncLogic
            .uploadRecordId("sync:dl_1", "nas", "done"))
        assertEquals("dl_2", DownloadSyncLogic
            .uploadRecordId("sync:dl_2", "mv", "done"))
        // device 为他机本机文件记录，本机无文件不上行
        assertNull(DownloadSyncLogic
            .uploadRecordId("sync:dl_3", "device", "done"))
        // 双前缀脏行不上行
        assertNull(DownloadSyncLogic
            .uploadRecordId("sync:sync:dl_4", "nas", "done"))
        // 已删除不上行
        assertNull(DownloadSyncLogic
            .uploadRecordId("sync:dl_5", "nas", "deleted"))
    }
}
